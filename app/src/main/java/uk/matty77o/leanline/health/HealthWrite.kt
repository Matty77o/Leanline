package uk.matty77o.leanline.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.LeanDao
import uk.matty77o.leanline.engine.ExerciseType
import java.time.LocalDate

/**
 * Copies what you log in Leanline into Health Connect, so Google Fit, Samsung Health, Nothing Health and other apps
 * can show it: food (as nutrition, by meal) and workouts done in Leanline (Lemy's lock, workouts you add, GPS walks).
 * Each Leanline entry has a fixed id in Health Connect, so editing it updates the copy and deleting it removes it.
 * Only runs when you've allowed the matching "Write" permission. Water and weigh-ins are written as you log them.
 *
 * Workouts are written as sessions without calories: phones and watches already count the energy, and writing it
 * again would add it twice in other apps (and in Leanline's own daily total read back from Health Connect).
 */
object HealthWrite {
    val PERMISSIONS: Map<String, String> = linkedMapOf(
        HealthPermission.getWritePermission(NutritionRecord::class) to "Write: food you log (calories, protein, carbs, sugar, fat, fibre, salt)",
        HealthPermission.getWritePermission(ExerciseSessionRecord::class) to "Write: workouts done in Leanline (${uk.matty77o.leanline.lemy.LemyName.value}'s lock, workouts you add, GPS walks)"
    )

    private fun mealType(m: String) = when (m.uppercase()) {
        "BREAKFAST" -> MealType.MEAL_TYPE_BREAKFAST
        "LUNCH" -> MealType.MEAL_TYPE_LUNCH
        "DINNER" -> MealType.MEAL_TYPE_DINNER
        "SNACK", "SNACKS" -> MealType.MEAL_TYPE_SNACK
        else -> MealType.MEAL_TYPE_UNKNOWN
    }

    private fun hcType(t: String) = when (runCatching { ExerciseType.valueOf(t) }.getOrNull()) {
        ExerciseType.WALKING -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        ExerciseType.RUNNING -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        ExerciseType.HIKING -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        ExerciseType.CYCLING -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        ExerciseType.SWIMMING -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        ExerciseType.WEIGHTS -> ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING
        ExerciseType.ROWING -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
        ExerciseType.ELLIPTICAL -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
        ExerciseType.FOOTBALL -> ExerciseSessionRecord.EXERCISE_TYPE_SOCCER
        ExerciseType.DANCING -> ExerciseSessionRecord.EXERCISE_TYPE_DANCING
        ExerciseType.HOME_WORKOUT, ExerciseType.GYM_CIRCUIT -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }

    /** A version that changes whenever the entry's values change, so Health Connect replaces the old copy. */
    private fun version(vararg parts: Any?): Long = parts.contentDeepHashCode().toLong() and 0x7fffffffL

    private fun food(f: FoodLogEntity): NutritionRecord {
        val start = LocalDate.ofEpochDay(f.epochDay).atStartOfDay(Dates.zone).plusMinutes(f.minuteOfDay.toLong())
        return NutritionRecord(
            startTime = start.toInstant(), startZoneOffset = start.offset,
            endTime = start.plusMinutes(1).toInstant(), endZoneOffset = start.offset,
            metadata = Metadata.manualEntry(clientRecordId = "leanline-food-${f.id}",
                clientRecordVersion = version(f.epochDay, f.minuteOfDay, f.meal, f.name, f.grams, f.kcal, f.protein, f.fat, f.satFat, f.carbs, f.sugars, f.fibre, f.salt)),
            energy = Energy.kilocalories(f.kcal.coerceAtLeast(0.0)),
            protein = Mass.grams(f.protein.coerceAtLeast(0.0)),
            totalFat = Mass.grams(f.fat.coerceAtLeast(0.0)),
            saturatedFat = Mass.grams(f.satFat.coerceAtLeast(0.0)),
            totalCarbohydrate = Mass.grams(f.carbs.coerceAtLeast(0.0)),
            sugar = Mass.grams(f.sugars.coerceAtLeast(0.0)),
            dietaryFiber = Mass.grams(f.fibre.coerceAtLeast(0.0)),
            // UK labels give salt; Health Connect stores sodium (salt ÷ 2.5).
            sodium = Mass.grams((f.salt / 2.5).coerceAtLeast(0.0)),
            name = f.name.take(100),
            mealType = mealType(f.meal))
    }

