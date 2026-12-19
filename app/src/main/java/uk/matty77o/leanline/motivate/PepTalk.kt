package uk.matty77o.leanline.motivate

import java.text.Normalizer
import kotlin.random.Random

/** The daily read-it-out-loud pep talk: what to say, and checking you said it. Free of Android so it can be tested. */
object PepTalk {
    /** Written for Leanline. First person, so saying it out loud means something. */
    val LINES = listOf(
        "I don't need a perfect day. I need a day that's slightly better than giving up.",
        "Every walk counts, even the short ones. Especially the short ones.",
        "I am not on a diet. I am learning how to live lighter.",
        "The scales measure water, food and gravity. My habits measure me.",
        "I can be hungry for a little while. Hunger is a feeling, not an emergency.",
        "One meal doesn't ruin me, and one good meal doesn't fix me. The pattern is what matters.",
        "I log what I eat because I want the truth, not because I want to feel guilty.",
        "Today I will drink my water, move my body and eat like I respect myself.",
        "Slow progress is still progress. A kilo a month is twelve kilos a year.",
        "I am allowed to enjoy food and still reach my goal.",
        "I don't have to want to go for a walk. I just have to put my shoes on.",
        "My future self is relying on what I do in the next hour.",
        "I've got through every hard day so far. Today is just another one to get through.",
        "Cravings come in waves. I can let this one pass without obeying it.",
        "I am stronger than a packet of biscuits.",
        "Showing up on the boring days is how the big changes happen.",
        "If I slip, I log it, I learn from it and I carry on. No drama.",
        "I'm doing this so I've got more energy for the people I love.",
        "A takeaway is a choice, not a reward I owe myself.",
        "Small steps, every hour. That's how I'm getting there.",
        "I don't wait for motivation. I start, and the motivation catches up.",
        "My body is not the enemy. It's the thing I'm looking after.",
        "Every glass of water and every hundred steps is a vote for the person I'm becoming.",
        "I will not finish the day by eating my feelings. I'll go for a walk instead.",
        "Getting fit is not a punishment for what I've eaten. It's a gift for what's coming.",
        "The plan works when I work the plan. Today I'm working it.",
        "I'm not starting again on Monday. I'm carrying on today.",
        "Good sleep, good food, good walk. That's the whole secret.",
        "I can say no to seconds and still be a good guest.",
        "The weight went on slowly, and it's allowed to come off slowly.",
        "I'm proud of myself for doing the things I didn't feel like doing.",
        "Today I'm choosing the lighter option, and I'm not going to feel hard done by.",
        "Progress, not perfection. Consistency, not intensity.",
        "Nobody is going to do this for me, and that's exactly why it's mine.",
        "When it gets hard, I remember why I started.",
        "I am the kind of person who goes for a walk after dinner.",
        "Boredom isn't hunger. Tiredness isn't hunger. Stress isn't hunger.",
        "I'm building habits that will still be here long after the diet talk stops.",
        "Each day I stick to it, it gets a little bit easier.",
        "Seventy kilos isn't a dream. It's a date in my diary, and I'm keeping it."
    )

    /** Same line all day, a different one each day, not repeating until they've all had a turn. */
    fun forDay(epochDay: Long): String {
        val cycle = Math.floorDiv(epochDay, LINES.size.toLong())
        val order = LINES.indices.shuffled(Random(cycle))
        return LINES[order[Math.floorMod(epochDay, LINES.size.toLong()).toInt()]]
    }

    /** Random time between 10:00 and 10:59, fixed per day so it doesn't jump about. */
    fun minuteForDay(epochDay: Long): Int = 10 * 60 + Random(epochDay * 31 + 7).nextInt(60)

    fun words(s: String): List<String> = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace("'", "").replace("’", "")
        .split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.map { normal(it) }

    private val NUMBERS = mapOf("1" to "one", "2" to "two", "3" to "three", "4" to "four", "5" to "five", "10" to "ten",
        "12" to "twelve", "70" to "seventy", "100" to "hundred", "a" to "a")
    private fun normal(w: String) = NUMBERS[w] ?: w

    /** How much of the line was said, in order (0..1). Speech recognition mishears the odd word, so it doesn't have to be perfect. */
    fun match(expected: String, heard: String): Double {
        val e = words(expected); val h = words(heard)
        if (e.isEmpty()) return 1.0
        val dp = Array(e.size + 1) { IntArray(h.size + 1) }
        for (i in 1..e.size) for (j in 1..h.size)
            dp[i][j] = if (close(e[i - 1], h[j - 1])) dp[i - 1][j - 1] + 1 else maxOf(dp[i - 1][j], dp[i][j - 1])
        return dp[e.size][h.size].toDouble() / e.size
    }

    const val PASS = 0.75

    /** Words that are near enough (plurals, "im"/"i am" style slips, one letter out on longer words). */
    private fun close(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.trimEnd('s') == b.trimEnd('s')) return true
        if (a.length >= 5 && b.length >= 5 && kotlin.math.abs(a.length - b.length) <= 1) {
            var diff = 0; var i = 0; var j = 0
            while (i < a.length && j < b.length) {
                if (a[i] == b[j]) { i++; j++ } else { diff++; if (a.length > b.length) i++ else if (b.length > a.length) j++ else { i++; j++ } }
                if (diff > 1) return false
            }
            return true
        }
        return false
    }

    /** Merge what's been heard so far: you can say it in bits, and the best stretch counts. */
    fun combine(previous: String, latest: String) = (previous + " " + latest).trim()
}
