package uk.matty77o.leanline.engine

import uk.matty77o.leanline.engine.HealthProfile.MealTiming

/**
 * Meal timing and time-restricted eating, judged against the person's health profile. Regular meals are always fine.
 * Eating windows are educational options, never presented as better for everyone, and some profiles don't get them at
 * all: Type 1 diabetes (needs a diabetes team), pregnancy or breastfeeding, gestational diabetes, a history of an eating
 * disorder, under 18, or underweight. Insulin and medicines that can cause hypos need the team's agreement first.
 */
object FastingGuide {
    enum class Status(val label: String) { SUITABLE("Can be an option"), CAUTION("Check with your GP or team first"), NOT_OFFERED("Not suggested for you") }
    data class Option(val timing: MealTiming, val status: Status, val reasons: List<String>)

    /** Always shown with any eating-window information. */
    val ALWAYS = listOf(
        "Eating windows aren't better than regular meals for weight loss when total calories are the same. Pick whatever you can stick to.",
        "Never use a fast to make up for having eaten more. Just carry on with your normal plan.",
        "Water, black tea and black coffee are fine at any time."
    )

    fun assess(h: HealthProfile, ageYears: Int?, bmi: Double?, legacyInsulin: Boolean): List<Option> {
        val blockers = buildList {
            if (h.diabetes == HealthProfile.Diabetes.TYPE1) add("With Type 1 diabetes, changing meal timing affects insulin and hypo risk, so it should only be planned with your diabetes team.")
            if (h.pregnant || h.diabetes == HealthProfile.Diabetes.GESTATIONAL) add("During pregnancy, regular meals matter for you and your baby.")
            if (h.breastfeeding) add("While breastfeeding you need regular energy and fluids.")
            if (h.eatingDisorderHistory) add("With a history of an eating disorder, rules about when you can eat can be unhelpful. Regular meals are the safer choice.")
            if (ageYears != null && ageYears < 18) add("Under 18s are still growing and need regular meals.")
            if (bmi != null && bmi < 18.5) add("Your BMI is under 18.5, so restricting when you eat isn't advised.")
        }
        val hypoRisk = h.hypoRisk(legacyInsulin)
        val onMeds = h.medications.isNotBlank() || h.type2.metformin == true || h.type2.otherMeds.isNotBlank()
        val muscle = HealthProfile.Goal.BUILD_MUSCLE in h.goals || HealthProfile.Goal.BUILD_STRENGTH in h.goals

        return MealTiming.entries.map { t ->
            if (t == MealTiming.TRADITIONAL) return@map Option(t, Status.SUITABLE, listOf(
                "Regular meals suit everyone and make it easier to fit in protein and fibre." +
                    if (h.hasDiabetes) " They also fit most diabetes care plans." else ""))
            if (blockers.isNotEmpty()) return@map Option(t, Status.NOT_OFFERED, blockers)
            val reasons = mutableListOf<String>()
            var status = Status.SUITABLE
            if (hypoRisk) {
                reasons += "Insulin and some diabetes medicines (such as gliclazide) can cause hypos if you go longer without food. " +
                    "Only change meal timing if your diabetes team agrees, and check your glucose more often while you adjust."
                status = if (t == MealTiming.TRE_12_12) Status.CAUTION else Status.NOT_OFFERED
            } else if (h.diabetes == HealthProfile.Diabetes.TYPE2) {
                reasons += "Without medicines that cause hypos, a shorter eating window can be one way to structure meals with Type 2. " +
                    "Keep meals balanced (protein, fibre, slower carbs) and let your GP or diabetes nurse know."
                if (t == MealTiming.TRE_16_8) status = Status.CAUTION
            } else if (h.diabetes == HealthProfile.Diabetes.PREDIABETES) {
                reasons += "With prediabetes, what and how much you eat matters most. An eating window can help some people avoid late snacking."
            }
            if (onMeds && status == Status.SUITABLE) {
                reasons += "You've told us you take medication. Some need to be taken with food, so check the timing with your GP or pharmacist."
                status = Status.CAUTION
            }
            if (h.conditions.isNotBlank() && status == Status.SUITABLE) {
                reasons += "You've recorded other health conditions, so it's worth a quick check with your GP first."
                status = Status.CAUTION
            }
            if (muscle) reasons += "For building muscle, fit at least three protein-rich meals into the window and eat around training."
            if (t == MealTiming.TRE_12_12) reasons += "12 hours overnight (for example 7pm to 7am) is close to what many people already do."
            if (t == MealTiming.TRE_16_8) reasons += "16:8 is the most demanding. Some people find it leads to overeating in the window; stop if it does."
            Option(t, status, reasons)
        }
    }

    fun allowed(o: Option) = o.status != Status.NOT_OFFERED
}
