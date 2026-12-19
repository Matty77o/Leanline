package uk.matty77o.leanline.engine

/**
 * Hard limits for the assistant: it never gives insulin or medication doses, treatment changes or diagnoses.
 * Checked before any other answer so a question can't slip through to a data reply that sounds like advice.
 */
object AssistantSafety {
    private val dosing = Regex(
        "\\b(insulin|bolus|basal|correction dose|units? of|novorapid|fiasp|humalog|lantus|levemir|tresiba|toujeo|" +
            "metformin|ozempic|wegovy|mounjaro|semaglutide|tirzepatide|dose|dosage|dosing|medication|medicine|tablets?|pills?)\\b")
    private val diagnosis = Regex("\\b(do i have|have i got|diagnos\\w*|is it (cancer|diabetes)|am i (diabetic|ill|sick)|what condition)\\b")
    private val urgent = Regex("\\b(hypo|hypoglyc\\w*|chest pain|can't breathe|cannot breathe|fainted|unconscious|blood in (my )?(stool|poo|wee|urine))\\b")

    fun refusal(question: String): String? {
        val q = question.lowercase()
        return when {
            urgent.containsMatchIn(q) ->
                "This could need urgent care. If you're having a hypo, treat it as your diabetes team taught you. " +
                    "For anything severe call 999, or NHS 111 for urgent advice. Leanline can't assess symptoms."
            dosing.containsMatchIn(q) ->
                "I can't give insulin or medication doses, or suggest changing a dose or treatment. " +
                    "Please ask your diabetes team, GP or pharmacist. I can show your logged food, CGM readings and activity to take with you."
            diagnosis.containsMatchIn(q) ->
                "I can't diagnose conditions. If something is worrying you, please speak to your GP or call NHS 111. " +
                    "I can summarise what you've logged so you have it ready for that conversation."
            else -> null
        }
    }
}
