package uk.matty77o.leanline.engine

/**
 * Whether Lemy's movement prompts (the 100-steps alarm and the exercise lock) should run, from the latest glucose.
 * Under 3.9, or under 5.0 and falling: never (it could make a low worse). Over 10.1: more often, since moving helps
 * bring a high down. No recent reading (over 30 minutes old): as normal.
 */
object GlucoseGate {
    enum class Gate { BLOCK, NORMAL, BOOST }
    private val down = setOf("SingleDown", "DoubleDown", "FortyFiveDown", "TripleDown")

    fun decide(mmol: Double?, arrow: String?, ageMin: Long?): Gate {
        if (mmol == null || ageMin == null || ageMin > 30) return Gate.NORMAL
        return when {
            mmol < 3.9 -> Gate.BLOCK
            mmol < 5.0 && arrow in down -> Gate.BLOCK
            mmol > 10.1 -> Gate.BOOST
            else -> Gate.NORMAL
        }
    }
}
