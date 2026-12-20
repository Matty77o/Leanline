package uk.matty77o.leanline.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.matty77o.leanline.engine.ActivityLevel
import uk.matty77o.leanline.engine.ExercisePlanner
import uk.matty77o.leanline.engine.FastingGuide
import uk.matty77o.leanline.engine.HealthProfile
import uk.matty77o.leanline.engine.HealthProfile.Diabetes
import uk.matty77o.leanline.engine.HealthProfile.EnergyMode
import uk.matty77o.leanline.engine.HealthProfile.Goal
import uk.matty77o.leanline.engine.Metabolic
import uk.matty77o.leanline.engine.Recommender
import uk.matty77o.leanline.engine.Sex
import uk.matty77o.leanline.engine.TargetCalculator

/**
 * Every profile type and goal combination from the 2.5 brief, with made-up people only. Checks that targets,
 * fasting guidance, recommendations, exercise plans and the doctor's report all change with the profile, that
 * irrelevant sections disappear and relevant ones appear.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ProfileMatrixTest {
    private val m = Metabolic(Sex.FEMALE, 40, 165.0, ActivityLevel.MIXED, 6000, 0.0)
    private val weight = 85.0; private val target = 70.0

    private val t1 = HealthProfile.Type1(delivery = HealthProfile.Delivery.PUMP, insulinTypes = "Example rapid insulin", cgm = true, closedLoop = true, carbCounting = true, carbRatio = "1:10 (example)")
    private val t2Met = HealthProfile.Type2(metformin = true, fingerPrick = true)
    private val t2Su = HealthProfile.Type2(hypoRiskMedicine = true, hypos = true)

    private val profiles: Map<String, HealthProfile> = linkedMapOf(
        "1 T1 lose" to HealthProfile(setOf(Goal.LOSE_WEIGHT), diabetes = Diabetes.TYPE1, type1 = t1),
        "2 T1 maintain" to HealthProfile(setOf(Goal.MAINTAIN), diabetes = Diabetes.TYPE1, type1 = t1),
        "3 T1 muscle" to HealthProfile(setOf(Goal.BUILD_MUSCLE), muscleMode = HealthProfile.MuscleMode.LEAN_SURPLUS, diabetes = Diabetes.TYPE1, type1 = t1),
        "4 T2 lose" to HealthProfile(setOf(Goal.LOSE_WEIGHT), diabetes = Diabetes.TYPE2, type2 = t2Met),
        "5 T2 maintain" to HealthProfile(setOf(Goal.MAINTAIN), diabetes = Diabetes.TYPE2, type2 = t2Met),
        "6 T2 muscle" to HealthProfile(setOf(Goal.BUILD_MUSCLE), diabetes = Diabetes.TYPE2, type2 = t2Su),
        "7 none lose" to HealthProfile(setOf(Goal.LOSE_WEIGHT), diabetes = Diabetes.NONE),
        "8 none keep off" to HealthProfile(setOf(Goal.MAINTAIN_AFTER_LOSS), diabetes = Diabetes.NONE),
        "9 none muscle" to HealthProfile(setOf(Goal.BUILD_MUSCLE, Goal.BUILD_STRENGTH), muscleMode = HealthProfile.MuscleMode.LEAN_SURPLUS, diabetes = Diabetes.NONE,
            experience = HealthProfile.Experience.ADVANCED, exerciseDaysPerWeek = 5, gym = true),
        "10 none general" to HealthProfile(setOf(Goal.GENERAL_HEALTH, Goal.CARDIO_FITNESS), diabetes = Diabetes.NONE),
        "11 prediabetes weight" to HealthProfile(setOf(Goal.LOSE_WEIGHT, Goal.NUTRITION_HABITS), diabetes = Diabetes.PREDIABETES),
        "12 combined" to HealthProfile(setOf(Goal.LOSE_WEIGHT, Goal.BUILD_MUSCLE, Goal.CARDIO_FITNESS, Goal.GLUCOSE), diabetes = Diabetes.TYPE2, type2 = t2Met),
        "13 T2 insulin" to HealthProfile(setOf(Goal.GLUCOSE), diabetes = Diabetes.TYPE2, type2 = HealthProfile.Type2(insulin = true), medications = "Example tablet"),
        "14 vegan knee beginner" to HealthProfile(setOf(Goal.LOSE_WEIGHT), diabetes = Diabetes.NONE, diet = setOf(HealthProfile.DietPref.VEGAN),
            allergies = "peanut", limitations = "Example knee pain", experience = HealthProfile.Experience.BEGINNER)
    )

    private fun targets(h: HealthProfile, w: Double = weight) = TargetCalculator.compute(m, w, target, 0.5, health = h)

    @Test fun targetsFollowGoals() {
        val expected = mapOf("1 T1 lose" to EnergyMode.LOSE, "2 T1 maintain" to EnergyMode.MAINTAIN, "3 T1 muscle" to EnergyMode.LEAN_GAIN,
            "4 T2 lose" to EnergyMode.LOSE, "5 T2 maintain" to EnergyMode.MAINTAIN, "6 T2 muscle" to EnergyMode.MAINTAIN, "7 none lose" to EnergyMode.LOSE,
            "8 none keep off" to EnergyMode.MAINTAIN_AFTER_LOSS, "9 none muscle" to EnergyMode.LEAN_GAIN, "10 none general" to EnergyMode.MAINTAIN,
            "11 prediabetes weight" to EnergyMode.LOSE, "12 combined" to EnergyMode.RECOMPOSITION, "13 T2 insulin" to EnergyMode.MAINTAIN, "14 vegan knee beginner" to EnergyMode.LOSE)
        expected.forEach { (k, mode) -> assertEquals(k, mode, targets(profiles.getValue(k)).mode) }
        val lose = targets(profiles.getValue("7 none lose")); val keep = targets(profiles.getValue("8 none keep off")); val gain = targets(profiles.getValue("9 none muscle"))
        assertTrue(lose.kcal < keep.kcal && keep.kcal < gain.kcal)
        assertTrue("muscle gets more protein", gain.protein > keep.protein)
        assertEquals(0.0, keep.deficitKcal, 1e-9)
        assertTrue(gain.deficitKcal < 0)
        // Reaching the target switches a weight-loss goal to maintenance, never further loss.
        assertEquals(EnergyMode.MAINTAIN_AFTER_LOSS, targets(profiles.getValue("7 none lose"), 69.0).mode)
        // Pregnancy: never a deficit.
        assertEquals(0.0, targets(profiles.getValue("7 none lose").copy(pregnant = true)).deficitKcal, 1e-9)
        // Diabetes-only note never appears for people without diabetes.
        assertFalse(lose.notes.any { it.contains("diabetes team") })
        assertTrue(targets(profiles.getValue("4 T2 lose")).notes.any { it.contains("diabetes team") })
    }

    @Test fun fastingIsGated() {
        fun allowed(k: String) = FastingGuide.assess(profiles.getValue(k), 40, 30.0, false).filter(FastingGuide::allowed).map { it.timing }
        assertEquals(listOf(HealthProfile.MealTiming.TRADITIONAL), allowed("1 T1 lose"))
        assertFalse(HealthProfile.MealTiming.TRE_16_8 in allowed("6 T2 muscle"))           // medicine that can cause hypos
        assertFalse(HealthProfile.MealTiming.TRE_16_8 in allowed("13 T2 insulin"))
        assertEquals(4, allowed("7 none lose").size)
        assertEquals(1, FastingGuide.assess(profiles.getValue("7 none lose").copy(eatingDisorderHistory = true), 40, 30.0, false).count(FastingGuide::allowed))
        assertEquals(1, FastingGuide.assess(profiles.getValue("7 none lose"), 16, 22.0, false).count(FastingGuide::allowed))
        assertEquals(1, FastingGuide.assess(profiles.getValue("7 none lose"), 40, 17.5, false).count(FastingGuide::allowed))
        assertTrue(FastingGuide.ALWAYS.any { it.contains("make up for") })
    }

    private fun recs(k: String, protein: Double = 50.0, sugars: Double = 120.0, rate: Double? = null, weeks: Int = 0) =
        Recommender.make(Recommender.Input(profiles.getValue(k), targets(profiles.getValue(k)), 6, 1800.0, protein, 12.0, sugars, 15.0, 5.0, 200.0,
            rate, weeks, weight, 1, 0, 5000.0, 6000)).map { it.id }

    @Test fun recommendationsDifferAndExplain() {
        assertTrue("protein" in recs("9 none muscle"))
        assertTrue("strength" in recs("9 none muscle"))
        assertTrue("t2_carbs" in recs("4 T2 lose"))
        assertTrue("t1_carbs" in recs("1 T1 lose"))
        assertTrue(recs("7 none lose").none { it.startsWith("t1") || it.startsWith("t2") })
        assertTrue("maint_no_deficit" in recs("8 none keep off"))
        assertTrue("maint_losing" in recs("8 none keep off", rate = -0.6, weeks = 3))
        assertTrue("too_fast" in recs("7 none lose", rate = -1.4, weeks = 3))
        assertTrue("gain_none" in recs("9 none muscle", rate = 0.0, weeks = 4))
        assertNotEquals(recs("7 none lose"), recs("9 none muscle"))
        val vegan = Recommender.proteinFoods(profiles.getValue("14 vegan knee beginner"))
        assertTrue(vegan.none { it.contains("chicken") || it.contains("egg") || it.contains("yoghurt or skyr") })
        // Every recommendation explains itself, and none mentions doses.
        profiles.keys.forEach { k ->
            Recommender.make(Recommender.Input(profiles.getValue(k), targets(profiles.getValue(k)), 6, 1800.0, 40.0, 10.0, 150.0, 30.0, 8.0, 200.0, -1.5, 3, weight, 1, 0, 4000.0, 6000))
                .forEach { r -> assertTrue(r.why.isNotBlank()); assertFalse(k, (r.why + r.actions).lowercase().let { it.contains("units of insulin") || it.contains("increase your insulin") || it.contains("reduce your insulin") }) }
        }
    }

    @Test fun exercisePlansFitTheProfile() {
        assertTrue(ExercisePlanner.plan(profiles.getValue("9 none muscle")).headline.contains("Strength") || ExercisePlanner.plan(profiles.getValue("9 none muscle")).headline.contains("Muscle"))
        val knee = ExercisePlanner.plan(profiles.getValue("14 vegan knee beginner"))
        assertTrue(knee.modifications.isNotEmpty())
        assertTrue(knee.days.flatMap { it.items }.none { it.name.contains("swing") || it.name.contains("Barbell") })
        assertTrue(ExercisePlanner.plan(profiles.getValue("1 T1 lose")).safety.any { it.contains("glucose") })
        assertTrue(ExercisePlanner.plan(profiles.getValue("7 none lose")).safety.none { it.contains("glucose") })
        assertEquals(7, ExercisePlanner.plan(profiles.getValue("10 none general")).days.size)
    }

    /** Captures every bit of text drawn on the report's pages. */
    private fun reportText(h: HealthProfile?): String {
        val sb = StringBuilder()
        val base = ReportRenderTest().sample()
        val t = h?.let { targets(it) }
        val d = base.copy(health = h, modeLabel = t?.mode?.label, targetProtein = t?.protein, targetFibre = t?.fibre, targetWaterMl = t?.waterMl,
            strengthSessions = if (h?.goals?.contains(Goal.BUILD_MUSCLE) == true) 8 else 0,
            strengthSets = if (h?.goals?.contains(Goal.BUILD_MUSCLE) == true) mapOf("LEGS" to 24, "PUSH" to 18) else emptyMap(),
            strengthProgress = if (h?.goals?.contains(Goal.BUILD_MUSCLE) == true) listOf(Triple("Example squat", 82.0, 75.0)) else emptyList(),
            previous = PeriodSummary(10, 2100.0, 70.0, 18.0, 230.0, 5200.0, 3, -0.4, 61.0))
        val bmp = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
        DoctorReport.render(d) { _ -> object : Canvas(bmp) {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) { sb.append(text).append('\n'); super.drawText(text, x, y, paint) }
        } }
        return sb.toString().uppercase()
    }

    @Test fun reportsAreGenuinelyDifferent() {
        val texts = profiles.mapValues { (_, h) -> reportText(h) }
        // Glucose pages only where relevant.
        listOf("1 T1 lose", "4 T2 lose", "11 prediabetes weight", "12 combined", "13 T2 insulin").forEach { assertTrue(it, texts.getValue(it).contains("GLUCOSE (CONTINUOUS GLUCOSE MONITORING)")) }
        listOf("7 none lose", "8 none keep off", "9 none muscle", "10 none general", "14 vegan knee beginner").forEach {
            val t = texts.getValue(it)
            assertFalse(it, t.contains("GLUCOSE (CONTINUOUS GLUCOSE MONITORING)")); assertFalse(it, t.contains("TIME IN RANGE")); assertFalse(it, t.contains("GMI"))
        }
        // Goal sections.
        listOf("3 T1 muscle", "9 none muscle", "6 T2 muscle", "12 combined").forEach { assertTrue(it, texts.getValue(it).contains("MUSCLE AND STRENGTH")) }
        assertFalse(texts.getValue("7 none lose").contains("MUSCLE AND STRENGTH"))
        listOf("2 T1 maintain", "5 T2 maintain", "8 none keep off").forEach { assertTrue(it, texts.getValue(it).contains("WEIGHT MAINTENANCE")) }
        assertFalse(texts.getValue("7 none lose").contains("WEIGHT MAINTENANCE"))
        // Type-specific background, labelled as user-entered.
        assertTrue(texts.getValue("1 T1 lose").contains("CARB RATIO, AS STATED [U]"))
        assertFalse(texts.getValue("4 T2 lose").contains("CARB RATIO"))
        assertTrue(texts.getValue("4 T2 lose").contains("METFORMIN [U]"))
        assertTrue(texts.getValue("1 T1 lose").contains("[R] RECORDED"))
        // Comparison with the previous period.
        texts.values.forEach { assertTrue(it.contains("COMPARED WITH THE PREVIOUS")) }
        // Medication left out when the person chooses.
        val noMeds = reportText(profiles.getValue("13 T2 insulin").copy(reportMedication = false))
        assertFalse(noMeds.contains("EXAMPLE TABLET")); assertTrue(texts.getValue("13 T2 insulin").contains("EXAMPLE TABLET"))
        // Every profile produces a different report.
        assertEquals(profiles.size, texts.values.toSet().size)
        // Older reports (no profile) still render as before, with glucose.
        assertTrue(reportText(null).contains("GLUCOSE (CONTINUOUS GLUCOSE MONITORING)"))
    }

    @Test fun changingProfileChangesEverythingDownstream() {
        val before = profiles.getValue("1 T1 lose"); val after = before.copy(diabetes = Diabetes.NONE, goals = setOf(Goal.BUILD_MUSCLE))
        assertNotEquals(targets(before).mode, targets(after).mode)
        assertTrue(reportText(before).contains("GLUCOSE (CONTINUOUS GLUCOSE MONITORING)"))
        assertFalse(reportText(after).contains("GLUCOSE (CONTINUOUS GLUCOSE MONITORING)"))
        assertTrue(reportText(after).contains("MUSCLE AND STRENGTH"))
        assertEquals(after, HealthProfile.decode(after.encode()))
        assertEquals(profiles.getValue("12 combined"), HealthProfile.decode(profiles.getValue("12 combined").encode()))
    }
}
