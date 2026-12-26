package uk.matty77o.leanline.lemy

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix

/** How rare an item is. */
enum class Rarity(val label: String, val color: Int) {
    COMMON("Common", Color.rgb(140, 146, 160)), UNCOMMON("Uncommon", Color.rgb(46, 170, 90)), RARE("Rare", Color.rgb(45, 125, 230)),
    EPIC("Epic", Color.rgb(150, 80, 230)), LEGENDARY("Legendary", Color.rgb(240, 150, 20)), MYTHIC("Mythic", Color.rgb(240, 60, 140))
}

/** A finish on top of the colour. */
enum class Finish(val label: String, val tier: Int) { PLAIN("", 0), SPARKLE("Sparkly", 1), GLOW("Glowing", 2), RAINBOW("Rainbow", 3) }

/** A colourway: a hue turn (or a special tint) applied to the outfit's own colours. */
data class Colourway(val name: String, val hue: Float, val tier: Int, val special: Int = 0)

/** One thing Lemy can wear: an outfit in a colourway with a finish. Thousands of combinations. */
data class LemyItem(val outfit: LemyOutfit, val colour: Int = 0, val finish: Finish = Finish.PLAIN) {
    val id get() = "${outfit.name}|$colour|${finish.name}"
    val colourway get() = LemyWardrobe.COLOURS[colour.coerceIn(0, LemyWardrobe.COLOURS.lastIndex)]
    val rarity: Rarity get() {
        val score = LemyWardrobe.baseTier(outfit) + colourway.tier + finish.tier
        return Rarity.entries[score.coerceIn(0, Rarity.entries.lastIndex)]
    }
    val name: String get() = listOfNotNull(finish.label.ifBlank { null }, colourway.name.takeIf { colour != 0 }, outfit.label).joinToString(" ")
    companion object {
        val PLAIN = LemyItem(LemyOutfit.NONE)
        fun parse(s: String?): LemyItem? {
            if (s.isNullOrBlank()) return null
            val a = s.split('|')
            val o = LemyOutfit.entries.firstOrNull { it.name == a[0] } ?: return null
            return LemyItem(o, a.getOrNull(1)?.toIntOrNull() ?: 0, Finish.entries.firstOrNull { it.name == a.getOrNull(2) } ?: Finish.PLAIN)
        }
    }
}

/**
 * Lemy's wardrobe: every outfit in 14 colourways and 4 finishes, from Common to Mythic. Plain versions unlock with
 * milestones; everything else drops as you log, walk, work out, keep streaks and earn rewards. Kept on this phone.
 */
object LemyWardrobe {
    val COLOURS = listOf(
        Colourway("Original", 0f, 0), Colourway("Ruby", -25f, 1), Colourway("Tangerine", 25f, 1), Colourway("Sunshine", 55f, 1),
        Colourway("Lime", 85f, 1), Colourway("Emerald", 120f, 1), Colourway("Teal", 160f, 1), Colourway("Sky", 190f, 1),
        Colourway("Ocean", 215f, 1), Colourway("Violet", 260f, 1), Colourway("Berry", 300f, 1),
        Colourway("Midnight", 0f, 2, special = 1), Colourway("Ghost", 0f, 2, special = 2), Colourway("Golden", 0f, 2, special = 3))

    private val tier0 = setOf(LemyOutfit.SHADES, LemyOutfit.BOW, LemyOutfit.CAP, LemyOutfit.SWEATBAND, LemyOutfit.BOBBLE, LemyOutfit.CHEF,
        LemyOutfit.GLASSES, LemyOutfit.FLOWER, LemyOutfit.BOWTIE, LemyOutfit.HEADPHONES,
        LemyOutfit.TSHIRT, LemyOutfit.HOODIE, LemyOutfit.PYJAMAS, LemyOutfit.RAINCOAT, LemyOutfit.APRON,
        LemyOutfit.DUMBBELL, LemyOutfit.BALLOON, LemyOutfit.BASKETBALL, LemyOutfit.RACKET, LemyOutfit.BACKPACK, LemyOutfit.TRAINERS,
        LemyOutfit.SLIPPERS, LemyOutfit.WELLIES)
    private val tier2 = setOf(LemyOutfit.HALO, LemyOutfit.VIKING, LemyOutfit.TIARA, LemyOutfit.GRAD,
        LemyOutfit.SUPERHERO, LemyOutfit.ASTRONAUT, LemyOutfit.DINO, LemyOutfit.TUXEDO, LemyOutfit.XMAS_JUMPER,
        LemyOutfit.MONOCLE, LemyOutfit.TROPHY, LemyOutfit.JETPACK, LemyOutfit.ANGEL_WINGS, LemyOutfit.WAND) + LemyUnlocks.HOLIDAY
    fun baseTier(o: LemyOutfit) = when (o) {
        LemyOutfit.NONE -> 0; LemyOutfit.CROWN, LemyOutfit.ROYAL_ROBE, LemyOutfit.NAME_TAG, LemyOutfit.DRAGON_WINGS -> 3; in tier0 -> 0; in tier2 -> 2; else -> 1 }

    /** Every item there is. */
    val ALL: List<LemyItem> by lazy {
        LemyOutfit.entries.filter { it != LemyOutfit.NONE && it != LemyOutfit.NAME_TAG }.flatMap { o -> COLOURS.indices.flatMap { c -> Finish.entries.map { f -> LemyItem(o, c, f) } } }
    }

