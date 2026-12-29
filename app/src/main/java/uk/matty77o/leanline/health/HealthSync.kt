package uk.matty77o.leanline.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.LeanDao
import uk.matty77o.leanline.data.WeightEntity
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.engine.SleepStageMath
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/** What the last sync did, for the Connections screen. */
data class HcStatus(
    val available: Boolean,
    val needsUpdate: Boolean,
    val granted: Set<String>,
    val lastSyncMs: Long,
    val lastError: String?,
    val sources: Set<String>,
    val summary: String?
)

object HealthSync {
    /** Reads activity, sleep and body data; writes back water, weigh-ins, food and workouts you enter in Lemy. */
    val PERMISSIONS: Map<String, String> = linkedMapOf(
        HealthPermission.getReadPermission(StepsRecord::class) to "Steps",
        HealthPermission.getReadPermission(DistanceRecord::class) to "Distance",
        HealthPermission.getReadPermission(ExerciseSessionRecord::class) to "Workouts",
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) to "Active calories",
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) to "Total calories",
        HealthPermission.getReadPermission(WeightRecord::class) to "Weight",
        HealthPermission.getReadPermission(BodyFatRecord::class) to "Body fat",
        HealthPermission.getReadPermission(SleepSessionRecord::class) to "Sleep",
        HealthPermission.getReadPermission(HydrationRecord::class) to "Water",
        HealthPermission.getReadPermission(HeartRateRecord::class) to "Heart rate",
        HealthPermission.getReadPermission(LeanBodyMassRecord::class) to "Lean mass (scale)",
        HealthPermission.getReadPermission(BoneMassRecord::class) to "Bone mass (scale)",
        HealthPermission.getReadPermission(BodyWaterMassRecord::class) to "Body water (scale)",
        HealthPermission.getReadPermission(BasalMetabolicRateRecord::class) to "BMR (scale)",
        HealthPermission.getWritePermission(HydrationRecord::class) to "Write: water you log in Lemy",
        HealthPermission.getWritePermission(WeightRecord::class) to "Write: weigh-ins you type in Lemy"
    ) + HealthWrite.PERMISSIONS

    private val KNOWN_APPS = mapOf(
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.etekcity.vesyncplatform" to "VeSync",
        "com.google.android.apps.fitness" to "Google Fit",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.myfitnesspal.android" to "MyFitnessPal",
        "com.yazio.android" to "YAZIO",
        "com.google.android.apps.healthdata" to "Health Connect",
        "com.android.healthconnect.controller" to "Health Connect"
    )

    fun appName(pkg: String) = KNOWN_APPS[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

    private const val PREFS = "health_connect"

    fun sdkStatus(ctx: Context) = HealthConnectClient.getSdkStatus(ctx)
    fun isAvailable(ctx: Context) = sdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE
    fun needsProviderUpdate(ctx: Context) = sdkStatus(ctx) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    suspend fun granted(ctx: Context): Set<String> =
        if (!isAvailable(ctx)) emptySet()
        else runCatching { HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    suspend fun status(ctx: Context): HcStatus {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return HcStatus(isAvailable(ctx), needsProviderUpdate(ctx), granted(ctx), p.getLong("last", 0), p.getString("error", null),
            p.getStringSet("sources", emptySet())!!.toSet(), p.getString("summary", null))
    }

    private fun mapType(t: Int): ExerciseType = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> ExerciseType.WALKING
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> ExerciseType.RUNNING
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> ExerciseType.HIKING
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> ExerciseType.CYCLING
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> ExerciseType.SWIMMING
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> ExerciseType.WEIGHTS
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> ExerciseType.HOME_WORKOUT
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> ExerciseType.ROWING
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> ExerciseType.ELLIPTICAL
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> ExerciseType.FOOTBALL
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> ExerciseType.DANCING
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> ExerciseType.YOGA
        else -> ExerciseType.OTHER
    }

    /** Share of the shorter session that overlaps the other (0-1). */
    fun overlap(aStart: Int, aMin: Double, bStart: Int, bMin: Double): Double {
        val s = maxOf(aStart.toDouble(), bStart.toDouble()); val e = minOf(aStart + aMin, bStart + bMin)
        return if (e <= s) 0.0 else (e - s) / minOf(aMin, bMin).coerceAtLeast(1.0)
    }
    /**
     * Treat sessions as duplicates only when both start and end times closely match.
     * A short workout contained inside a longer one is not automatically discarded.
     */
    fun sameWorkoutWindow(aStart: Int, aMin: Double, bStart: Int, bMin: Double): Boolean {
        if (aMin <= 0.0 || bMin <= 0.0) return false
        val startClose = abs(aStart - bStart) <= 10
        val endClose = abs((aStart + aMin) - (bStart + bMin)) <= 10.0
        return startClose && endClose
    }

    /** Writes water logged in Lemy to Health Connect, if allowed. Failures are silent: Lemy's own record is the source of truth. */
    suspend fun writeWater(ctx: Context, epochDay: Long, minute: Int, ml: Int, id: Long) = runCatching {
        if (!isAvailable(ctx)) return@runCatching
        val client = HealthConnectClient.getOrCreate(ctx)
        if (HealthPermission.getWritePermission(HydrationRecord::class) !in client.permissionController.getGrantedPermissions()) return@runCatching
        val t = LocalDate.ofEpochDay(epochDay).atStartOfDay(Dates.zone).plusMinutes(minute.toLong())
        client.insertRecords(listOf(HydrationRecord(t.toInstant(), t.offset, t.plusMinutes(1).toInstant(), t.offset, Volume.milliliters(ml.toDouble()),
            Metadata.manualEntry(clientRecordId = "leanline-water-$id"))))
    }

    suspend fun writeWeight(ctx: Context, epochDay: Long, minute: Int, kg: Double, id: Long) = runCatching {
        if (!isAvailable(ctx)) return@runCatching
        val client = HealthConnectClient.getOrCreate(ctx)
        if (HealthPermission.getWritePermission(WeightRecord::class) !in client.permissionController.getGrantedPermissions()) return@runCatching
        val t = LocalDate.ofEpochDay(epochDay).atStartOfDay(Dates.zone).plusMinutes(minute.toLong())
        client.insertRecords(listOf(WeightRecord(t.toInstant(), t.offset, Mass.kilograms(kg), Metadata.manualEntry(clientRecordId = "leanline-weight-$id"))))
    }

    private fun dayStart(d: Long): Instant = LocalDate.ofEpochDay(d).atStartOfDay(Dates.zone).toInstant()
    private fun epochDay(i: Instant): Long = i.atZone(Dates.zone).toLocalDate().toEpochDay()
    private fun minuteOf(i: Instant): Int = i.atZone(Dates.zone).toLocalTime().let { it.hour * 60 + it.minute }

    /**
     * Pulls the last [days] days. Daily totals use Health Connect's own aggregation, which de-duplicates overlapping
     * data from several apps by your Health Connect app priority. Weights and workouts are de-duplicated by record id,
     * and against your own manual entries.
     */
    suspend fun sync(ctx: Context, dao: LeanDao, days: Int = 14): String {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!isAvailable(ctx)) return "Health Connect isn't available on this phone"
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = client.permissionController.getGrantedPermissions()
        if (granted.isEmpty()) return "No Health Connect permissions granted yet"
        fun has(r: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) = HealthPermission.getReadPermission(r) in granted

        val sources = prefs.getStringSet("sources", emptySet())!!.toMutableSet()
        val today = Dates.today()
        var weights = 0; var workouts = 0; var dayCount = 0
        val errors = mutableListOf<String>()

        // ---- daily totals ----
        for (d in (today - days + 1)..today) {
            val range = TimeRangeFilter.between(dayStart(d), dayStart(d + 1))
            val existing = dao.dayNow(d) ?: DayEntity(d)
            var upd = existing
            try {
                if (has(StepsRecord::class) && existing.stepsSource != "Manual") {
                    val r = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), range))
                    r[StepsRecord.COUNT_TOTAL]?.let { steps ->
                        val origins = r.dataOrigins.map { appName(it.packageName) }
                        sources += origins
                        // If the phone's own count is higher today (Health Connect lags), keep that instead.
                        val phone = if (d == today) uk.matty77o.leanline.move.PhoneSteps.today(ctx) else null
                        upd = if (phone != null && phone > steps) upd.copy(steps = phone.toInt(), stepsSource = uk.matty77o.leanline.move.PhoneSteps.SOURCE)
                            else upd.copy(steps = steps.toInt(), stepsSource = origins.firstOrNull() ?: "Health Connect")
                    }
                }
                if (has(DistanceRecord::class)) client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL), range))[DistanceRecord.DISTANCE_TOTAL]
                    ?.let { upd = upd.copy(distanceKm = it.inKilometers) }
                if (has(HydrationRecord::class)) {
                    // Sum other apps' drinks only, so water logged in Lemy (and written to Health Connect) isn't counted twice
                    val recs = client.readRecords(ReadRecordsRequest(HydrationRecord::class, range)).records.filter { it.metadata.dataOrigin.packageName != ctx.packageName }
                    upd = upd.copy(hcWaterMl = recs.sumOf { it.volume.inMilliliters }.toInt())
                }
                if (has(ActiveCaloriesBurnedRecord::class)) client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]
                    ?.let { upd = upd.copy(hcActiveKcal = it.inKilocalories) }
                if (has(TotalCaloriesBurnedRecord::class)) client.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), range))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]
                    ?.let { upd = upd.copy(hcTotalKcal = it.inKilocalories) }
            } catch (e: Exception) { errors += "Daily totals: ${e.message}" }
            if (upd != existing) { dao.saveDay(upd); dayCount++ }
        }

        val all = TimeRangeFilter.between(dayStart(today - days + 1).minus(Duration.ofHours(12)), Instant.now())

        // ---- sleep: sessions are assigned to the day you wake up; overlapping sessions from different apps are merged ----
        if (has(SleepSessionRecord::class)) try {
            val sessions = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, all)).records
            sessions.groupBy { epochDay(it.endTime) }.forEach { (d, list) ->
                val merged = mutableListOf<Pair<Instant, Instant>>()
                list.map { it.startTime to it.endTime }.sortedBy { it.first }.forEach { (s, e) ->
                    val last = merged.lastOrNull()
                    if (last != null && !s.isAfter(last.second)) merged[merged.size - 1] = last.first to maxOf(last.second, e) else merged += s to e
                }
                val hours = merged.sumOf { Duration.between(it.first, it.second).toMinutes() } / 60.0
                val existing = dao.dayNow(d) ?: DayEntity(d)
                if (existing.sleepSource != "Manual" && hours > 0) {
                    val main = list.maxByOrNull { Duration.between(it.startTime, it.endTime) }!!
                    // Label the provider that supplied the longest session, not whichever record sorted first.
                    val origin = appName(main.metadata.dataOrigin.packageName); sources += origin
                    val stages = list.flatMap { it.stages }
                    fun intervals(vararg types: Int) = stages.filter { it.stage in types }.map { it.startTime to it.endTime }
                    val stageTotals = SleepStageMath.bounded(
                        intervals(SleepSessionRecord.STAGE_TYPE_DEEP),
                        intervals(SleepSessionRecord.STAGE_TYPE_REM),
                        intervals(SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING),
                        intervals(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED),
                        merged.sumOf { Duration.between(it.first, it.second).toMinutes() }.toInt()
                    )
                    val bedLocal = main.startTime.atZone(Dates.zone); val wakeLocal = main.endTime.atZone(Dates.zone)
                    val bedMin = bedLocal.hour * 60 + bedLocal.minute + if (bedLocal.toLocalDate().toEpochDay() == d) 1440 else 0
                    dao.saveDay(existing.copy(sleepHours = hours, sleepSource = origin, bedtimeMin = bedMin, wakeMin = wakeLocal.hour * 60 + wakeLocal.minute,
                        deepMin = stageTotals.deepMinutes.takeIf { stages.isNotEmpty() }, remMin = stageTotals.remMinutes.takeIf { stages.isNotEmpty() },
                        lightMin = stageTotals.lightMinutes.takeIf { stages.isNotEmpty() }, awakeMin = stageTotals.awakeMinutes.takeIf { stages.isNotEmpty() },
                        sleepInterruptions = stages.count { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_OUT_OF_BED }.takeIf { stages.isNotEmpty() }))
                }
            }
        } catch (e: Exception) { errors += "Sleep: ${e.message}" }

        // ---- weight + body fat ----
        if (has(WeightRecord::class)) try {
            val fats = if (has(BodyFatRecord::class)) client.readRecords(ReadRecordsRequest(BodyFatRecord::class, all)).records else emptyList()
            val lean = if (has(LeanBodyMassRecord::class)) runCatching { client.readRecords(ReadRecordsRequest(LeanBodyMassRecord::class, all)).records }.getOrDefault(emptyList()) else emptyList()
            val bone = if (has(BoneMassRecord::class)) runCatching { client.readRecords(ReadRecordsRequest(BoneMassRecord::class, all)).records }.getOrDefault(emptyList()) else emptyList()
            val water = if (has(BodyWaterMassRecord::class)) runCatching { client.readRecords(ReadRecordsRequest(BodyWaterMassRecord::class, all)).records }.getOrDefault(emptyList()) else emptyList()
            val bmr = if (has(BasalMetabolicRateRecord::class)) runCatching { client.readRecords(ReadRecordsRequest(BasalMetabolicRateRecord::class, all)).records }.getOrDefault(emptyList()) else emptyList()
            fun near(t: Instant, other: Instant) = abs(Duration.between(other, t).toMinutes()) <= 10
            for (w in client.readRecords(ReadRecordsRequest(WeightRecord::class, all)).records) {
                if (w.metadata.dataOrigin.packageName == ctx.packageName) continue   // our own write-back
                val d = epochDay(w.time); val kg = w.weight.inKilograms
                val manualSame = dao.weightsOn(d).any { it.externalId == null && abs(it.kg - kg) < 0.15 }
                if (manualSame) continue
                val bf = fats.firstOrNull { abs(Duration.between(it.time, w.time).toMinutes()) <= 10 }?.percentage?.value
                val origin = appName(w.metadata.dataOrigin.packageName); sources += origin
                if (dao.insertWeightIgnore(WeightEntity(epochDay = d, minuteOfDay = minuteOf(w.time), kg = kg, bodyFatPct = bf,
                        source = origin, externalId = "hc:" + w.metadata.id,
                        leanKg = lean.firstOrNull { near(it.time, w.time) }?.mass?.inKilograms,
                        boneKg = bone.firstOrNull { near(it.time, w.time) }?.mass?.inKilograms,
                        waterKg = water.firstOrNull { near(it.time, w.time) }?.mass?.inKilograms,
                        bmrKcal = bmr.firstOrNull { near(it.time, w.time) }?.basalMetabolicRate?.inKilocaloriesPerDay)) > 0) weights++
            }
        } catch (e: Exception) { errors += "Weight: ${e.message}" }

        // ---- workouts ----
        if (has(ExerciseSessionRecord::class)) try {
            for (s in client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, all)).records) {
                if (s.metadata.dataOrigin.packageName == ctx.packageName) continue   // Lemy's own write-back
                val range = TimeRangeFilter.between(s.startTime, s.endTime)
                val kcal = if (has(ActiveCaloriesBurnedRecord::class)) runCatching {
                    client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                }.getOrNull() else null
                val hr = if (has(HeartRateRecord::class)) runCatching {
                    client.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG), range))[HeartRateRecord.BPM_AVG]?.toDouble()
                }.getOrNull() else null
                val dist = if (has(DistanceRecord::class)) runCatching {
                    client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL), range))[DistanceRecord.DISTANCE_TOTAL]?.inKilometers
                }.getOrNull() else null
                val type = mapType(s.exerciseType)
                // Steps the counter picked up during the session (football, HIIT, elliptical…), so they're not counted twice.
                // For walks with a measured distance, the steps also teach Lemy your real stride.
                val sessionSteps = if ((!type.stepBased || dist != null) && has(StepsRecord::class)) runCatching {
                    client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), range))[StepsRecord.COUNT_TOTAL]?.toInt()
                }.getOrNull() else null
                val origin = appName(s.metadata.dataOrigin.packageName); sources += origin
                val minutes = Duration.between(s.startTime, s.endTime).toMinutes().toDouble()
                if (minutes < 1) continue
                val day = epochDay(s.startTime); val start = minuteOf(s.startTime)
                // Same workout recorded by two apps (e.g. Google Fit and Samsung Health): skip if it overlaps an existing one by > 50 %
                if (dao.exercisesOn(day).any {
                        it.externalId != "hc:" + s.metadata.id &&
                            sameWorkoutWindow(it.minuteOfDay, it.minutes, start, minutes)
                    }) continue
                if (dao.insertExerciseIgnore(ExerciseEntity(epochDay = day, minuteOfDay = start, type = type.name,
                        intensity = Intensity.MODERATE.name, minutes = minutes, distanceKm = dist, avgHr = hr, claimedKcal = kcal, useClaimed = false,
                        countedInSteps = type.stepBased, notes = s.title ?: "", source = origin, externalId = "hc:" + s.metadata.id,
                        claimedType = if (kcal != null) "ACTIVE" else null, sessionSteps = sessionSteps)) > 0) workouts++
            }
            runCatching { uk.matty77o.leanline.track.Stride.recompute(ctx) }
        } catch (e: Exception) { errors += "Workouts: ${e.message}" }

        // Clean up duplicates imported before de-duplication existed (keeps the first one recorded)
        for (d in (today - days + 1)..today) {
            val list = dao.exercisesOn(d).filter { it.externalId != null }.sortedBy { it.id }
            val kept = mutableListOf<ExerciseEntity>()
            for (e in list) {
                if (kept.any { sameWorkoutWindow(it.minuteOfDay, it.minutes, e.minuteOfDay, e.minutes) }) dao.deleteExercise(e) else kept += e
            }
        }

        val wrote = runCatching { HealthWrite.mirror(ctx, dao) }.onFailure { errors += "Writing to Health Connect: ${it.message}" }.getOrNull()
        val summary = "Updated $dayCount days, $weights new weigh-ins, $workouts new workouts" + (wrote?.let { ". $it" } ?: "")
        prefs.edit().putLong("last", System.currentTimeMillis()).putStringSet("sources", sources)
            .putString("error", errors.takeIf { it.isNotEmpty() }?.joinToString("\n")).putString("summary", summary).apply()
        return if (errors.isEmpty()) summary else "$summary (some data couldn't be read)"
    }
}
