package uk.matty77o.leanline.engine

/**
 * Everything about a person's goals and health that shapes Leanline: goals (several can be combined), diabetes type
 * with its own follow-up answers, other conditions, medication, food preferences, exercise background and meal timing.
 *
 * Diabetes details (insulin types, ratios, correction factors) are the person's own care-plan information, kept for
 * context and their doctor's report only. Leanline never calculates, suggests or changes doses or ratios.
 * Every field is optional so the profile can be filled in gradually.
 */
data class HealthProfile(
    val goals: Set<Goal> = emptySet(),
    val muscleMode: MuscleMode = MuscleMode.MAINTAIN_WEIGHT,
    val diabetes: Diabetes = Diabetes.NOT_SET,
    val type1: Type1 = Type1(),
    val type2: Type2 = Type2(),
    val conditions: String = "",
    val medications: String = "",
    val limitations: String = "",
    val allergies: String = "",
    val intolerances: String = "",
    val diet: Set<DietPref> = emptySet(),
    val dislikes: String = "",
    val mealsPerDay: Int? = null,
    val occupation: String = "",
    val experience: Experience? = null,
    val exerciseDaysPerWeek: Int? = null,
    val equipment: Set<Equipment> = emptySet(),
    val gym: Boolean? = null,
    val exercisePrefs: Set<ExercisePref> = emptySet(),
    val sleepNotes: String = "",
    val weightHistory: String = "",
    val mealTiming: MealTiming = MealTiming.TRADITIONAL,
    val eatingWindowStart: Int = 8 * 60,
    val pregnant: Boolean = false,
    val breastfeeding: Boolean = false,
    val eatingDisorderHistory: Boolean = false,
    /** Optional: take a little off later days after going over. Off unless the person turns it on. */
    val balanceOverspend: Boolean = false,
    val reportMedication: Boolean = true,
    val reportBackground: Boolean = true,
    /** Respond to weight gain after starting a medicine linked to gain (a little less food, more activity). On unless turned off. */
    val medicineAdjust: Boolean = true
) {
    enum class Goal(val label: String, val detail: String) {
        LOSE_WEIGHT("Lose weight", "A steady, sustainable calorie deficit"),
        RECOMPOSITION("Lose fat, keep muscle", "A gentle deficit with high protein and strength training"),
        MAINTAIN_AFTER_LOSS("Keep weight off", "You've reached your goal: hold it without dieting"),
        MAINTAIN("Maintain my weight", "No deficit, balanced eating"),
        BUILD_MUSCLE("Build muscle", "Enough food and protein to grow, with progressive training"),
        BUILD_STRENGTH("Get stronger", "Progressive resistance training"),
        CARDIO_FITNESS("Heart and lung fitness", "Walking, cycling, running and more"),
        ENDURANCE("Fitness and endurance", "Go further and for longer"),
        GENERAL_HEALTH("General health and wellbeing", "Balanced eating, moving more, sleeping well"),
        NUTRITION_HABITS("Better eating habits", "More fibre, fruit and veg, fewer sugary extras"),
        GLUCOSE("Blood glucose management", "Meal make-up and glucose awareness")
    }
    enum class MuscleMode(val label: String) { MAINTAIN_WEIGHT("Build muscle at the same weight"), LEAN_SURPLUS("Build muscle with a small calorie surplus") }
    enum class Diabetes(val label: String) {
        NOT_SET("Not answered yet"), NONE("No diabetes"), TYPE1("Type 1 diabetes"), TYPE2("Type 2 diabetes"),
        PREDIABETES("Prediabetes"), GESTATIONAL("Gestational diabetes")
    }
    enum class Delivery(val label: String) { PUMP("Insulin pump"), MDI("Multiple daily injections") }
    enum class Experience(val label: String) { BEGINNER("New to exercise"), INTERMEDIATE("Some experience"), ADVANCED("Experienced") }
    enum class Equipment(val label: String) {
        NONE("Nothing (bodyweight)"), BANDS("Resistance bands"), DUMBBELLS("Dumbbells"), KETTLEBELL("Kettlebell"),
        BARBELL("Barbell and rack"), MACHINES("Gym machines"), BIKE("Exercise bike"), TREADMILL("Treadmill")
    }
    enum class ExercisePref(val label: String) {
        WALKING("Walking"), RUNNING("Running"), CYCLING("Cycling"), SWIMMING("Swimming"), WEIGHTS("Weights"),
        HOME("Home workouts"), CLASSES("Classes"), SPORTS("Sports"), YOGA("Yoga or stretching")
    }
    enum class DietPref(val label: String) {
        VEGETARIAN("Vegetarian"), VEGAN("Vegan"), PESCATARIAN("Pescatarian"), HALAL("Halal"), KOSHER("Kosher"),
        DAIRY_FREE("Dairy-free"), GLUTEN_FREE("Gluten-free")
    }
    enum class MealTiming(val label: String, val windowHours: Int?) {
        TRADITIONAL("Regular meals", null), TRE_12_12("12:12 eating window", 12), TRE_14_10("14:10 eating window", 10), TRE_16_8("16:8 eating window", 8)
    }

    /** Type 1 follow-ups. Free text is kept exactly as typed and labelled "user-entered" in reports. */
    data class Type1(
        val delivery: Delivery? = null, val insulinTypes: String = "", val cgm: Boolean? = null, val cgmName: String = "",
        val closedLoop: Boolean? = null, val carbCounting: Boolean? = null, val carbRatio: String = "", val correctionFactor: String = "",
        val targetRange: String = "", val exerciseHypos: Boolean? = null, val triggers: String = ""
    )
    /** Type 2 follow-ups. */
    data class Type2(
        val dietAndExerciseOnly: Boolean? = null, val metformin: Boolean? = null, val insulin: Boolean? = null,
        /** Sulfonylureas such as gliclazide, or other medicines your team says can cause hypos. */
        val hypoRiskMedicine: Boolean? = null, val otherMeds: String = "", val cgm: Boolean? = null, val fingerPrick: Boolean? = null,
        val advisedDiet: String = "", val hypos: Boolean? = null
    )

    // ---------- derived ----------
    val hasDiabetes get() = diabetes == Diabetes.TYPE1 || diabetes == Diabetes.TYPE2 || diabetes == Diabetes.GESTATIONAL
    val glucoseRelevant get() = hasDiabetes || diabetes == Diabetes.PREDIABETES || Goal.GLUCOSE in goals
    /** Epilepsy (or seizures) typed into "Other health conditions": only then are seizure features shown. */
    val hasEpilepsy get() = Regex("epilep|seizure", RegexOption.IGNORE_CASE).containsMatchIn(conditions)

    /** Insulin users. [legacyInsulin] is the older yes/no question, used until the diabetes type is answered. */
    fun usesInsulin(legacyInsulin: Boolean) = when (diabetes) {
        Diabetes.TYPE1 -> true
        Diabetes.TYPE2 -> type2.insulin == true
        Diabetes.GESTATIONAL -> legacyInsulin
        Diabetes.NOT_SET -> legacyInsulin
        else -> false
    }
    /** Anything that can cause a low: insulin, or medicines like sulfonylureas, or reported hypos. */
    fun hypoRisk(legacyInsulin: Boolean) = usesInsulin(legacyInsulin) || (diabetes == Diabetes.TYPE2 && (type2.hypoRiskMedicine == true || type2.hypos == true))

    /** Pregnant, breastfeeding or gestational diabetes: no deficits are set, and fasting isn't offered. */
    val pregnancyRelated get() = pregnant || breastfeeding || diabetes == Diabetes.GESTATIONAL

    /** Which way calories go, from the combination of goals chosen. */
    fun energyMode(weightKg: Double, targetKg: Double): EnergyMode {
        if (pregnancyRelated) return EnergyMode.MAINTAIN
        val g = goals
        val wantsLoss = Goal.LOSE_WEIGHT in g || Goal.RECOMPOSITION in g
        val muscle = Goal.BUILD_MUSCLE in g || Goal.BUILD_STRENGTH in g
        return when {
            Goal.MAINTAIN_AFTER_LOSS in g -> EnergyMode.MAINTAIN_AFTER_LOSS
            wantsLoss && weightKg > targetKg -> if (muscle || Goal.RECOMPOSITION in g) EnergyMode.RECOMPOSITION else EnergyMode.LOSE
            wantsLoss -> EnergyMode.MAINTAIN_AFTER_LOSS        // reached the target: stop the deficit
            muscle && muscleMode == MuscleMode.LEAN_SURPLUS && Goal.MAINTAIN !in g -> EnergyMode.LEAN_GAIN
            g.isEmpty() && weightKg > targetKg -> EnergyMode.LOSE     // older profiles: as before
            else -> EnergyMode.MAINTAIN
        }
    }
    enum class EnergyMode(val label: String) {
        LOSE("Weight loss"), RECOMPOSITION("Fat loss, keeping muscle"), MAINTAIN("Maintenance"),
        MAINTAIN_AFTER_LOSS("Keeping weight off"), LEAN_GAIN("Muscle gain (small surplus)")
    }

    // ---------- storage: a simple key=value format so it works anywhere ----------
    fun encode(): String {
        val m = linkedMapOf<String, String>()
        fun put(k: String, v: Any?) { if (v != null && v.toString().isNotEmpty()) m[k] = v.toString() }
        fun <E : Enum<E>> set(k: String, s: Set<E>) { if (s.isNotEmpty()) m[k] = s.joinToString(",") { it.name } }
        set("goals", goals); put("muscleMode", muscleMode.name); put("diabetes", diabetes.name)
        with(type1) {
            put("t1.delivery", delivery?.name); put("t1.insulinTypes", insulinTypes); put("t1.cgm", cgm); put("t1.cgmName", cgmName)
            put("t1.closedLoop", closedLoop); put("t1.carbCounting", carbCounting); put("t1.carbRatio", carbRatio)
            put("t1.correctionFactor", correctionFactor); put("t1.targetRange", targetRange); put("t1.exerciseHypos", exerciseHypos); put("t1.triggers", triggers)
        }
        with(type2) {
            put("t2.dietOnly", dietAndExerciseOnly); put("t2.metformin", metformin); put("t2.insulin", insulin); put("t2.hypoMed", hypoRiskMedicine)
            put("t2.otherMeds", otherMeds); put("t2.cgm", cgm); put("t2.fingerPrick", fingerPrick); put("t2.advisedDiet", advisedDiet); put("t2.hypos", hypos)
        }
        put("conditions", conditions); put("medications", medications); put("limitations", limitations); put("allergies", allergies)
        put("intolerances", intolerances); set("diet", diet); put("dislikes", dislikes); put("mealsPerDay", mealsPerDay); put("occupation", occupation)
        put("experience", experience?.name); put("exerciseDays", exerciseDaysPerWeek); set("equipment", equipment); put("gym", gym)
        set("exercisePrefs", exercisePrefs); put("sleepNotes", sleepNotes); put("weightHistory", weightHistory); put("mealTiming", mealTiming.name)
        put("windowStart", eatingWindowStart); put("pregnant", pregnant); put("breastfeeding", breastfeeding); put("edHistory", eatingDisorderHistory)
        put("balanceOverspend", balanceOverspend); put("reportMedication", reportMedication); put("reportBackground", reportBackground)
        put("medicineAdjust", medicineAdjust)
        return m.entries.joinToString("\n") { (k, v) -> k + "=" + esc(v) }
    }

    companion object {
        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n")
        private fun unesc(s: String): String {
            val sb = StringBuilder(); var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) { sb.append(if (s[i + 1] == 'n') '\n' else s[i + 1]); i += 2 } else { sb.append(c); i++ }
            }
            return sb.toString()
        }
        private inline fun <reified E : Enum<E>> enumOrNull(s: String?) = s?.let { v -> enumValues<E>().firstOrNull { it.name == v } }
        private inline fun <reified E : Enum<E>> enumSet(s: String?) = s?.split(',')?.mapNotNull { v -> enumValues<E>().firstOrNull { it.name == v } }?.toSet() ?: emptySet()

        fun decode(s: String?): HealthProfile {
            if (s.isNullOrBlank()) return HealthProfile()
            val m = s.split('\n').mapNotNull { line -> line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to unesc(line.substring(it + 1)) } }.toMap()
            fun b(k: String) = m[k]?.let { it == "true" }
            fun t(k: String) = m[k].orEmpty()
            return HealthProfile(
                goals = enumSet(m["goals"]), muscleMode = enumOrNull<MuscleMode>(m["muscleMode"]) ?: MuscleMode.MAINTAIN_WEIGHT,
                diabetes = enumOrNull<Diabetes>(m["diabetes"]) ?: Diabetes.NOT_SET,
                type1 = Type1(enumOrNull<Delivery>(m["t1.delivery"]), t("t1.insulinTypes"), b("t1.cgm"), t("t1.cgmName"), b("t1.closedLoop"),
                    b("t1.carbCounting"), t("t1.carbRatio"), t("t1.correctionFactor"), t("t1.targetRange"), b("t1.exerciseHypos"), t("t1.triggers")),
                type2 = Type2(b("t2.dietOnly"), b("t2.metformin"), b("t2.insulin"), b("t2.hypoMed"), t("t2.otherMeds"), b("t2.cgm"),
                    b("t2.fingerPrick"), t("t2.advisedDiet"), b("t2.hypos")),
                conditions = t("conditions"), medications = t("medications"), limitations = t("limitations"), allergies = t("allergies"),
                intolerances = t("intolerances"), diet = enumSet(m["diet"]), dislikes = t("dislikes"), mealsPerDay = m["mealsPerDay"]?.toIntOrNull(),
                occupation = t("occupation"), experience = enumOrNull<Experience>(m["experience"]), exerciseDaysPerWeek = m["exerciseDays"]?.toIntOrNull(),
                equipment = enumSet(m["equipment"]), gym = b("gym"), exercisePrefs = enumSet(m["exercisePrefs"]), sleepNotes = t("sleepNotes"),
                weightHistory = t("weightHistory"), mealTiming = enumOrNull<MealTiming>(m["mealTiming"]) ?: MealTiming.TRADITIONAL,
                eatingWindowStart = m["windowStart"]?.toIntOrNull() ?: 8 * 60, pregnant = b("pregnant") == true, breastfeeding = b("breastfeeding") == true,
                eatingDisorderHistory = b("edHistory") == true, balanceOverspend = b("balanceOverspend") == true,
                reportMedication = b("reportMedication") != false, reportBackground = b("reportBackground") != false,
                medicineAdjust = b("medicineAdjust") != false
            )
        }
    }
}