    /** Recolours an outfit layer: hue turn, or Midnight / Ghost / Golden tints. Null for the original. */
    fun matrix(item: LemyItem, timeSec: Float = 0f): ColorMatrix? {
        val cw = item.colourway
        val hue = cw.hue + if (item.finish == Finish.RAINBOW) (timeSec * 90f) % 360f else 0f
        if (cw.special == 0 && hue == 0f) return null
        val m = ColorMatrix()
        when (cw.special) {
            1 -> { m.setSaturation(0.35f); m.postConcat(ColorMatrix(floatArrayOf(0.5f, 0f, 0f, 0f, 10f, 0f, 0.5f, 0f, 0f, 10f, 0f, 0f, 0.6f, 0f, 40f, 0f, 0f, 0f, 1f, 0f))) }
            2 -> { m.setSaturation(0.1f); m.postConcat(ColorMatrix(floatArrayOf(0.6f, 0f, 0f, 0f, 110f, 0f, 0.6f, 0f, 0f, 115f, 0f, 0f, 0.6f, 0f, 125f, 0f, 0f, 0f, 0.92f, 0f))) }
            3 -> { m.setSaturation(0f); m.postConcat(ColorMatrix(floatArrayOf(1.1f, 0f, 0f, 0f, 60f, 0f, 0.85f, 0f, 0f, 30f, 0f, 0f, 0.35f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
        }
        if (hue != 0f) m.postConcat(hueMatrix(hue))
        return m
    }

    private fun hueMatrix(deg: Float): ColorMatrix {
        val r = Math.toRadians(deg.toDouble()); val c = Math.cos(r).toFloat(); val s = Math.sin(r).toFloat()
        val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
        return ColorMatrix(floatArrayOf(
            lr + c * (1 - lr) + s * (-lr), lg + c * (-lg) + s * (-lg), lb + c * (-lb) + s * (1 - lb), 0f, 0f,
            lr + c * (-lr) + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb + c * (-lb) + s * (-0.283f), 0f, 0f,
            lr + c * (-lr) + s * (-(1 - lr)), lg + c * (-lg) + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f))
    }

    // ---------- owning things ----------
    private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_wardrobe", Context.MODE_PRIVATE)
    fun dropped(ctx: Context): Set<String> = p(ctx).getStringSet("owned", emptySet())!!.toSet()
    /** What you own: drops, plus the plain originals your milestones and holidays have unlocked. */
    fun owned(ctx: Context, s: LemyStats): Set<String> {
        val seen = LemyLook.seenSeasonal(ctx)
        val plain = (LemyUnlocks.WEAR.map { it.first } + LemyUnlocks.HOLIDAY).filter { it != LemyOutfit.NONE && LemyUnlocks.wearOpen(it, s, seen) }
            .map { LemyItem(it).id }
        return dropped(ctx) + plain
    }
    private fun add(ctx: Context, id: String) = p(ctx).edit().putStringSet("owned", dropped(ctx) + id).apply()

    /** Where a drop came from: higher luck, rarer drops. */
    enum class Source(val label: String, val luck: Int) {
        DAILY("For a week of logging", 0), WORKOUT("For a 30-minute workout", 0), STEPS("For a 15,000-step day", 1),
        REWARD("For earning a reward", 2), STREAK("For your streak", 3)
    }

    private val ODDS = arrayOf(
        intArrayOf(720, 220, 50, 9, 1, 0),      // luck 0
        intArrayOf(520, 320, 125, 30, 4, 1),    // luck 1
        intArrayOf(250, 380, 250, 95, 20, 5),   // luck 2
        intArrayOf(60, 260, 360, 220, 75, 25)   // luck 3
    )

    val NAME_TAG = LemyItem(LemyOutfit.NAME_TAG)
    fun hasNameTag(ctx: Context) = NAME_TAG.id in dropped(ctx)
    /** Gives the name tag (once). */
    fun giveNameTag(ctx: Context): LemyItem? = if (hasNameTag(ctx)) null else NAME_TAG.also { add(ctx, it.id) }

    /** Rolls a drop (trying for something you don't have yet), saves it and returns it. 1 in 60 is the name tag until you have it. */
    fun roll(ctx: Context, src: Source, rnd: java.util.Random = java.util.Random()): LemyItem {
        if (!hasNameTag(ctx) && rnd.nextInt(60) == 0) return NAME_TAG.also { add(ctx, it.id) }
        val odds = ODDS[src.luck.coerceIn(0, ODDS.lastIndex)]
        var pick = rnd.nextInt(odds.sum()); var tier = 0
        while (pick >= odds[tier]) { pick -= odds[tier]; tier++ }
        val have = dropped(ctx)
        val pool = ALL.filter { it.rarity.ordinal == tier }.ifEmpty { ALL }
        val fresh = pool.filter { it.id !in have }
        val item = (fresh.ifEmpty { pool })[rnd.nextInt((fresh.ifEmpty { pool }).size)]
        add(ctx, item.id)
        return item
    }

    /** Each drop happens once: keyed by what earned it ("daily:20450", "streak:7"…). */
    fun claimed(ctx: Context, key: String) = key in p(ctx).getStringSet("claimed", emptySet())!!
    fun claim(ctx: Context, key: String) = p(ctx).edit().putStringSet("claimed", (p(ctx).getStringSet("claimed", emptySet())!! + key).toList().takeLast(400).toSet()).apply()
}