    private fun workout(e: ExerciseEntity): ExerciseSessionRecord {
        val start = LocalDate.ofEpochDay(e.epochDay).atStartOfDay(Dates.zone).plusMinutes(e.minuteOfDay.toLong())
        val end = start.plusSeconds((e.minutes.coerceAtLeast(1.0) * 60).toLong())
        return ExerciseSessionRecord(
            startTime = start.toInstant(), startZoneOffset = start.offset, endTime = end.toInstant(), endZoneOffset = end.offset,
            metadata = Metadata.manualEntry(clientRecordId = "leanline-workout-${e.id}",
                clientRecordVersion = version(e.epochDay, e.minuteOfDay, e.minutes, e.type, e.notes)),
            exerciseType = hcType(e.type),
            title = (e.notes.takeIf { it.isNotBlank() && !it.startsWith("≈") } ?: "Leanline").take(100),
            notes = "From Leanline (${e.source})")
    }

    /** Workouts that started in Leanline, not ones read from Health Connect, and not GPS stretches of another app's walk. */
    fun ownWorkouts(list: List<ExerciseEntity>): List<ExerciseEntity> {
        val hidden = uk.matty77o.leanline.engine.WalkGroups.hidden(uk.matty77o.leanline.ui.screens.walkGroups(list))
        return list.filter { it.externalId == null && it.id !in hidden && it.minutes > 0 }
    }

    /** Brings Health Connect's copy of the last [days] days in line with Leanline. Returns a short summary, or null if not allowed. */
    suspend fun mirror(ctx: Context, dao: LeanDao, days: Int = 3): String? {
        if (!HealthSync.isAvailable(ctx)) return null
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = client.permissionController.getGrantedPermissions()
        val today = Dates.today()
        val from = today - (days - 1)
        val range = TimeRangeFilter.between(LocalDate.ofEpochDay(from).atStartOfDay(Dates.zone).toInstant(),
            LocalDate.ofEpochDay(today + 1).atStartOfDay(Dates.zone).toInstant())
        val ours = setOf(DataOrigin(ctx.packageName))
        val done = mutableListOf<String>()

        if (HealthPermission.getWritePermission(NutritionRecord::class) in granted) {
            val logs = dao.logsRange(from, today)
            if (logs.isNotEmpty()) client.insertRecords(logs.map(::food))
            val keep = logs.map { "leanline-food-${it.id}" }.toSet()
            val stale = runCatching { client.readRecords(ReadRecordsRequest(NutritionRecord::class, range, dataOriginFilter = ours)).records }
                .getOrDefault(emptyList()).mapNotNull { it.metadata.clientRecordId }.filter { it.startsWith("leanline-food-") && it !in keep }
            if (stale.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), stale)
            done += "${logs.size} foods"
        }
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) in granted) {
            val ex = ownWorkouts(dao.exercisesRange(from, today))
            if (ex.isNotEmpty()) client.insertRecords(ex.map(::workout))
            val keep = ex.map { "leanline-workout-${it.id}" }.toSet()
            val stale = runCatching { client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range, dataOriginFilter = ours)).records }
                .getOrDefault(emptyList()).mapNotNull { it.metadata.clientRecordId }.filter { it.startsWith("leanline-workout-") && it !in keep }
            if (stale.isNotEmpty()) client.deleteRecords(ExerciseSessionRecord::class, emptyList(), stale)
            done += "${ex.size} workouts"
        }
        return done.takeIf { it.isNotEmpty() }?.joinToString(" and ")?.let { "Wrote $it to Health Connect" }
    }
}
