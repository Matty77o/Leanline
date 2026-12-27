package uk.matty77o.leanline.lemy

import android.content.Context
import android.graphics.Color

/** Lemy's fur. Classic to start with; the rest unlock as you go. */
enum class LemyFur(val label: String, val fur: Int, val light: Int, val dark: Int, val cream: Int, val spot: Int, val line: Int, val unlockDays: Int, val reward: Boolean = false) {
    CLASSIC("Classic", Color.rgb(242, 178, 79), Color.rgb(255, 210, 127), Color.rgb(217, 138, 43), Color.rgb(255, 244, 224), Color.rgb(107, 63, 29), Color.rgb(122, 68, 22), 0),
    SNOW("Snow leopard", Color.rgb(226, 226, 232), Color.rgb(250, 250, 252), Color.rgb(188, 190, 204), Color.rgb(255, 255, 255), Color.rgb(92, 94, 112), Color.rgb(112, 114, 132), 7),
    GOLDEN("Golden", Color.rgb(255, 198, 56), Color.rgb(255, 230, 140), Color.rgb(230, 158, 28), Color.rgb(255, 248, 222), Color.rgb(150, 88, 18), Color.rgb(160, 96, 20), 14),
    STRAWBERRY("Strawberry", Color.rgb(255, 168, 190), Color.rgb(255, 210, 222), Color.rgb(235, 128, 160), Color.rgb(255, 240, 245), Color.rgb(196, 78, 118), Color.rgb(176, 68, 108), 21),
    MIDNIGHT("Midnight panther", Color.rgb(64, 60, 78), Color.rgb(98, 92, 118), Color.rgb(38, 35, 48), Color.rgb(128, 120, 148), Color.rgb(30, 27, 38), Color.rgb(22, 20, 28), 30),
    COSMIC("Cosmic", Color.rgb(152, 122, 240), Color.rgb(192, 172, 255), Color.rgb(112, 82, 210), Color.rgb(236, 230, 255), Color.rgb(72, 42, 150), Color.rgb(70, 40, 140), 50, reward = true)
}

/** Lemy's eyes. */
enum class LemyEyes(val label: String, val iris: Int, val deep: Int, val unlockDays: Int) {
    AMBER("Amber", Color.rgb(138, 90, 43), Color.rgb(59, 34, 18), 0),
    GREEN("Green", Color.rgb(96, 160, 72), Color.rgb(30, 72, 30), 3),
    BLUE("Blue", Color.rgb(84, 146, 224), Color.rgb(22, 52, 112), 10),
    VIOLET("Violet", Color.rgb(156, 104, 224), Color.rgb(62, 30, 112), 20),
    GOLD("Gold", Color.rgb(236, 184, 44), Color.rgb(122, 80, 10), 40)
}

/**
 * How Lemy looks on this phone: fur, eyes, what he wears, and whether he dresses up for holidays.
 * Unlocks come from days logged (and the rewards), so everyone starts with plain Lemy.
 */
