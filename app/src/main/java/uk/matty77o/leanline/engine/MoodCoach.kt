package uk.matty77o.leanline.engine

/**
 * Mood check-ins (10:00, 15:00 and 22:00). Lemy reflects the mood back and always suggests a bit of movement that
 * suits it and the time of day, then checks it was done: steps for indoor moves, GPS distance plus steps for anything
 * outside. Everyday wellbeing only, not mental-health advice.
 */
object MoodCoach {
    enum class Mood(val emoji: String, val label: String) {
        GREAT("😄", "Great"), GOOD("🙂", "Good"), OKAY("😐", "Okay"), BORED("🥱", "Bored"),
        TIRED("😴", "Tired"), LOW("😔", "Low"), STRESSED("😣", "Stressed"), ANXIOUS("😟", "Anxious"), ANGRY("😠", "Annoyed")
    }
    enum class Slot(val label: String, val minute: Int) { MORNING("Morning", 10 * 60), AFTERNOON("Afternoon", 15 * 60), EVENING("Evening", 22 * 60) }

    /** Something to do. [steps] is checked with the step counter; [outsideMetres] (if set) with GPS, so it must really be outside. */
    data class Move(val id: String, val text: String, val minutes: Int, val steps: Int, val outsideMetres: Int? = null) {
        val outside get() = outsideMetres != null
    }

    val STROLL = Move("stroll", "a brief stroll outside", 10, 700, 400)
    val BRISK = Move("brisk", "a brisk 15-minute walk outside", 15, 1500, 900)
    val BLOCK = Move("block", "a walk round the block", 12, 1000, 600)
    val SHOP = Move("shop", "a gentle walk outside, even just to the shop and back", 15, 900, 500)
    val HOUSE = Move("house", "5 minutes walking round the house or marching on the spot", 5, 450)
    val STAIRS = Move("stairs", "walking up and down the stairs 5 times", 5, 120)
    val DANCE = Move("dance", "dancing to two songs", 8, 500)
    val ALL = listOf(STROLL, BRISK, BLOCK, SHOP, HOUSE, STAIRS, DANCE)

    fun slotFor(minuteOfDay: Int) = when {
        minuteOfDay < 13 * 60 -> Slot.MORNING
        minuteOfDay < 19 * 60 -> Slot.AFTERNOON
        else -> Slot.EVENING
    }

    /** What Lemy says about the mood, and what he suggests. Late evening stays indoors and gentle. */
    fun assess(mood: Mood, slot: Slot, pick: Int = 0): Pair<String, Move> {
        val evening = slot == Slot.EVENING
        val move = when (mood) {
            Mood.GREAT, Mood.GOOD -> if (evening) listOf(DANCE, STAIRS)[pick % 2] else listOf(BRISK, BLOCK)[pick % 2]
            Mood.OKAY -> if (evening) HOUSE else listOf(BLOCK, STROLL)[pick % 2]
            Mood.BORED -> if (evening) DANCE else listOf(SHOP, DANCE)[pick % 2]
            Mood.TIRED -> if (evening) HOUSE else STROLL
            Mood.LOW -> if (evening) HOUSE else listOf(STROLL, SHOP)[pick % 2]
            Mood.STRESSED, Mood.ANXIOUS, Mood.ANGRY -> if (evening) STAIRS else listOf(STROLL, BLOCK)[pick % 2]
        }
        val read = when (mood) {
            Mood.GREAT -> "Love that! Let's use the good energy."
            Mood.GOOD -> "Good to hear. Let's keep it rolling."
            Mood.OKAY -> "Okay is okay. A bit of movement usually nudges it up."
            Mood.BORED -> "Bored is when the snack cupboard starts calling. Let's beat it to it."
            Mood.TIRED -> if (evening) "Sounds like bedtime's close. Something gentle, then rest." else "Tired days are hard. A little movement and some daylight can wake you up more than a snack."
            Mood.LOW -> "Sorry you're feeling low. You don't have to fix it all, just one small thing."
            Mood.STRESSED -> "That sounds a lot. Moving is one of the quickest ways to let some of it out."
            Mood.ANXIOUS -> "Let's slow things down. Steady walking and slow breaths help settle things."
            Mood.ANGRY -> "Fair enough. Walk it off before it turns into a snack."
        }
        val ask = when {
            move.outside -> "How about ${move.text}? About ${move.minutes} minutes. I'll check you really went out."
            else -> "How about ${move.text}? About ${move.minutes} minutes. I'll count the steps."
        }
        return "$read $ask" to move
    }

    /** Non-exercise response while the post-seizure precaution is active. */
    fun assessDuringExercisePause(mood: Mood): String = when (mood) {
        Mood.GREAT, Mood.GOOD -> "Glad you're feeling good. Keep things gentle: have a drink, enjoy something calming, and take the time you need. No exercise suggestions during your safety pause."
        Mood.OKAY -> "Okay is okay. Try a quiet activity, a drink of water or a few comfortable slow breaths. No movement target today."
        Mood.BORED -> "Boredom can be awkward. Try a puzzle, music, a favourite programme or a call with someone. Keep exercise paused."
        Mood.TIRED -> "Rest matters. Give yourself permission to rest, hydrate and keep things calm."
        Mood.LOW -> "Sorry you're feeling low. You don't have to fix it all. Choose something comforting or speak to someone you trust."
        Mood.STRESSED, Mood.ANXIOUS -> "That sounds difficult. Try slow, comfortable breathing or grounding by noticing five things around you. No exercise suggestion during this safety pause."
        Mood.ANGRY -> "Take a little quiet space if you can. Slow breathing, music or talking it through may help; leave exercise until after the safety pause and medical advice."
    }

    /** Low mood more than now and then: gently point towards people who can help. Never a diagnosis. */
    fun supportNote(recentLowCount: Int) =
        if (recentLowCount >= 5) "You've told me you're low quite a few times lately. Talking to someone you trust or your GP can really help." else null

    fun doneLine(move: Move) = listOf(
        "You did it! ${move.text.replaceFirstChar { it.uppercase() }}: done. Proud of you.",
        "That's the one. Feel a bit better? I do.",
        "Nailed it. That's how you look after yourself."
    )[move.id.length % 3]

    const val GIVE_UP = "Okay… I'm a bit gutted. Just please avoid the snacks, and say how you feel out loud. It really helps."

    /** Was it done? Steps since the promise, and for outside moves GPS distance too (null distance = GPS not running). */
    fun done(move: Move, stepsSince: Long?, gpsMetres: Double?): Boolean? {
        if (move.outside) {
            if (gpsMetres == null) return if (stepsSince == null) null else false
            return gpsMetres >= move.outsideMetres!! && (stepsSince == null || stepsSince >= move.steps / 2)
        }
        return stepsSince?.let { it >= move.steps }
    }
}
