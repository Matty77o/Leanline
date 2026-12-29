package uk.matty77o.leanline.lemy

import uk.matty77o.leanline.engine.GlucoseWatch
import uk.matty77o.leanline.engine.SnackAdvisor
import java.util.Locale

/**
 * Lemy's snack chat (the "Ask ${uk.matty77o.leanline.lemy.LemyName.value}" pop-up). Mostly about cravings: what you fancy, what it'll do to your sugar,
 * and something better you've already got in. Pure logic so it can be tested; never gives treatment advice.
 */
object LemyChat {
    data class Glucose(val mmol: Double, val trend: GlucoseWatch.Trend?, val minutesAgo: Long)

    private val CRAVING = Regex("(?i)\\b(hungry|starving|peckish|craving|crave|fancy|want|snack|treat|munchies|something sweet|need something|feel like)\\b")
    private val BYE = Regex("(?i)^\\s*(bye|thanks|thank you|cheers|ta|ok|okay|fine|no thanks|nah|done|that's all)\\b")
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)

    private val QUESTION_START = Regex("(?i)^\\s*(how|what|what's|whats|why|when|where|which|who|can|could|should|shall|is|are|am|do|does|did|will|would|have i|has|tell me|show me|explain)\\b")
    private val TOPICS = Regex("(?i)\\b(steps?|sleep|slept|weight|weigh|scales?|calories left|kcal left|left today|deficit|surplus|target|goal|water|drink(s|ing)? today|glucose|blood sugar|sugar level|insulin|trend|progress|average|this week|last week|today so far|exercise|workout|walk(ed|ing)?|bmi|protein today|how am i|doing|toilet|mood)\\b")
    private val FOODISH = Regex("(?i)\\b(fancy|craving|crave|want|hungry|peckish|snack|treat|eat|have a|munch)\\b")

    /**
     * True when what you typed is a question about your day or progress rather than a food you fancy, so it's
     * answered from your records instead of being matched to a food (which made Lemy suggest random swaps).
     */
    fun isQuestion(text: String): Boolean {
        val t = text.trim()
        if (FOODISH.containsMatchIn(t) && !TOPICS.containsMatchIn(t)) return false
        return t.endsWith("?") || QUESTION_START.containsMatchIn(t) || TOPICS.containsMatchIn(t)
    }

    /** What Lemy says when he pops out. */
    fun opening(g: Glucose?, plan: GlucoseWatch.HypoPlan?): Line {
        if (g != null && g.minutesAgo <= 20) {
            if (g.mmol < 4.0) return Line("Your sugar's ${uk.matty77o.leanline.ui.d1(g.mmol)}. That comes first: " + (plan?.fast?.takeIf { it.isNotBlank() }?.let { "your plan says $it." } ?: "follow your hypo plan.") +
                " Then tell me what you fancy.", Mood.WORRIED)
            val t = g.trend
            if (t != null) GlucoseWatch.fallingMessage(t, 0.0, plan)?.let { return Line("$it What were you after?", Mood.WORRIED) }
        }
        return Line(listOf("Alright? Fancy a snack? Tell me what you're after.", "What are we craving then? Go on, tell me.", "Snack time, is it? What do you fancy?").random(), Mood.CHEEKY)
    }

    /**
     * Lemy's reply to what you typed. [found] is the food you named (from your cupboards, your diary or UK food data),
     * [inStock] what you've got in, [ownRise] your own average CGM rise after it if known.
     */
    fun reply(text: String, found: SnackAdvisor.Snack?, inStock: List<SnackAdvisor.Snack>, g: Glucose?, plan: GlucoseWatch.HypoPlan?, ownRise: Double? = null): Line {
        if (BYE.containsMatchIn(text)) return Line(listOf("Good choice. Back to the cave with me.", "Nice one. I'll be in my cave if you need me.", "Ta-ra! Proud of you.").random(), Mood.PROUD)
        if (g != null && g.minutesAgo <= 20 && g.mmol < 4.0)
            return Line("You're at ${uk.matty77o.leanline.ui.d1(g.mmol)}, so this isn't about cutting back: " + (plan?.fast?.takeIf { it.isNotBlank() }?.let { "your plan says $it." } ?: "follow your hypo plan first."), Mood.WORRIED)
        if (found == null) {
            if (CRAVING.containsMatchIn(text) || text.trim().length < 4) {
                val ideas = inStock.sortedBy { it.sugars }.take(2)
                return Line("What do you fancy? Name it, like \"chocolate bar\" or \"crisps\"." +
                    (if (ideas.isNotEmpty()) " You've got ${ideas.joinToString(" or ") { it.name }} in, if that helps." else ""), Mood.CHEEKY)
            }
            return Line("I don't know that one. Scan it into What have I got, or tell me roughly what it is (chocolate, crisps, biscuits…).", Mood.SURPRISED)
        }
        val sb = StringBuilder()
        sb.append("${found.name}${if (found.portionG > 0) " (${found.portionG.toInt()} g)" else ""}: ${found.kcal.toInt()} kcal, ${found.sugars.toInt()} g sugar, ")
        sb.append(SnackAdvisor.spike(found.carbs, ownRise)).append(". ")
        if (g != null && g.minutesAgo <= 20) {
            val t = g.trend
            when {
                g.mmol >= 10 && (t == null || t.perMin >= 0) -> sb.append("You're already at ${uk.matty77o.leanline.ui.d1(g.mmol)}${if (t != null && t.perMin > 0.03) " and rising" else ""}, so this would push you higher. ")
                t != null && t.falling && g.mmol < 6 -> sb.append("You're ${uk.matty77o.leanline.ui.d1(g.mmol)} and dropping, so some carbs might be needed anyway: check your plan. ")
            }
        }
        val swaps = SnackAdvisor.swaps(found, inStock)
        return if (swaps.isNotEmpty()) {
            val best = swaps.first()
            sb.append("You've got ${best.name}${best.where?.let { " in the $it" } ?: ""}: ${best.kcal.toInt()} kcal and ${best.sugars.toInt()} g sugar. Same itch, ")
            sb.append(if (found.sugars - best.sugars >= 10) "a lot less sugar." else "less sugar.")
            if (swaps.size > 1) sb.append(" Or ${swaps[1].name} (${swaps[1].sugars.toInt()} g sugar).")
            Line(sb.toString(), Mood.HAPPY)
        } else {
            sb.append(if (found.sugars <= 10) "That's not a bad shout, to be fair." else "Nothing lighter in your cupboards. Have half, or have it with a meal so it hits slower.")
            Line(sb.toString(), if (found.sugars <= 10) Mood.PROUD else Mood.CHEEKY)
        }
    }
}