data class LemyLook(val fur: LemyFur = LemyFur.CLASSIC, val eyes: LemyEyes = LemyEyes.AMBER, val wear: LemyItem = LemyItem.PLAIN,
                    val seasonal: Boolean = true, val body: LemyItem = LemyItem.PLAIN, val neck: LemyItem = LemyItem.PLAIN,
                    /** He's always Lemy until you find the name tag. */
                    val name: String = "Lemy",
                    val face: LemyItem = LemyItem.PLAIN, val back: LemyItem = LemyItem.PLAIN,
                    val hand: LemyItem = LemyItem.PLAIN, val feet: LemyItem = LemyItem.PLAIN) {
    /** What's in a slot. */
    fun get(s: Slot): LemyItem = when (s) { Slot.HEAD -> wear; Slot.FACE -> face; Slot.BODY -> body; Slot.NECK -> neck; Slot.BACK -> back; Slot.HAND -> hand; Slot.FEET -> feet }
    /** The same look with something new in a slot (the item's own slot). */
    fun with(i: LemyItem): LemyLook = when (if (i.outfit == LemyOutfit.NONE) null else i.outfit.slot) {
        Slot.HEAD -> copy(wear = i); Slot.FACE -> copy(face = i); Slot.BODY -> copy(body = i); Slot.NECK -> copy(neck = i)
        Slot.BACK -> copy(back = i); Slot.HAND -> copy(hand = i); Slot.FEET -> copy(feet = i); null -> this
    }
    fun cleared(s: Slot): LemyLook = when (s) { Slot.HEAD -> copy(wear = LemyItem.PLAIN); Slot.FACE -> copy(face = LemyItem.PLAIN); Slot.BODY -> copy(body = LemyItem.PLAIN)
        Slot.NECK -> copy(neck = LemyItem.PLAIN); Slot.BACK -> copy(back = LemyItem.PLAIN); Slot.HAND -> copy(hand = LemyItem.PLAIN); Slot.FEET -> copy(feet = LemyItem.PLAIN) }

    companion object {
        /** What every drawing of Lemy uses. Loaded when the app starts. */
        @Volatile var current = LemyLook()

        private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_look", Context.MODE_PRIVATE)
        fun load(ctx: Context): LemyLook {
            val s = p(ctx)
            fun <E : Enum<E>> e(key: String, values: Array<E>, def: E) = values.firstOrNull { it.name == s.getString(key, null) } ?: def
            return LemyLook(e("fur", LemyFur.entries.toTypedArray(), LemyFur.CLASSIC), e("eyes", LemyEyes.entries.toTypedArray(), LemyEyes.AMBER),
                LemyItem.parse(s.getString("wear", null)) ?: LemyItem.PLAIN, s.getBoolean("seasonal", true),
                LemyItem.parse(s.getString("body", null)) ?: LemyItem.PLAIN, LemyItem.parse(s.getString("neck", null)) ?: LemyItem.PLAIN,
                s.getString("name", null)?.takeIf { it.isNotBlank() } ?: "Lemy",
                LemyItem.parse(s.getString("face", null)) ?: LemyItem.PLAIN, LemyItem.parse(s.getString("back", null)) ?: LemyItem.PLAIN,
                LemyItem.parse(s.getString("hand", null)) ?: LemyItem.PLAIN, LemyItem.parse(s.getString("feet", null)) ?: LemyItem.PLAIN)
                // Glasses used to be hats: move them to the face slot
                .let { l -> if (l.wear.outfit.slot == Slot.FACE) l.copy(wear = LemyItem.PLAIN, face = l.wear) else l }
                .also { current = it; LemyName.value = it.name }
        }
        fun save(ctx: Context, l: LemyLook) {
            p(ctx).edit().putString("fur", l.fur.name).putString("eyes", l.eyes.name).putString("wear", l.wear.id).putString("body", l.body.id).putString("neck", l.neck.id).putString("name", l.name)
                .putString("face", l.face.id).putString("back", l.back.id).putString("hand", l.hand.id).putString("feet", l.feet.id)
                .putBoolean("seasonal", l.seasonal).putInt("designed", DESIGN_VERSION).apply()
            current = l; LemyName.value = l.name
            HomeLemy.refresh(ctx)
        }

        /** Bump to show "Design your Lemy" again after an update. */
        const val DESIGN_VERSION = 2
        fun designDue(ctx: Context) = p(ctx).getInt("designed", 0) < DESIGN_VERSION && android.os.Build.FINGERPRINT != "robolectric"
        fun markDesigned(ctx: Context) = p(ctx).edit().putInt("designed", DESIGN_VERSION).apply()

        /** Holiday outfits he's worn unlock for any day of the year. */
        fun seenSeasonal(ctx: Context): Set<String> = p(ctx).getStringSet("seen_season", emptySet())!!.toSet()
        fun noteSeasonal(ctx: Context, o: LemyOutfit) {
            if (o == LemyOutfit.NONE || o.name in seenSeasonal(ctx)) return
            p(ctx).edit().putStringSet("seen_season", seenSeasonal(ctx) + o.name).apply()
        }
        /** What's been shown as new in the designer. */
        fun seenUnlocks(ctx: Context): Set<String> = p(ctx).getStringSet("seen_unlocks", emptySet())!!.toSet()
        fun setSeenUnlocks(ctx: Context, s: Set<String>) = p(ctx).edit().putStringSet("seen_unlocks", s).apply()
    }
}

/** What you've done, for unlocking Lemy's looks. Worked out from your own log on this phone. */
data class LemyStats(val daysLogged: Int = 0, val longestStreak: Int = 0, val bestSteps: Int = 0, val totalSteps: Long = 0,
                     val workouts: Int = 0, val waterDays: Int = 0, val kgLost: Double = 0.0, val rewards: Int = 0) {
    companion object {
        /** Longest run of consecutive days in [days]. */
        fun streak(days: Collection<Long>): Int {
            var best = 0; var run = 0; var last = Long.MIN_VALUE
            for (d in days.toSortedSet()) { run = if (d == last + 1) run + 1 else 1; best = maxOf(best, run); last = d }
            return best
        }
    }
}

/** One unlock rule: a name for the goal and a test. */
data class Unlock(val how: String, val test: (LemyStats) -> Boolean)

