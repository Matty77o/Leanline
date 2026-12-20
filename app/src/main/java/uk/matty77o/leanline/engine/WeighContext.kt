package uk.matty77o.leanline.engine

/**
 * What you tell the app when you weigh: empty stomach, been to the toilet, and what you're wearing. A "clean"
 * reading (empty stomach, after the toilet, little or no clothing) is the most comparable, so it counts fully and is
 * the one used for "how much you've actually lost". Nothing is added or taken off for clothes: there's no reliable
 * figure for that, so a clothed reading just counts for less.
 */
data class WeighContext(val emptyStomach: Boolean? = null, val toilet: Boolean? = null, val clothes: Clothes? = null) {
    enum class Clothes(val label: String) { NONE("Nothing or underwear"), LIGHT("Light clothes"), DRESSED("Fully dressed") }

    val clean get() = emptyStomach == true && toilet == true && (clothes == Clothes.NONE || clothes == Clothes.LIGHT)
    val answered get() = emptyStomach != null || toilet != null || clothes != null

    /** How much this reading moves the trend (1 = fully). */
    fun trendWeight(hasFoodCorrection: Boolean): Double = when {
        clean -> 1.0
        !answered -> if (hasFoodCorrection) 0.5 else 1.0      // older readings: as before
        emptyStomach == false -> 0.5
        else -> 0.75
    }

    fun encode(): String? = if (!answered) null else listOfNotNull(
        emptyStomach?.let { "empty=${if (it) 1 else 0}" }, toilet?.let { "toilet=${if (it) 1 else 0}" }, clothes?.let { "clothes=${it.name}" }).joinToString(";")

    fun describe(): String = if (clean) "Clean weigh-in" else listOfNotNull(
        emptyStomach?.let { if (it) "empty stomach" else "after food or drink" },
        toilet?.let { if (it) "after the toilet" else "before the toilet" },
        clothes?.label?.lowercase()).joinToString(", ").replaceFirstChar { it.uppercase() }

    companion object {
        fun decode(s: String?): WeighContext {
            if (s.isNullOrBlank()) return WeighContext()
            val m = s.split(';').mapNotNull { it.split('=').takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()
            return WeighContext(m["empty"]?.let { it == "1" }, m["toilet"]?.let { it == "1" }, m["clothes"]?.let { c -> runCatching { Clothes.valueOf(c) }.getOrNull() })
        }
    }
}
