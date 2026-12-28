package uk.matty77o.leanline.engine

/**
 * Mood check-ins (10:00, 15:00 and 22:00). Lemy reflects the mood back and offers either a practical tip that suits
 * it (a drink, fresh air, a breathing trick, a message to a friend) or a bit of movement, not always exercise.
 * Movement is checked afterwards: steps for indoor moves, GPS distance plus steps for anything outside.
 * Everyday wellbeing only, not mental-health advice.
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
        val why = when (mood) {
            Mood.GREAT -> "Let's use the good energy."
            Mood.GOOD -> "Let's keep it rolling."
            Mood.OKAY -> "A bit of movement usually nudges it up."
            Mood.BORED -> "Moving is a good way to break it up."
            Mood.TIRED -> if (evening) "Something gentle, then rest." else "A little movement and some daylight can wake you up more than a snack."
            Mood.LOW -> "You don't have to fix it all, just one small thing."
            Mood.STRESSED -> "Moving is one of the quickest ways to let some of it out."
            Mood.ANXIOUS -> "Steady walking and slow breaths help settle things."
            Mood.ANGRY -> "Walk it off before it turns into a snack."
        }
        val ask = askFor(move)
        return "${read(mood, slot)} $why $ask" to move
    }

    /** Lemy's first reaction to the mood; works whether a tip or a move follows. */
    fun read(mood: Mood, slot: Slot): String = when (mood) {
        Mood.GREAT -> "Love that!"
        Mood.GOOD -> "Good to hear."
        Mood.OKAY -> "Okay is okay."
        Mood.BORED -> "Bored is when the snack cupboard starts calling. Let's beat it to it."
        Mood.TIRED -> if (slot == Slot.EVENING) "Sounds like bedtime's close." else "Tired days are hard."
        Mood.LOW -> "Sorry you're feeling low."
        Mood.STRESSED -> "That sounds like a lot."
        Mood.ANXIOUS -> "Let's slow things down a bit."
        Mood.ANGRY -> "Fair enough, that's annoying."
    }

    /** Everyday, non-medical ideas for each mood. Evening ones are calm and bedtime-friendly. */
    fun tips(mood: Mood, slot: Slot): List<String> {
        val evening = slot == Slot.EVENING
        return when (mood) {
            Mood.GREAT -> if (evening) listOf("Write down what made today good, so you can look back on it.", "Get tomorrow's breakfast or lunch ready while you're in a good mood.")
                else listOf("Use the good energy on one job you've been putting off.", "Send someone a message and share the good mood.", "Get your next meal planned now, so later-you doesn't have to think.")
            Mood.GOOD -> if (evening) listOf("Wind down with something you enjoy, and keep screens dim before bed.", "Write down one thing that went well today.")
                else listOf("Have a glass of water now. It helps keep your energy steady.", "Plan a proper meal for later so you're not grabbing snacks.", "Write down one thing that went well so far today.")
            Mood.OKAY -> if (evening) listOf("Have a warm, caffeine-free drink and get comfy.", "Put on something easy to watch and give yourself a proper break.")
                else listOf("Have a glass of water, and a proper snack if it's been ages since you ate.", "Open a window or step outside for a minute of fresh air.", "Put on a song you love, loud.")
            Mood.BORED -> listOf("Boredom often feels like hunger. Have a glass of water and wait ten minutes before you snack.",
                "Do one tiny job: one drawer, one shelf or one pile.", "Message someone you haven't spoken to for a while.",
                "Play one of the snack games in Lemy instead of reaching for a snack.")
            Mood.TIRED -> if (evening) listOf("Screens off a little before bed, and keep the room cool and dark.", "Skip caffeine now so sleep comes easier, and head to bed a bit earlier tonight.")
                else listOf("Have a drink of water. Feeling tired is often a bit of thirst.", "Get some daylight: stand by a window or step outside for a few minutes.",
                    "Pick a proper snack with some protein instead of sugar. Sugar gives a quick lift, then a slump.")
            Mood.LOW -> listOf("Be kind to yourself today. One small thing is enough.", "Message someone you trust, even just to say hi.",
                "Have a warm drink and a proper meal, not just snacks.", "Write down three small things that went okay today, however small.")
            Mood.STRESSED -> listOf("Try box breathing: breathe in for 4, hold for 4, out for 4, hold for 4. Do it four times.",
                "Write down everything on your mind, then pick just one thing to deal with.", "Step away from the screen for five minutes and let your shoulders drop.")
            Mood.ANXIOUS -> listOf("Try 5-4-3-2-1: notice 5 things you can see, 4 you can hear, 3 you can touch, 2 you can smell and 1 you can taste.",
                "Breathe out for longer than you breathe in: in for 4, out for 6, a few times.", "Sit down with a warm drink, feet flat on the floor, and take your time.")
            Mood.ANGRY -> listOf("Count slowly to ten before you reply to anyone.", "Write down what annoyed you, then leave it for an hour before you decide what to do.",
                "Splash some cool water on your face and take a few slow breaths.")
        }
    }

    /** What Lemy offers: a tip, a move, or both (the other one is a button away). */
    data class Plan(val tip: String, val tipText: String, val moveText: String, val move: Move, val leadWithMove: Boolean)
    fun askFor(move: Move) =
        if (move.outside) "How about ${move.text}? About ${move.minutes} minutes. I'll check you really went out."
        else "How about ${move.text}? About ${move.minutes} minutes. I'll count the steps."

    /**
     * Mixes it up: roughly half the time a tip leads, more often when tired, low, worried or late in the evening.
     * [seed] varies the pick; [lastWasMove] stops it suggesting exercise twice in a row.
     */
    /** [gentle]: under-18s and eating-disorder history get tips only, with nothing about snacks or checking up on them. */
    fun plan(mood: Mood, slot: Slot, seed: Int, lastWasMove: Boolean = false, gentle: Boolean = false): Plan {
        val (moveText, move) = assess(mood, slot, seed)
        val list = tips(mood, slot).filter { !gentle || !it.contains("snack", ignoreCase = true) }.ifEmpty { listOf("Take a few minutes for something you enjoy.") }
        val tip = list[Math.floorMod(seed, list.size)]
        val movePercent = when {
            gentle || lastWasMove -> 0
            slot == Slot.EVENING -> 25
            mood == Mood.TIRED || mood == Mood.LOW || mood == Mood.ANXIOUS -> 35
            mood == Mood.GREAT || mood == Mood.GOOD || mood == Mood.BORED -> 55
            else -> 45
        }
        val said = if (gentle && mood == Mood.BORED) "Bored happens." else read(mood, slot)
        return Plan(tip, "$said Here's an idea: $tip", moveText, move, Math.floorMod(seed * 37 + 11, 100) < movePercent)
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

    const val GIVE_UP = "No worries, it happens. Maybe avoid the snacks for now, and try saying how you feel out loud. It really helps."

    /** Was it done? Steps since the promise, and for outside moves GPS distance too (null distance = GPS not running). */
    fun done(move: Move, stepsSince: Long?, gpsMetres: Double?): Boolean? {
        if (move.outside) {
            if (gpsMetres == null) return if (stepsSince == null) null else false
            return gpsMetres >= move.outsideMetres!! && (stepsSince == null || stepsSince >= move.steps / 2)
        }
        return stepsSince?.let { it >= move.steps }
    }
}