/** What unlocks what: days logged, steps, streaks, workouts, water, weight lost, rewards and holidays. */
object LemyUnlocks {
    private fun days(n: Int) = Unlock("Log $n days") { it.daysLogged >= n }
    private fun streak(n: Int) = Unlock("Log $n days in a row") { it.longestStreak >= n }
    private fun stepsDay(n: Int) = Unlock("Walk %,d steps in a day".format(n)) { it.bestSteps >= n }
    private fun stepsTotal(n: Long) = Unlock("Walk %,d steps in total".format(n)) { it.totalSteps >= n }
    private fun workouts(n: Int) = Unlock("Log $n workouts") { it.workouts >= n }
    private fun water(n: Int) = Unlock("Drink 1.5 litres on $n days") { it.waterDays >= n }
    private fun lost(kg: Int) = Unlock("Lose $kg kg") { it.kgLost >= kg - 0.05 }
    private fun rewards(n: Int) = Unlock(if (n == 1) "Earn a reward" else "Earn $n rewards") { it.rewards >= n }

    /** Things he can wear all year, easiest first. */
    val WEAR: List<Pair<LemyOutfit, Unlock>> = listOf(
        LemyOutfit.NONE to Unlock("") { true },
        LemyOutfit.SHADES to days(3), LemyOutfit.BOW to days(5), LemyOutfit.CAP to days(7),
        LemyOutfit.SWEATBAND to stepsDay(10_000), LemyOutfit.HEADPHONES to workouts(5), LemyOutfit.GLASSES to streak(7),
        LemyOutfit.FLOWER to water(10), LemyOutfit.CHEF to days(10), LemyOutfit.BOBBLE to days(14), LemyOutfit.BOWTIE to lost(1),
        LemyOutfit.MEDAL to stepsDay(15_000), LemyOutfit.PARTY to days(21), LemyOutfit.HEARTS to streak(14), LemyOutfit.WIZARD to rewards(1),
        LemyOutfit.TOP_HAT to lost(3), LemyOutfit.COWBOY to workouts(25), LemyOutfit.PIRATE to stepsTotal(250_000), LemyOutfit.TAM to days(30),
        LemyOutfit.FLOWER_CROWN to water(30), LemyOutfit.HALO to streak(30), LemyOutfit.VIKING to workouts(50), LemyOutfit.TIARA to lost(5),
        LemyOutfit.ANTENNAE to stepsTotal(500_000), LemyOutfit.GRAD to days(100), LemyOutfit.CROWN to rewards(3),
        // Full outfits
        LemyOutfit.TSHIRT to days(2), LemyOutfit.GYM_VEST to workouts(3), LemyOutfit.PYJAMAS to streak(5), LemyOutfit.RAINCOAT to water(5),
        LemyOutfit.FOOTY to stepsDay(8_000), LemyOutfit.HOODIE to days(12), LemyOutfit.APRON to days(15), LemyOutfit.KARATE to workouts(15),
        LemyOutfit.XMAS_JUMPER to days(20), LemyOutfit.SCRUBS to water(20), LemyOutfit.PARTY_DRESS to streak(21), LemyOutfit.DUNGAREES to days(25),
        LemyOutfit.TUTU to stepsTotal(100_000), LemyOutfit.SUPERHERO to stepsDay(20_000), LemyOutfit.TUXEDO to lost(4), LemyOutfit.DINO to workouts(40),
        LemyOutfit.KILT to days(40), LemyOutfit.LAB_COAT to days(50), LemyOutfit.ASTRONAUT to stepsTotal(1_000_000), LemyOutfit.ROYAL_ROBE to rewards(5),
        // Face, paw, back and feet
        LemyOutfit.TRAINERS to days(1), LemyOutfit.BALLOON to days(4), LemyOutfit.DUMBBELL to workouts(2), LemyOutfit.HEART_GLASSES to days(6),
        LemyOutfit.SLIPPERS to streak(4), LemyOutfit.BACKPACK to stepsDay(7_000), LemyOutfit.WELLIES to water(3), LemyOutfit.BASKETBALL to workouts(8),
        LemyOutfit.RACKET to workouts(12), LemyOutfit.STAR_GLASSES to streak(10), LemyOutfit.UMBRELLA to water(12), LemyOutfit.BOUQUET to days(18),
        LemyOutfit.FAIRY_WINGS to stepsTotal(150_000), LemyOutfit.ROLLER_SKATES to stepsDay(14_000), LemyOutfit.SNORKEL to water(25),
        LemyOutfit.GUITAR to days(35), LemyOutfit.HERO_MASK to stepsDay(18_000), LemyOutfit.SALTIRE_FLAG to days(45), LemyOutfit.FLIPPERS to water(40),
        LemyOutfit.WAND to rewards(2), LemyOutfit.ANGEL_WINGS to streak(45), LemyOutfit.BAT_WINGS to workouts(30), LemyOutfit.COWBOY_BOOTS to lost(6),
        LemyOutfit.TROPHY to rewards(4), LemyOutfit.MONOCLE to days(75), LemyOutfit.JETPACK to stepsTotal(750_000), LemyOutfit.DRAGON_WINGS to streak(100))
    val HOLIDAY = listOf(LemyOutfit.SANTA, LemyOutfit.BUNNY, LemyOutfit.CRESCENT, LemyOutfit.LANTERN, LemyOutfit.WITCH,
        LemyOutfit.SHAMROCK, LemyOutfit.SALTIRE)

