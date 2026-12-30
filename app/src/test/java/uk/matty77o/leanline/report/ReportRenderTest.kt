package uk.matty77o.leanline.report

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Renders a report for an entirely made-up sample patient to PNGs (attached to each release) and checks the
 * glucose maths. No real person's data is used here: this file is in a public repository.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ReportRenderTest {
    // The app sets this at start-up; the tests use a plain Application, so set it here to draw Lemy's real icon.
    @org.junit.Before fun logo() { uk.matty77o.leanline.report.DoctorReport.appContext = androidx.test.core.app.ApplicationProvider.getApplicationContext() }

    private val zone = ZoneId.of("UTC")
    private val from = java.time.LocalDate.of(2030, 1, 7).toEpochDay()
    private val to = from + 27

    /** Synthetic CGM trace: a gentle daily curve with three meal bumps and noise. */
    private fun syntheticCgm(): List<Pair<Long, Double>> {
        val rnd = Random(4)
        val start = java.time.LocalDate.ofEpochDay(from).atStartOfDay(zone).toInstant().toEpochMilli()
        return (0 until 28 * 288).map { i ->
            val hour = (i % 288) / 12.0
            fun bump(at: Double, size: Double) = size * exp(-((hour - at - 0.9) * (hour - at - 0.9)) / 0.6)
            val day = i / 288
            val dinner = 3.0 + (day * 37 % 7) * 0.8          // some evenings much bigger than others
            val v = 6.4 + 0.5 * sin(hour / 24 * 2 * PI) + bump(8.0, 3.6) + bump(13.0, 2.6) + bump(19.0, dinner) + (rnd.nextDouble() - 0.5) * 2.6 -
                (if (hour in 3.0..4.5 && day % 9 == 0) 2.8 else 0.0)
            start + i * 5 * 60_000L to v.coerceIn(2.8, 18.0)
        }
    }

    internal fun sample(): ReportData {
        val rnd = Random(9)
        val weights = (0..27).filter { it % 2 == 0 }.map { from + it to 95.0 - it * 0.08 + (rnd.nextDouble() - 0.5) * 0.9 }
        val trend = (0..27).map { from + it to 94.9 - it * 0.078 }
        val meals = listOf(
            MealRow(from + 25, "BREAKFAST", "Example cereal, example milk, example orange juice", 410.0, 72.0, 5.4, 9.6),
            MealRow(from + 24, "DINNER", "Example pasta bake, example garlic bread", 820.0, 96.0, 6.1, 10.2),
            MealRow(from + 26, "LUNCH", "Example sandwich, example crisps", 560.0, 58.0, 5.8, 8.4),
            MealRow(from + 23, "SNACKS", "Example cereal bar", 190.0, 24.0, 6.4, 7.6),
            MealRow(from + 27, "DINNER", "Example chicken salad", 430.0, 14.0, 6.0, 6.6))
        return ReportData(from, to, weights, trend, 25, 2180.0, 230.0, 118.0, 78.0, 70.0, 24.0, 2200.0, 8120.0, 28, 9, 360.0, 7.1,
            DoctorReport.glucoseStats(syntheticCgm(), 28, zone), meals, "Sample Patient (example data)", 45, "FEMALE", 168.0, 80.0, false, to + 1,
            toilet = (0..27).flatMap { dd ->
                val day = from + dd
                (0 until 6).map { k -> ToiletVisit(day, 420 + k * 150, true, false, if (k % 3 == 0) 180 + k * 20 else null, 2 + (dd + k) % 4, k % 4, false, null, null, null) } +
                    (if (dd % 3 != 0) listOf(ToiletVisit(day, 150, true, false, null, 3, 1, true, null, null, null), ToiletVisit(day, 290, true, false, null, 4, 1, true, null, null, null))
                        else listOf(ToiletVisit(day, 200, true, false, null, 3, 0, true, null, null, null))) +
                    (if (dd % 2 == 0) listOf(ToiletVisit(day, 480, false, true, null, null, null, false, 2 + dd % 4, listOf("SMALL", "MEDIUM", "LARGE")[dd % 3], dd % 5 == 0)) else emptyList())
            },
            avgFluidMl = 1350.0, avgEveningFluidMl = 420.0, fluidDays = 26,
            sleepNights = 27, avgBedMin = 1405, avgWakeMin = 410, avgInterruptions = 2.1, avgDeepMin = 62.0, avgRemMin = 88.0,
            waistCm = 98.0, waistDay = to - 2,
            daily = (0..27).map { dd -> DailyRow(from + dd, if (dd % 9 == 4) null else 1900.0 + (dd * 53 % 7) * 90, 5200 + (dd * 37 % 9) * 700,
                6.4 + (dd % 4) * 0.4, 1200 + (dd % 5) * 120, null, 6.6 + (dd % 5) * 0.3, 78.0 - (dd % 6) * 3) },
            avgSalt = 7.2, avgSatFat = 29.0, firstMealMin = 455, lastMealMin = 1270, lateEnergyPct = 22.0,
            exerciseTypes = listOf(Triple("Walking", 6, 210.0), Triple("Home workout / HIIT", 3, 45.0)),
            moods = sampleMoods(),
            // Made-up seizure events across earlier months (for the per-month line) and one in this period.
            seizureEvents = listOf(seizureAt(to - 3, 14 * 60 + 20, 95)),
            seizureHistory = listOf(seizureAt(to - 150, 9 * 60, 60), seizureAt(to - 120, 20 * 60, null), seizureAt(to - 118, 7 * 60, 40),
                seizureAt(to - 60, 13 * 60, 120), seizureAt(to - 3, 14 * 60 + 20, 95)),
            seizureFinding = mapOf(seizureAt(to - 150, 9 * 60, 60).recordedAtMs to uk.matty77o.leanline.engine.SeizureGlucose.Finding.NOT_LOW_AT_START,
                seizureAt(to - 120, 20 * 60, null).recordedAtMs to uk.matty77o.leanline.engine.SeizureGlucose.Finding.LOW_AT_START,
                seizureAt(to - 118, 7 * 60, 40).recordedAtMs to uk.matty77o.leanline.engine.SeizureGlucose.Finding.NOT_LOW_AT_START,
                seizureAt(to - 60, 13 * 60, 120).recordedAtMs to uk.matty77o.leanline.engine.SeizureGlucose.Finding.NO_READING,
                seizureAt(to - 3, 14 * 60 + 20, 95).recordedAtMs to uk.matty77o.leanline.engine.SeizureGlucose.Finding.LOW_AT_START),
            seizureGlucose = mapOf(seizureAt(to - 3, 14 * 60 + 20, 95).recordedAtMs to "Glucose was low when it started (2.8 mmol/L). Low glucose can bring on a seizure, so tell your diabetes team."))
    }

    private fun seizureAt(day: Long, minute: Int, sec: Int?) = uk.matty77o.leanline.engine.SeizureEvent(
        java.time.LocalDate.ofEpochDay(day).atStartOfDay(uk.matty77o.leanline.data.Dates.zone).toInstant().toEpochMilli() + minute * 60_000L,
        durationSec = sec, convulsive = true)

    /** Made-up mood check-ins: three a day, mostly fine, some low afternoons. */
    private fun sampleMoods(): List<MoodRow> {
        val moods = listOf("GOOD", "OKAY", "LOW", "GREAT", "TIRED", "STRESSED", "GOOD", "BORED")
        val slots = listOf("MORNING" to 10, "AFTERNOON" to 15, "EVENING" to 22)
        return (0 until 28).flatMap { day -> slots.mapIndexed { i, (slot, h) ->
            val k = (day * 3 + i) % moods.size
            val promised = k % 3 != 2
            MoodRow(java.time.LocalDate.ofEpochDay(from + day).atTime(h, 2).atZone(zone).toInstant().toEpochMilli(), slot, moods[k],
                if (slot == "EVENING") "5 minutes walking round the house or marching on the spot" else "a brief stroll outside", promised, if (promised) k % 4 != 1 else false)
        } }
    }

    @Test fun glucoseMathsMatchStandards() {
        val flat = (0 until 300).map { it * 300_000L to 7.0 }
        val g = DoctorReport.glucoseStats(flat, 1, zone)!!
        // GMI for a mean of 7.0 mmol/L (126 mg/dL) is 3.31 + 0.02392 × 126.1 ≈ 6.33%
        assertEquals(6.33, g.gmiPct, 0.02)
        assertEquals(0.0, g.cv, 1e-9)
        assertEquals(100.0, g.inRangePct, 1e-9)
    }

    @Test fun observationsAreFactual() {
        val obs = DoctorReport.observations(sample())
        assertTrue(obs.toString(), obs.any { it.startsWith("Night-time urination") })
        assertTrue(obs.any { it.startsWith("Logged fluid intake") })
        assertTrue(obs.any { it.startsWith("Waist-to-height ratio") })
        assertTrue(obs.none { it.contains("diagnos", true) || it.contains("you should", true) })
    }

    @Test fun moodStatsCount() {
        val ms = DoctorReport.moodStats(sampleMoods(), zone)!!
        assertEquals(84, ms.total); assertEquals(28, ms.days)
        assertEquals(ms.total, ms.agreed + ms.declined)
        assertTrue(ms.done <= ms.agreed)
    }

    @Test fun lemySummaryIsLifestyleOnly() {
        val s = DoctorReport.lemySummary(sample())
        assertTrue(s.headline.isNotBlank())
        assertTrue(s.questions.isNotEmpty())
        val all = (s.goingWell + s.workOn + s.suggestions + s.questions).joinToString(" ").lowercase()
        // Never prescribes: no doses or units, no diagnosis words.
        listOf("units of", "increase your insulin", "reduce your insulin", "you have diabetes", "diagnos").forEach { assertTrue(it, it !in all) }
    }

    /** The website's example: an everyday weight-loss profile (no diabetes, seizures or toilet log), all made up. */
    @Test fun renderWebsiteSample() {
        val d = sample().copy(
            health = uk.matty77o.leanline.engine.HealthProfile(goals = setOf(uk.matty77o.leanline.engine.HealthProfile.Goal.LOSE_WEIGHT),
                diabetes = uk.matty77o.leanline.engine.HealthProfile.Diabetes.NONE),
            usesInsulin = false, toilet = emptyList(), seizureEvents = emptyList(), seizureHistory = emptyList(),
            seizureFinding = emptyMap(), seizureGlucose = emptyMap())
        assertTrue(!DoctorReport.showsGlucose(d))
        val dir = File("build/lemy-preview").apply { mkdirs() }
        val scale = 2f
        var bmp: Bitmap? = null
        var n = 0
        fun save() { bmp?.let { b -> File(dir, "web-report-page-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        DoctorReport.render(d) { page ->
            save(); n = page
            bmp = Bitmap.createBitmap((DoctorReport.W * scale).toInt(), (DoctorReport.H * scale).toInt(), Bitmap.Config.ARGB_8888)
            Canvas(bmp!!).apply { scale(scale, scale) }
        }
        save()
    }

    @Test fun renderSample() {
        val dir = File("build/lemy-preview").apply { mkdirs() }
        val scale = 2f
        var bmp: Bitmap? = null
        var n = 0
        fun save() { bmp?.let { b -> File(dir, "report-page-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        val pages = DoctorReport.render(sample()) { page ->
            save(); n = page
            bmp = Bitmap.createBitmap((DoctorReport.W * scale).toInt(), (DoctorReport.H * scale).toInt(), Bitmap.Config.ARGB_8888)
            Canvas(bmp!!).apply { scale(scale, scale) }
        }
        save()
        assertTrue(pages >= 4)
    }
}