    val FUR: Map<LemyFur, Unlock> = mapOf(LemyFur.CLASSIC to Unlock("") { true }, LemyFur.SNOW to days(7), LemyFur.GOLDEN to stepsDay(12_000),
        LemyFur.STRAWBERRY to streak(10), LemyFur.MIDNIGHT to days(30), LemyFur.COSMIC to rewards(1))
    val EYES: Map<LemyEyes, Unlock> = mapOf(LemyEyes.AMBER to Unlock("") { true }, LemyEyes.GREEN to days(3), LemyEyes.BLUE to water(7),
        LemyEyes.VIOLET to workouts(10), LemyEyes.GOLD to lost(2))

    fun furOpen(f: LemyFur, s: LemyStats) = FUR[f]?.test?.invoke(s) ?: false
    fun eyesOpen(e: LemyEyes, s: LemyStats) = EYES[e]?.test?.invoke(s) ?: false
    fun wearOpen(o: LemyOutfit, s: LemyStats, seen: Set<String>): Boolean =
        WEAR.firstOrNull { it.first == o }?.second?.test?.invoke(s) ?: (o.name in seen)
    fun wearHow(o: LemyOutfit): String = WEAR.firstOrNull { it.first == o }?.second?.how ?: "Wear it on its holiday first"
    fun furHow(f: LemyFur) = FUR[f]?.how ?: ""
    fun eyesHow(e: LemyEyes) = EYES[e]?.how ?: ""
}

/** Lemy's name, as shown everywhere in the app. "Lemy" until you find the name tag and rename him. */
object LemyName {
    @Volatile var value: String = "Lemy"
    /** "Lemy's" (or "Biscuit's"). */
    val possessive get() = value + "'s"
    const val MAX = 14
    fun clean(s: String) = s.replace(Regex("[^\\p{L}\\p{N} '\\-]"), "").trim().take(MAX).ifBlank { "Lemy" }
}

/**
 * Lemy's pronouns. Lemy starts as "they"; some outfits change that (a tutu or a party dress: she; a tuxedo or a
 * top hat: he). Lemy just mentions it once, casually, when it changes.
 */
enum class LemyGender(val they: String, val them: String, val their: String, val theyre: String, val theyll: String, val self: String) {
    NEUTRAL("they", "them", "their", "they're", "they'll", "themself"),
    HE("he", "him", "his", "he's", "he'll", "himself"),
    SHE("she", "her", "her", "she's", "she'll", "herself");
    companion object {
        private val FEM = setOf(LemyOutfit.TUTU, LemyOutfit.PARTY_DRESS, LemyOutfit.TIARA, LemyOutfit.BOW, LemyOutfit.FLOWER_CROWN)
        private val MASC = setOf(LemyOutfit.TUXEDO, LemyOutfit.TOP_HAT, LemyOutfit.BOWTIE)
        fun of(l: LemyLook): LemyGender {
            val worn = listOf(l.wear.outfit, l.body.outfit, l.neck.outfit)
            val f = worn.count { it in FEM }; val m = worn.count { it in MASC }
            return if (f > m) SHE else if (m > f) HE else NEUTRAL
        }
        /** What Lemy says when it changes (once). */
        fun line(g: LemyGender) = when (g) {
            SHE -> "Ooh, I like this. I'm going by she now."
            HE -> "Looking sharp. I'm going by he now."
            NEUTRAL -> "Back to my usual self."
        }
    }
}

/** Pronouns for text about Lemy, in step with what Lemy's wearing. */
object LemyP {
    private val g get() = LemyGender.of(LemyLook.current)
    val they get() = g.they
    @get:JvmName("getTheyCap") val They get() = g.they.replaceFirstChar { it.uppercase() }
    val them get() = g.them
    val their get() = g.their
    @get:JvmName("getTheirCap") val Their get() = g.their.replaceFirstChar { it.uppercase() }
    val theyre get() = g.theyre
    @get:JvmName("getTheyreCap") val Theyre get() = g.theyre.replaceFirstChar { it.uppercase() }
    val theyll get() = g.theyll
    @get:JvmName("getTheyllCap") val Theyll get() = g.theyll.replaceFirstChar { it.uppercase() }
    val self get() = g.self
    /** Verb that agrees: v("point", "points"). */
    fun v(plural: String, singular: String) = if (g == LemyGender.NEUTRAL) plural else singular
}
