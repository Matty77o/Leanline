package uk.matty77o.leanline.lemy

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser
import java.time.LocalDate
import java.time.MonthDay

/** What Lemy's wearing. */
/** Where an item goes. */
enum class Slot(val label: String) { HEAD("Hats"), FACE("Face"), BODY("Outfits"), NECK("Neck"), BACK("Back"), HAND("In paw"), FEET("Feet") }

enum class LemyOutfit(val label: String, val slot: Slot = Slot.HEAD) {
    NONE("No outfit"), SANTA("Santa hat and scarf"), PARTY("Party hat"), TAM("Tartan tam"), HEARTS("Heart headband"),
    CHEF("Chef's hat"), SHAMROCK("Shamrock"), BUNNY("Bunny ears"), CRESCENT("Eid crescent"), LANTERN("Red lantern"),
    WITCH("Halloween hat"), SHADES("Sunglasses", Slot.FACE), BOBBLE("Bobble hat"), SALTIRE("Saltire scarf"), BOW("Bow"), CROWN("Crown"),
    CAP("Cap"), SWEATBAND("Sweatband"), HEADPHONES("Headphones"), GLASSES("Glasses", Slot.FACE), FLOWER("Flower"), BOWTIE("Bow tie", Slot.NECK),
    MEDAL("Gold medal", Slot.NECK), WIZARD("Wizard hat"), TOP_HAT("Top hat"), COWBOY("Cowboy hat"), PIRATE("Pirate hat"), FLOWER_CROWN("Flower crown"),
    HALO("Halo"), VIKING("Viking helmet"), TIARA("Tiara"), ANTENNAE("Bee antennae"), GRAD("Graduation cap"),
    // Full outfits
    TSHIRT("T-shirt", Slot.BODY), HOODIE("Hoodie", Slot.BODY), XMAS_JUMPER("Christmas jumper", Slot.BODY), FOOTY("Football kit", Slot.BODY),
    GYM_VEST("Gym vest", Slot.BODY), DUNGAREES("Dungarees", Slot.BODY), TUTU("Tutu", Slot.BODY), KILT("Kilt", Slot.BODY),
    SUPERHERO("Superhero suit", Slot.BODY), ASTRONAUT("Astronaut suit", Slot.BODY), DINO("Dino onesie", Slot.BODY), APRON("Chef's apron", Slot.BODY),
    LAB_COAT("Lab coat", Slot.BODY), PARTY_DRESS("Party dress", Slot.BODY), PYJAMAS("Pyjamas", Slot.BODY), RAINCOAT("Raincoat", Slot.BODY),
    TUXEDO("Tuxedo", Slot.BODY), KARATE("Karate gi", Slot.BODY), ROYAL_ROBE("Royal robe", Slot.BODY), SCRUBS("Scrubs", Slot.BODY),
    // Face
    HEART_GLASSES("Heart glasses", Slot.FACE), STAR_GLASSES("Star glasses", Slot.FACE), MONOCLE("Monocle", Slot.FACE),
    HERO_MASK("Hero mask", Slot.FACE), SNORKEL("Snorkel", Slot.FACE),
    // In paw
    DUMBBELL("Dumbbell", Slot.HAND), BALLOON("Balloon", Slot.HAND), WAND("Magic wand", Slot.HAND), GUITAR("Guitar", Slot.HAND),
    TROPHY("Trophy", Slot.HAND), SALTIRE_FLAG("Saltire flag", Slot.HAND), UMBRELLA("Umbrella", Slot.HAND), RACKET("Tennis racket", Slot.HAND),
    BOUQUET("Bouquet", Slot.HAND), BASKETBALL("Basketball", Slot.HAND),
    // Back
    ANGEL_WINGS("Angel wings", Slot.BACK), FAIRY_WINGS("Fairy wings", Slot.BACK), BAT_WINGS("Bat wings", Slot.BACK),
    DRAGON_WINGS("Dragon wings", Slot.BACK), JETPACK("Jetpack", Slot.BACK), BACKPACK("Backpack", Slot.BACK),
    // Feet
    TRAINERS("Trainers", Slot.FEET), WELLIES("Wellies", Slot.FEET), ROLLER_SKATES("Roller skates", Slot.FEET),
    FLIPPERS("Flippers", Slot.FEET), SLIPPERS("Slippers", Slot.FEET), COWBOY_BOOTS("Cowboy boots", Slot.FEET),
    /** Find this and you can rename him. */
    NAME_TAG("Name tag", Slot.NECK)
}

/**
 * Picks what Lemy wears for the holidays this phone celebrates (Me → Feast days).
 * Everyone gets the holiday hat for the classic seasons. With Lemy Plus he dresses head to toe for each season,
 * and also dresses up for Diwali, Hanukkah, Passover, Rosh Hashanah, Vaisakhi, Mother's and Father's Day,
 * Thanksgiving and the Fourth of July.
 */
object LemySeason {
    @Volatile var enabled = true
    private val S = uk.matty77o.leanline.engine.Seasons
    private fun plus() = runCatching { uk.matty77o.leanline.plus.Plus.active.value }.getOrDefault(false)

    fun outfit(d: LocalDate = LocalDate.now()): LemyItem {
        val look = LemyLook.current
        if (!enabled || !look.seasonal) return look.wear
        return seasonal(d).takeIf { it != LemyOutfit.NONE }?.let { LemyItem(it) } ?: look.wear
    }

    /** The holiday hat for a date, or NONE. */
    fun seasonal(d: LocalDate = LocalDate.now(), plus: Boolean = plus()): LemyOutfit {
        val season = S.now(d) ?: return LemyOutfit.NONE
        return when (season) {
            S.EID -> LemyOutfit.CRESCENT; S.LUNAR -> LemyOutfit.LANTERN; S.PANCAKE -> LemyOutfit.CHEF; S.EASTER -> LemyOutfit.BUNNY
            S.ST_PATRICKS -> LemyOutfit.SHAMROCK; S.VALENTINES -> LemyOutfit.HEARTS; S.BURNS -> LemyOutfit.TAM; S.ST_ANDREWS -> LemyOutfit.SALTIRE
            S.CHRISTMAS -> LemyOutfit.SANTA; S.HOGMANAY -> LemyOutfit.PARTY; S.HALLOWEEN -> LemyOutfit.WITCH
            // Plus-only seasons
            S.DIWALI, S.VAISAKHI -> if (plus) LemyOutfit.FLOWER_CROWN else LemyOutfit.NONE
            S.HANUKKAH -> if (plus) LemyOutfit.BOBBLE else LemyOutfit.NONE
            S.PASSOVER, S.ROSH -> if (plus) LemyOutfit.FLOWER else LemyOutfit.NONE
            S.MOTHERS -> if (plus) LemyOutfit.FLOWER else LemyOutfit.NONE
            S.FATHERS -> if (plus) LemyOutfit.TOP_HAT else LemyOutfit.NONE
            S.THANKSGIVING -> if (plus) LemyOutfit.CHEF else LemyOutfit.NONE
            S.JULY_4 -> if (plus) LemyOutfit.PARTY else LemyOutfit.NONE
            else -> LemyOutfit.NONE
        }
    }

    /** Plus: the rest of the seasonal outfit (clothes, face, back, paw, feet). Empty without Plus. */
    fun fullOutfit(d: LocalDate = LocalDate.now(), plus: Boolean = plus()): List<LemyOutfit> {
        if (!plus) return emptyList()
        return when (S.now(d)) {
            S.CHRISTMAS -> listOf(LemyOutfit.XMAS_JUMPER, LemyOutfit.SLIPPERS)
            S.HOGMANAY -> listOf(LemyOutfit.TUXEDO, LemyOutfit.BALLOON, LemyOutfit.STAR_GLASSES)
            S.BURNS -> listOf(LemyOutfit.KILT, LemyOutfit.SALTIRE_FLAG)
            S.ST_ANDREWS -> listOf(LemyOutfit.KILT, LemyOutfit.SALTIRE_FLAG)
            S.VALENTINES -> listOf(LemyOutfit.HEART_GLASSES, LemyOutfit.BOUQUET)
            S.PANCAKE, S.THANKSGIVING -> listOf(LemyOutfit.APRON)
            S.ST_PATRICKS -> listOf(LemyOutfit.HOODIE, LemyOutfit.BALLOON)
            S.EASTER -> listOf(LemyOutfit.DUNGAREES, LemyOutfit.BOUQUET, LemyOutfit.WELLIES)
            S.EID -> listOf(LemyOutfit.ROYAL_ROBE, LemyOutfit.BALLOON)
            S.LUNAR -> listOf(LemyOutfit.ROYAL_ROBE, LemyOutfit.BALLOON)
            S.DIWALI, S.VAISAKHI -> listOf(LemyOutfit.ROYAL_ROBE, LemyOutfit.BALLOON)
            S.HANUKKAH -> listOf(LemyOutfit.HOODIE, LemyOutfit.SLIPPERS)
            S.PASSOVER, S.ROSH -> listOf(LemyOutfit.TUXEDO)
            S.MOTHERS -> listOf(LemyOutfit.BOUQUET)
            S.FATHERS -> listOf(LemyOutfit.BOWTIE, LemyOutfit.TUXEDO)
            S.JULY_4 -> listOf(LemyOutfit.STAR_GLASSES, LemyOutfit.BALLOON)
            S.HALLOWEEN -> listOf(LemyOutfit.BAT_WINGS, LemyOutfit.WAND)
            else -> emptyList()
        }
    }

    /**
     * [look] dressed for today's season, if holiday outfits are on. The holiday extras only go in slots you've left
     * empty: anything you chose yourself stays on.
     */
    fun dressed(look: LemyLook): LemyLook {
        if (!enabled || !look.seasonal) return look
        return fullOutfit().fold(look) { l, o -> if (l.get(o.slot) == LemyItem.PLAIN) l.with(LemyItem(o)) else l }
    }

    /** What Lemy actually looks like today with [look] (holiday hat and extras included), and the holiday, if any. */
    fun today(look: LemyLook): Pair<LemyLook, uk.matty77o.leanline.engine.Seasons.Season?> {
        if (!enabled || !look.seasonal) return look to null
        val hat = seasonal()
        if (hat == LemyOutfit.NONE && fullOutfit().isEmpty()) return look to null
        val withHat = if (hat != LemyOutfit.NONE) look.copy(wear = LemyItem(hat)) else look
        return dressed(withHat) to S.now()
    }
}

/** The outfits, drawn in Lemy's art space. */
object LemyOutfits {
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val cache = HashMap<String, Path>()
    private fun p(d: String) = cache.getOrPut(d) { PathParser.createPathFromPathData(d) }
    private fun fill(c: Canvas, d: String, color: Int, a: Float = 1f) { f.color = color; f.alpha = (a * 255).toInt(); c.drawPath(p(d), f) }
    private fun line(c: Canvas, d: String, color: Int, w: Float, a: Float = 1f) { s.color = color; s.strokeWidth = w; s.alpha = (a * 255).toInt(); s.pathEffect = null; c.drawPath(p(d), s) }
    private fun both(c: Canvas, d: String, color: Int, edge: Int, w: Float) { fill(c, d, color); line(c, d, edge, w) }
    private fun circle(c: Canvas, x: Float, y: Float, r: Float, color: Int, edge: Int? = null) {
        f.color = color; f.alpha = 255; c.drawCircle(x, y, r, f)
        if (edge != null) { s.color = edge; s.strokeWidth = 1f; s.alpha = 255; s.pathEffect = null; c.drawCircle(x, y, r, s) }
    }

    private val RED = Color.rgb(229, 51, 59); private val RED_D = Color.rgb(142, 28, 34)
    private val WHITE_EDGE = Color.rgb(217, 217, 227)

    /** Scarves: on the neck, drawn before the head. */
    fun drawNeck(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.SANTA -> {
                both(c, "M30,62 Q50,72 70,62 L72,68 Q50,78 28,68 Z", RED, RED_D, 1f)
                both(c, "M60,70 L66,86 L59,87 L55,72 Z", RED, RED_D, 1f)
                line(c, "M36,65 v6 M44,67 v6 M52,67 v6", Color.WHITE, 1.4f, 0.8f)
            }
            LemyOutfit.SALTIRE -> {
                both(c, "M30,62 Q50,72 70,62 L72,68 Q50,78 28,68 Z", Color.rgb(0, 101, 189), Color.rgb(0, 66, 122), 1f)
                line(c, "M33,63 L45,72 M45,63 L33,72 M57,64 L67,71 M67,64 L57,71", Color.WHITE, 1.6f)
            }
            LemyOutfit.BOBBLE -> {
                both(c, "M30,62 Q50,72 70,62 L72,68 Q50,78 28,68 Z", Color.rgb(61, 123, 224), Color.rgb(34, 72, 154), 1f)
                both(c, "M60,70 L66,86 L59,87 L55,72 Z", Color.rgb(61, 123, 224), Color.rgb(34, 72, 154), 1f)
            }
            LemyOutfit.NAME_TAG -> {
                line(c, "M31,64 Q50,72 69,64", 0xFFE5484D.toInt(), 3f)
                circle(c, 50f, 72f, 4.2f, 0xFFFFC83D.toInt(), 0xFFB07818.toInt())
                line(c, "M48,71 H52 M48,73 H51", 0xFFB07818.toInt(), 0.8f)
            }
            LemyOutfit.BOWTIE -> {
                both(c, "M50,66 L40,61 Q38,66 40,71 Z", 0xFFE5333B.toInt(), 0xFF8E1C22.toInt(), 1f)
                both(c, "M50,66 L60,61 Q62,66 60,71 Z", 0xFFE5333B.toInt(), 0xFF8E1C22.toInt(), 1f)
                circle(c, 50f, 66f, 2.6f, 0xFFC2262E.toInt(), 0xFF8E1C22.toInt())
            }
            LemyOutfit.MEDAL -> {
                line(c, "M38,60 L48,74 M62,60 L52,74", 0xFF2D6BE0.toInt(), 2.6f)
                circle(c, 50f, 77f, 5.4f, 0xFFFFC83D.toInt(), 0xFFB07818.toInt())
                fill(c, "M50,73.6 l1,2 2.2,0.3 -1.6,1.6 0.4,2.2 -2,-1.05 -2,1.05 0.4,-2.2 -1.6,-1.6 2.2,-0.3z", 0xFFFFF2B8.toInt())
            }
            else -> {}
        }
    }

    private val torso = Path().apply { addOval(android.graphics.RectF(28f, 58f, 72f, 94f), Path.Direction.CW) }

    /** Clothes on his body: clipped to his tummy, then his outline drawn again on top. */
    fun drawBody(c: Canvas, o: LemyOutfit, outline: Int) {
        if (o.slot != Slot.BODY) return
        c.save(); c.clipPath(torso)
        when (o) {
            LemyOutfit.TSHIRT -> {
                fill(c, "M20,56 H80 V88 H20 Z", 0xFF4D9BFF.toInt())
                fill(c, "M50,77 c-3,-4.5 -8.5,-1 -4.5,3.5 l4.5,4 4.5,-4 c4,-4.5 -1.5,-8 -4.5,-3.5z", 0xFFFFFFFF.toInt())
            }
            LemyOutfit.HOODIE -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF8E6BFF.toInt())
                both(c, "M40,82 H60 Q61,82 61,84 V90 H39 V84 Q39,82 40,82 Z", 0xFF7A57EE.toInt(), 0xFF5B3FC4.toInt(), 0.8f)
                line(c, "M45,64 V72 M55,64 V72", 0xFFFFFFFF.toInt(), 1f)
                circle(c, 45f, 73f, 1f, 0xFFFFFFFF.toInt())
                circle(c, 55f, 73f, 1f, 0xFFFFFFFF.toInt())
            }
            LemyOutfit.XMAS_JUMPER -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFD7263D.toInt())
                fill(c, "M20,70 H80 V74 H20 Z M20,86 H80 V90 H20 Z", 0xFF2F8F4E.toInt())
                line(c, "M50,76 v8 M46,78 l8,4 M54,78 l-8,4", 0xFFFFFFFF.toInt(), 1.2f)
                circle(c, 34f, 80f, 1.4f, 0xFFFFFFFF.toInt())
                circle(c, 66f, 80f, 1.4f, 0xFFFFFFFF.toInt())
            }
            LemyOutfit.FOOTY -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFE5484D.toInt())
                fill(c, "M44,56 H56 V94 H44 Z", 0xFFFFFFFF.toInt())
                fill(c, "M40,62 Q50,67 60,62 L58,60 Q50,64 42,60 Z", 0xFFFFFFFF.toInt())
                line(c, "M47,74 h5 l-3,9", 0xFFE5484D.toInt(), 1.6f)
            }
            LemyOutfit.GYM_VEST -> {
                fill(c, "M30,60 Q40,70 50,70 Q60,70 70,60 L74,94 H26 Z", 0xFF2DB34A.toInt())
                line(c, "M42,80 H58 M42,77 V83 M58,77 V83 M40,78.5 V81.5 M60,78.5 V81.5", 0xFFFFFFFF.toInt(), 1.6f)
            }
            LemyOutfit.DUNGAREES -> {
                fill(c, "M20,80 H80 V94 H20 Z M38,66 H62 V82 H38 Z", 0xFF3D7BE0.toInt())
                line(c, "M38,66 L32,60 M62,66 L68,60", 0xFF3D7BE0.toInt(), 3f)
                circle(c, 40f, 68f, 1.4f, 0xFFFFC83D.toInt())
                circle(c, 60f, 68f, 1.4f, 0xFFFFC83D.toInt())
                both(c, "M45,71 H55 V77 H45 Z", 0xFF356CC8.toInt(), 0xFF24509B.toInt(), 0.7f)
            }
            LemyOutfit.TUTU -> {
                fill(c, "M20,56 H80 V80 H20 Z", 0xFFFF8FB1.toInt())
                both(c, "M24,80 Q28,74 32,80 Q36,74 40,80 Q44,74 48,80 Q52,74 56,80 Q60,74 64,80 Q68,74 72,80 Q76,74 80,80 L82,88 Q50,96 18,88 Z", 0xFFFFC2D6.toInt(), 0xFFFF8FB1.toInt(), 0.8f)
            }
            LemyOutfit.KILT -> {
                fill(c, "M20,56 H80 V80 H20 Z", 0xFFFFFFFF.toInt())
                fill(c, "M20,80 H80 V94 H20 Z", 0xFF2F6B3A.toInt())
                line(c, "M24,80 V94 M32,80 V94 M40,80 V94 M48,80 V94 M56,80 V94 M64,80 V94 M72,80 V94", 0xFFC8343B.toInt(), 1f)
                line(c, "M20,84 H80 M20,90 H80", 0xFF1E3F8A.toInt(), 1.4f)
                fill(c, "M20,78 H80 V81 H20 Z", 0xFF5A3A1E.toInt())
                both(c, "M46,82 H54 Q55,82 55,84 V89 Q50,92 45,89 V84 Q45,82 46,82 Z", 0xFFA86A33.toInt(), 0xFF6B3F1D.toInt(), 0.8f)
            }
            LemyOutfit.SUPERHERO -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF3D7BE0.toInt())
                both(c, "M42,70 L58,70 L50,82 Z", 0xFFFFC83D.toInt(), 0xFFB07818.toInt(), 0.8f)
                fill(c, "M20,84 H80 V87 H20 Z", 0xFFFFC83D.toInt())
            }
            LemyOutfit.ASTRONAUT -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFF2F4F8.toInt())
                both(c, "M42,70 H58 Q60,70 60,72 V80 Q60,82 58,82 H42 Q40,82 40,80 V72 Q40,70 42,70 Z", 0xFFC9D2E3.toInt(), 0xFF8E99B0.toInt(), 0.8f)
                circle(c, 45f, 74f, 1.4f, 0xFFE5484D.toInt())
                circle(c, 50f, 74f, 1.4f, 0xFF2DB34A.toInt())
                circle(c, 55f, 74f, 1.4f, 0xFF3D7BE0.toInt())
                fill(c, "M43,77.5 H57 V79 H43 Z", 0xFF8E99B0.toInt())
                line(c, "M20,88 H80", 0xFFFF8A1F.toInt(), 2f)
            }
            LemyOutfit.DINO -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF5FBF5A.toInt())
                fill(c, "M38,68 Q50,64 62,68 L62,92 L38,92 Z", 0xFFD8F2B5.toInt())
                line(c, "M40,74 H60 M40,80 H60 M40,86 H60", 0xFF9BD47A.toInt(), 1f)
            }
            LemyOutfit.APRON -> {
                fill(c, "M36,60 H64 V94 H36 Z", 0xFFFFFFFF.toInt())
                line(c, "M36,60 L30,58 M64,60 L70,58", 0xFFFFFFFF.toInt(), 2f)
                both(c, "M43,80 H57 V88 H43 Z", 0xFFF4F4F8.toInt(), 0xFFC9C9D6.toInt(), 0.8f)
                line(c, "M36,72 L24,74 M64,72 L76,74", 0xFFFFFFFF.toInt(), 1.6f)
            }
            LemyOutfit.LAB_COAT -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFFFFFFF.toInt())
                fill(c, "M44,60 L50,70 L56,60 L56,94 L44,94 Z", 0xFF7FB3FF.toInt())
                line(c, "M44,60 L50,74 L56,60 M50,74 V94", 0xFFC9C9D6.toInt(), 1f)
                both(c, "M60,76 H68 V84 H60 Z", 0xFFF4F4F8.toInt(), 0xFFC9C9D6.toInt(), 0.7f)
                line(c, "M62,74 V79", 0xFF3D7BE0.toInt(), 1.2f)
            }
            LemyOutfit.PARTY_DRESS -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFB98CFF.toInt())
                fill(c, "M20,76 H80 V79 H20 Z", 0xFFFFD34D.toInt())
                circle(c, 34f, 86f, 1.4f, 0xFFFFFFFF.toInt())
                circle(c, 44f, 90f, 1.4f, 0xFFFFFFFF.toInt())
                circle(c, 56f, 90f, 1.4f, 0xFFFFFFFF.toInt())
                circle(c, 66f, 86f, 1.4f, 0xFFFFFFFF.toInt())
                circle(c, 50f, 84f, 1.4f, 0xFFFFFFFF.toInt())
            }
            LemyOutfit.PYJAMAS -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFAFC8FF.toInt())
                line(c, "M20,62 H80 M20,68 H80 M20,74 H80 M20,80 H80 M20,86 H80 M20,92 H80", 0xFFFFFFFF.toInt(), 1.6f)
                circle(c, 50f, 70f, 1.2f, 0xFF6B7FD6.toInt())
                circle(c, 50f, 78f, 1.2f, 0xFF6B7FD6.toInt())
                circle(c, 50f, 86f, 1.2f, 0xFF6B7FD6.toInt())
            }
            LemyOutfit.RAINCOAT -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFFFD034.toInt())
                line(c, "M50,62 V94", 0xFFD9A800.toInt(), 1.2f)
                circle(c, 46f, 70f, 1.3f, 0xFFD9A800.toInt())
                circle(c, 46f, 78f, 1.3f, 0xFFD9A800.toInt())
                circle(c, 46f, 86f, 1.3f, 0xFFD9A800.toInt())
                line(c, "M30,84 H38 M62,84 H70", 0xFFD9A800.toInt(), 1.2f)
            }
            LemyOutfit.TUXEDO -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF24212E.toInt())
                fill(c, "M42,60 L50,66 L58,60 L56,94 H44 Z", 0xFFFFFFFF.toInt())
                both(c, "M50,66 L45,63 Q44,66 45,69 Z M50,66 L55,63 Q56,66 55,69 Z", 0xFF24212E.toInt(), 0xFF000000.toInt(), 0.6f)
                circle(c, 50f, 75f, 1f, 0xFF24212E.toInt())
                circle(c, 50f, 81f, 1f, 0xFF24212E.toInt())
                circle(c, 50f, 87f, 1f, 0xFF24212E.toInt())
            }
            LemyOutfit.KARATE -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFFFFFFFF.toInt())
                line(c, "M40,60 L56,80 M60,60 L48,72", 0xFFD9D9E3.toInt(), 1.2f)
                fill(c, "M20,80 H80 V84 H20 Z", 0xFF24212E.toInt())
                line(c, "M47,84 L44,92 M53,84 L56,92", 0xFF24212E.toInt(), 2.4f)
            }
            LemyOutfit.ROYAL_ROBE -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF7B1FA2.toInt())
                fill(c, "M20,60 Q50,70 80,60 V64 Q50,74 20,64 Z", 0xFFFFFFFF.toInt())
                circle(c, 34f, 63f, 0.9f, 0xFF24212E.toInt())
                circle(c, 50f, 68f, 0.9f, 0xFF24212E.toInt())
                circle(c, 66f, 63f, 0.9f, 0xFF24212E.toInt())
                fill(c, "M48,72 H52 V94 H48 Z", 0xFFFFC83D.toInt())
            }
            LemyOutfit.SCRUBS -> {
                fill(c, "M20,56 H80 V94 H20 Z", 0xFF3AA39A.toInt())
                line(c, "M44,60 L50,68 L56,60", 0xFF2B7D76.toInt(), 1.4f)
                both(c, "M56,74 H64 V81 H56 Z", 0xFF34958D.toInt(), 0xFF2B7D76.toInt(), 0.7f)
                line(c, "M58,73 V77", 0xFFFFFFFF.toInt(), 1f)
            }
            else -> {}
        }
        c.restore()
        s.color = outline; s.strokeWidth = 1.6f; s.alpha = 255; s.pathEffect = null; c.drawOval(28f, 58f, 72f, 94f, s)
    }

    /** Capes and spikes behind his body. */
    fun drawBack(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.ANGEL_WINGS -> {
                both(c, "M34,70 C14,60 6,44 10,36 C16,44 22,46 30,48 C22,52 20,56 34,62 Z", 0xFFFFFFFF.toInt(), 0xFFC9C9D6.toInt(), 1f)
                both(c, "M66,70 C86,60 94,44 90,36 C84,44 78,46 70,48 C78,52 80,56 66,62 Z", 0xFFFFFFFF.toInt(), 0xFFC9C9D6.toInt(), 1f)
            }
            LemyOutfit.FAIRY_WINGS -> {
                both(c, "M36,70 C18,50 10,58 14,70 C10,82 22,86 36,76 Z", 0xFFB9E6FF.toInt(), 0xFF6FB8E8.toInt(), 1f)
                both(c, "M64,70 C82,50 90,58 86,70 C90,82 78,86 64,76 Z", 0xFFFFC2E6.toInt(), 0xFFE88CC0.toInt(), 1f)
            }
            LemyOutfit.BAT_WINGS -> {
                both(c, "M34,66 L10,52 L14,60 L6,62 L14,68 L8,74 L20,72 L22,80 L34,72 Z", 0xFF3B2A5C.toInt(), 0xFF201537.toInt(), 1f)
                both(c, "M66,66 L90,52 L86,60 L94,62 L86,68 L92,74 L80,72 L78,80 L66,72 Z", 0xFF3B2A5C.toInt(), 0xFF201537.toInt(), 1f)
            }
            LemyOutfit.DRAGON_WINGS -> {
                both(c, "M34,66 C20,40 8,42 4,50 C12,54 10,62 6,66 C14,66 16,72 12,78 C22,76 28,78 34,74 Z", 0xFF2DB34A.toInt(), 0xFF17702B.toInt(), 1.2f)
                both(c, "M66,66 C80,40 92,42 96,50 C88,54 90,62 94,66 C86,66 84,72 88,78 C78,76 72,78 66,74 Z", 0xFF2DB34A.toInt(), 0xFF17702B.toInt(), 1.2f)
            }
            LemyOutfit.JETPACK -> {
                both(c, "M20,58 H34 V86 H20 Z M66,58 H80 V86 H66 Z", 0xFFA8B0C2.toInt(), 0xFF5C6378.toInt(), 1.2f)
                fill(c, "M22,86 L32,86 L27,98 Z M68,86 L78,86 L73,98 Z", 0xFFFF8A1F.toInt())
                fill(c, "M24,86 L30,86 L27,93 Z M70,86 L76,86 L73,93 Z", 0xFFFFD34D.toInt())
            }
            LemyOutfit.BACKPACK -> {
                both(c, "M68,60 Q82,60 82,72 V86 Q82,90 78,90 H66 Z", 0xFFE5484D.toInt(), 0xFF8E1C22.toInt(), 1.2f)
                line(c, "M70,64 L72,86", 0xFF8E1C22.toInt(), 1f)
            }
            LemyOutfit.SUPERHERO -> {
                both(c, "M30,64 Q20,80 18,96 Q50,100 82,96 Q80,80 70,64 Z", 0xFFE5333B.toInt(), 0xFF8E1C22.toInt(), 1.2f)
            }
            LemyOutfit.DINO -> {
                fill(c, "M70,64 l5,-3 -1,6 5,-1 -3,5 5,1 -4,3 Z", 0xFF3E9A3A.toInt())
            }
            LemyOutfit.ROYAL_ROBE -> {
                both(c, "M28,64 Q16,84 14,98 Q50,102 86,98 Q84,84 72,64 Z", 0xFF7B1FA2.toInt(), 0xFF4A0E63.toInt(), 1.2f)
            }
            else -> {}
        }
    }

    /** Glasses, masks: on the face (older face items are drawn by [drawOnHead]). */
    fun drawFace(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.HEART_GLASSES -> {
                fill(c, "M37,38 c-3,-5 -10,-2 -7,4 l7,6 7,-6 c3,-6 -4,-9 -7,-4z M63,38 c-3,-5 -10,-2 -7,4 l7,6 7,-6 c3,-6 -4,-9 -7,-4z", 0xFFFF3B6B.toInt())
                line(c, "M44,41 Q50,39 56,41 M30,40 L19,37 M70,40 L81,37", 0xFFC01F48.toInt(), 1.4f)
                line(c, "M33,40 l2,2 M59,40 l2,2", 0xFFFFFFFF.toInt(), 1.2f)
            }
            LemyOutfit.STAR_GLASSES -> {
                fill(c, "M37,33 l2.4,5 5.5,0.8 -4,3.9 0.9,5.5 -4.8,-2.6 -4.9,2.6 1,-5.5 -4,-3.9 5.5,-0.8z M63,33 l2.4,5 5.5,0.8 -4,3.9 0.9,5.5 -4.8,-2.6 -4.9,2.6 1,-5.5 -4,-3.9 5.5,-0.8z", 0xFFFFC83D.toInt())
                line(c, "M44,41 Q50,39 56,41 M28,40 L19,37 M72,40 L81,37", 0xFFB07818.toInt(), 1.4f)
            }
            LemyOutfit.MONOCLE -> {
                line(c, "M56,41 a7,7 0 1 0 14,0 a7,7 0 1 0 -14,0", 0xFFC99A3B.toInt(), 1.8f)
                line(c, "M63,48 Q66,58 60,66", 0xFFC99A3B.toInt(), 0.8f)
            }
            LemyOutfit.HERO_MASK -> {
                fill(c, "M26,37 Q38,31 50,37 Q62,31 74,37 Q76,44 70,47 Q62,49 50,43 Q38,49 30,47 Q24,44 26,37 Z", 0xFF2B2F7A.toInt())
                fill(c, "M32,40 a5,4.4 0 1 0 10,0 a5,4.4 0 1 0 -10,0 Z M58,40 a5,4.4 0 1 0 10,0 a5,4.4 0 1 0 -10,0 Z", 0xFFFFFFFF.toInt())
                circle(c, 37f, 40.5f, 2.4f, 0xFF1A0E08.toInt())
                circle(c, 63f, 40.5f, 2.4f, 0xFF1A0E08.toInt())
            }
            LemyOutfit.SNORKEL -> {
                both(c, "M28,34 H72 Q74,34 74,36 V46 Q74,48 72,48 H28 Q26,48 26,46 V36 Q26,34 28,34 Z", 0xFF9FD4FF.toInt(), 0xFF2D7BE0.toInt(), 1.6f)
                line(c, "M74,40 Q82,40 82,30 V14", 0xFFFF8A1F.toInt(), 2.6f)
            }
            else -> drawOnHead(c, o)
        }
    }

    /** Held in his right paw (moves with the arm). */
    fun drawHand(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.DUMBBELL -> {
                line(c, "M62,86 L76,86", 0xFF5C6378.toInt(), 2.2f)
                both(c, "M58,81 H63 V91 H58 Z M75,81 H80 V91 H75 Z", 0xFF3B3F58.toInt(), 0xFF1E2030.toInt(), 0.8f)
            }
            LemyOutfit.BALLOON -> {
                // Floats out to the side so the head doesn't hide it
                line(c, "M69,84 Q82,76 93,61", 0xFF8E8E9E.toInt(), 0.8f)
                both(c, "M93,61 C84,61 83,45 93,41 C103,45 102,61 93,61 Z", 0xFFFF5C8A.toInt(), 0xFFC01F48.toInt(), 1f)
                fill(c, "M89,47 q2,-3 5,-2", 0xFFFFFFFF.toInt())
                fill(c, "M91.5,61 l1.5,2.2 1.5,-2.2 Z", 0xFFC01F48.toInt())
            }
            LemyOutfit.WAND -> {
                line(c, "M68,86 L82,66", 0xFF24212E.toInt(), 2.2f)
                fill(c, "M82,61 l1.6,3.3 3.7,0.5 -2.7,2.6 0.6,3.6 -3.2,-1.7 -3.3,1.7 0.6,-3.6 -2.7,-2.6 3.7,-0.5z", 0xFFFFD34D.toInt())
            }
            LemyOutfit.GUITAR -> {
                both(c, "M54,82 C48,80 48,92 56,92 C60,96 68,94 68,88 C72,86 70,80 64,82 C61,78 56,78 54,82 Z", 0xFFC97B3A.toInt(), 0xFF7A4416.toInt(), 1f)
                circle(c, 59f, 87f, 2.2f, 0xFF3B2212.toInt())
                line(c, "M64,84 L82,70", 0xFF7A4416.toInt(), 2.4f)
                both(c, "M80,66 H85 V71 H80 Z", 0xFF3B2212.toInt(), 0xFF3B2212.toInt(), 0.5f)
            }
            LemyOutfit.TROPHY -> {
                both(c, "M62,70 H76 V76 Q76,84 69,84 Q62,84 62,76 Z", 0xFFFFC83D.toInt(), 0xFFB07818.toInt(), 1f)
                line(c, "M62,72 Q57,72 58,77 Q59,80 62,79 M76,72 Q81,72 80,77 Q79,80 76,79", 0xFFB07818.toInt(), 1.2f)
                both(c, "M66,84 H72 V88 H66 Z M63,88 H75 V91 H63 Z", 0xFFFFC83D.toInt(), 0xFFB07818.toInt(), 0.8f)
            }
            LemyOutfit.SALTIRE_FLAG -> {
                line(c, "M68,90 V58", 0xFF7A4416.toInt(), 1.6f)
                fill(c, "M68,58 H86 V70 H68 Z", 0xFF0065BD.toInt())
                line(c, "M68,58 L86,70 M86,58 L68,70", 0xFFFFFFFF.toInt(), 1.8f)
            }
            LemyOutfit.UMBRELLA -> {
                line(c, "M69,88 Q74,60 80,32 M69,88 q0,3 -3,3", 0xFF3B2212.toInt(), 1.4f)
                both(c, "M58,34 Q80,10 102,34 Q97,30 91,34 Q86,30 80,34 Q74,30 69,34 Q63,30 58,34 Z", 0xFF7A5CFF.toInt(), 0xFF4B33C2.toInt(), 1f)
            }
            LemyOutfit.RACKET -> {
                line(c, "M67,88 L74,76", 0xFF3B2212.toInt(), 2.2f)
                both(c, "M80,60 a9,11 30 1 0 0.1,0 Z", 0xFFFFFFFF.toInt(), 0xFFE5484D.toInt(), 1.8f)
                line(c, "M74,58 L84,74 M70,64 L86,66 M76,56 L80,76", 0xFFC9C9D6.toInt(), 0.6f)
            }
            LemyOutfit.BOUQUET -> {
                both(c, "M62,84 L72,84 L68,94 Z", 0xFF7BD389.toInt(), 0xFF2D7A45.toInt(), 0.8f)
                circle(c, 62f, 79f, 3.4f, 0xFFFF5C8A.toInt())
                circle(c, 68f, 76f, 3.4f, 0xFFFFD34D.toInt())
                circle(c, 74f, 79f, 3.4f, 0xFFB98CFF.toInt())
                circle(c, 65f, 72f, 3.4f, 0xFFFF8FB1.toInt())
                circle(c, 71f, 72f, 3.4f, 0xFFFF5C8A.toInt())
            }
            LemyOutfit.BASKETBALL -> {
                circle(c, 72f, 80f, 7f, 0xFFFF8A1F.toInt(), 0xFFB3570B.toInt())
                line(c, "M65,80 H79 M72,73 V87 M67,75 Q72,80 67,85 M77,75 Q72,80 77,85", 0xFF7A3A06.toInt(), 0.8f)
            }
            else -> {}
        }
    }

    /** Over both feet. */
    fun drawFeet(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.TRAINERS -> {
                both(c, "M30,92 Q30,86 39,86 Q48,86 48,92 Q48,97 39,97 Q30,97 30,92 Z M52,92 Q52,86 61,86 Q70,86 70,92 Q70,97 61,97 Q52,97 52,92 Z", 0xFFFFFFFF.toInt(), 0xFF9AA6C2.toInt(), 1f)
                line(c, "M31,94 H47 M53,94 H69", 0xFFE5484D.toInt(), 2f)
                line(c, "M36,88 L42,90 M58,88 L64,90", 0xFF9AA6C2.toInt(), 0.8f)
            }
            LemyOutfit.WELLIES -> {
                both(c, "M32,84 H46 V93 Q46,97 42,97 H32 Q30,97 30,94 V86 Q30,84 32,84 Z M54,84 H68 V93 Q68,97 64,97 H54 Q52,97 52,94 V86 Q52,84 54,84 Z", 0xFFFFD034.toInt(), 0xFFC99A00.toInt(), 1f)
            }
            LemyOutfit.ROLLER_SKATES -> {
                both(c, "M30,92 Q30,86 39,86 Q48,86 48,92 V94 H30 Z M52,92 Q52,86 61,86 Q70,86 70,92 V94 H52 Z", 0xFFFF5C8A.toInt(), 0xFFC01F48.toInt(), 1f)
                circle(c, 33f, 97f, 2.4f, 0xFF7A5CFF.toInt())
                circle(c, 45f, 97f, 2.4f, 0xFF7A5CFF.toInt())
                circle(c, 55f, 97f, 2.4f, 0xFF7A5CFF.toInt())
                circle(c, 67f, 97f, 2.4f, 0xFF7A5CFF.toInt())
            }
            LemyOutfit.FLIPPERS -> {
                both(c, "M32,90 L24,100 H48 L46,90 Z M54,90 L52,100 H76 L68,90 Z", 0xFF2DB3E8.toInt(), 0xFF1479A3.toInt(), 1f)
            }
            LemyOutfit.SLIPPERS -> {
                both(c, "M30,92 Q30,86 39,86 Q48,86 48,92 Q48,97 39,97 Q30,97 30,92 Z M52,92 Q52,86 61,86 Q70,86 70,92 Q70,97 61,97 Q52,97 52,92 Z", 0xFFFFB8C8.toInt(), 0xFFE88CA0.toInt(), 1f)
                circle(c, 39f, 86f, 3f, 0xFFFFFFFF.toInt())
                circle(c, 61f, 86f, 3f, 0xFFFFFFFF.toInt())
            }
            LemyOutfit.COWBOY_BOOTS -> {
                both(c, "M32,82 H46 V92 L50,96 H30 V84 Q30,82 32,82 Z M54,82 H68 V92 L72,96 H52 V84 Q52,82 54,82 Z", 0xFFA86A33.toInt(), 0xFF6B3F1D.toInt(), 1f)
                line(c, "M34,86 Q39,89 44,86 M56,86 Q61,89 66,86", 0xFFFFC83D.toInt(), 1f)
            }
            else -> {}
        }
    }

    /** Things that sit behind the head (bunny ears). */
    fun drawBehindHead(c: Canvas, o: LemyOutfit) {
        if (o == LemyOutfit.BUNNY) {
            val edge = Color.rgb(216, 210, 232)
            both(c, "M36,22 C28,6 30,-8 36,-8 C42,-8 44,8 42,22 Z", Color.WHITE, edge, 1.2f)
            both(c, "M58,22 C56,8 58,-8 64,-8 C70,-8 72,6 64,22 Z", Color.WHITE, edge, 1.2f)
            fill(c, "M37,19 C33,8 34,-3 36.5,-3 C39,-3 40,8 39.5,19 Z M61,19 C60.5,8 61.5,-3 64,-3 C66.5,-3 67,8 63,19 Z", Color.rgb(255, 184, 200))
        }
    }

    /** Hats, headbands, glasses: on top of the head. */
    fun drawOnHead(c: Canvas, o: LemyOutfit) {
        when (o) {
            LemyOutfit.SANTA -> {
                both(c, "M24,22 C30,6 52,-2 70,6 C78,10 84,18 86,26 L80,24 C76,16 70,12 64,12 C66,18 70,24 76,26", RED, RED_D, 1.4f)
                fill(c, "M24,22 C30,6 52,-2 70,6 C60,8 52,16 76,26 L76,27 C60,24 40,22 24,24 Z", RED)
                both(c, "M20,26 C34,18 66,18 80,26 C82,27 82,31 80,32 C66,25 34,25 20,32 C18,31 18,27 20,26 Z", Color.WHITE, WHITE_EDGE, 1f)
                circle(c, 86f, 27f, 5f, Color.WHITE, WHITE_EDGE)
            }
            LemyOutfit.PARTY -> {
                both(c, "M40,18 L56,-6 L64,19 Z", Color.rgb(122, 92, 255), Color.rgb(75, 51, 194), 1.2f)
                line(c, "M44,12 L60,9 M47,6 L58,4 M42,17 L62,14", Color.rgb(255, 211, 77), 2f)
                circle(c, 56f, -6f, 3.5f, Color.rgb(255, 92, 138))
            }
            LemyOutfit.TAM -> {
                c.save(); c.rotate(-8f, 52f, 17f)
                f.color = Color.rgb(47, 107, 58); f.alpha = 255; c.drawOval(22f, 8f, 82f, 26f, f)
                s.color = Color.rgb(23, 58, 32); s.strokeWidth = 1.2f; s.alpha = 255; c.drawOval(22f, 8f, 82f, 26f, s)
                line(c, "M30,14 L76,20 M34,10 L70,22 M44,9 L62,24", Color.rgb(30, 63, 138), 1.4f, 0.7f)
                line(c, "M24,17 Q52,26 80,17", Color.rgb(200, 52, 59), 2.2f)
                line(c, "M24,22 Q50,28 78,22", Color.rgb(30, 63, 138), 3f)
                circle(c, 52f, 8f, 4.2f, Color.rgb(200, 52, 59))
                c.restore()
            }
            LemyOutfit.HEARTS -> {
                line(c, "M22,26 C30,12 70,12 78,26", Color.rgb(255, 92, 138), 3f)
                val h = "c-4,-6 -11,-1 -6,5 l6,5 6,-5 c5,-6 -2,-11 -6,-5z"
                both(c, "M38,14 $h", Color.rgb(255, 59, 107), Color.rgb(192, 31, 72), 0.8f)
                both(c, "M66,14 $h", Color.rgb(255, 59, 107), Color.rgb(192, 31, 72), 0.8f)
            }
            LemyOutfit.CHEF -> {
                both(c, "M32,22 C24,22 22,10 32,9 C33,2 44,0 48,5 C52,-1 64,0 66,7 C76,6 78,20 68,22 Z", Color.WHITE, Color.rgb(201, 201, 214), 1.2f)
                both(c, "M33,18 H67 Q69,18 69,20 V24 Q69,26 67,26 H33 Q31,26 31,24 V20 Q31,18 33,18 Z", Color.WHITE, Color.rgb(201, 201, 214), 1.2f)
            }
            LemyOutfit.SHAMROCK -> {
                c.save(); c.translate(74f, 18f)
                for ((x, y) in listOf(0f to -4f, -3.6f to 1f, 3.6f to 1f)) circle(c, x, y, 3.4f, Color.rgb(45, 179, 74), Color.rgb(23, 112, 43))
                line(c, "M0,1 Q1,6 3,8", Color.rgb(23, 112, 43), 1.2f)
                c.restore()
            }
            LemyOutfit.BUNNY -> line(c, "M26,24 Q50,12 74,24", Color.rgb(255, 143, 177), 3f)
            LemyOutfit.CRESCENT -> {
                line(c, "M30,26 Q50,16 70,26", Color.rgb(31, 138, 112), 3.4f)
                circle(c, 50f, 17f, 6.5f, Color.rgb(255, 211, 77)); circle(c, 53f, 15.4f, 5.4f, Color.rgb(31, 138, 112))
                fill(c, "M57,13 l0.9,1.8 2,0.3 -1.45,1.4 0.35,2 -1.8,-0.95 -1.8,0.95 0.35,-2 -1.45,-1.4 2,-0.3z", Color.rgb(255, 211, 77))
            }
            LemyOutfit.LANTERN -> {
                // A little red lantern hanging from his ear
                line(c, "M78,14 Q84,16 86,24", Color.rgb(176, 126, 40), 1f)
                f.color = Color.rgb(255, 200, 61); f.alpha = 255; c.drawRoundRect(82.5f, 23f, 89.5f, 25.5f, 1f, 1f, f); c.drawRoundRect(82.5f, 36f, 89.5f, 38.5f, 1f, 1f, f)
                f.color = Color.rgb(215, 38, 61); c.drawOval(80f, 24f, 92f, 38f, f)
                line(c, "M86,24.5 V37.5 M83,26 Q81.5,31 83,36 M89,26 Q90.5,31 89,36", Color.rgb(160, 20, 40), 0.7f)
                line(c, "M86,38.5 V43 M85,43 V46 M87,43 V46", Color.rgb(255, 200, 61), 0.9f)
                f.color = Color.rgb(255, 230, 150); f.alpha = 110; c.drawOval(83f, 27f, 86f, 33f, f)
            }
            LemyOutfit.WITCH -> {
                both(c, "M28,20 L50,-4 L74,20 Z", Color.rgb(59, 42, 92), Color.rgb(32, 21, 55), 1.2f)
                f.color = Color.rgb(59, 42, 92); f.alpha = 255; c.drawOval(21f, 16f, 81f, 26f, f)
                s.color = Color.rgb(32, 21, 55); s.strokeWidth = 1.2f; s.alpha = 255; c.drawOval(21f, 16f, 81f, 26f, s)
                line(c, "M33,18 Q51,22 69,18", Color.rgb(255, 138, 31), 2.6f)
            }
            LemyOutfit.SHADES -> {
                fill(c, "M28,37 H46 Q46,47 38,47 Q29,47 28,37 Z M54,37 H72 Q71,47 62,47 Q54,47 54,37 Z", Color.rgb(27, 27, 43))
                line(c, "M46,38 Q50,36 54,38 M28,37 L19,35 M72,37 L81,35", Color.BLACK, 1.4f)
                line(c, "M31,39 l4,4 M57,39 l4,4", Color.WHITE, 1.2f, 0.6f)
            }
            LemyOutfit.BOBBLE -> {
                both(c, "M22,26 C22,6 78,6 78,26 Z", Color.rgb(61, 123, 224), Color.rgb(34, 72, 154), 1.2f)
                s.color = Color.WHITE; s.strokeWidth = 2f; s.alpha = 215; s.pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f, 2.5f), 0f)
                c.drawPath(p("M30,14 h40 M26,20 h48"), s); s.pathEffect = null
                f.color = Color.rgb(232, 238, 249); f.alpha = 255; c.drawRoundRect(19f, 22f, 81f, 30f, 4f, 4f, f)
                s.color = Color.rgb(185, 197, 222); s.strokeWidth = 1f; s.alpha = 255; c.drawRoundRect(19f, 22f, 81f, 30f, 4f, 4f, s)
                circle(c, 50f, 3f, 6f, Color.rgb(232, 238, 249), Color.rgb(185, 197, 222))
            }
            LemyOutfit.CAP -> {
                both(c, "M22,26 C22,8 78,8 78,26 Z", 0xFFE5484D.toInt(), 0xFF9C1F25.toInt(), 1.2f)
                both(c, "M50,26 C62,24 84,24 92,28 C92,31 84,31 74,30 C66,29 56,29 50,29 Z", 0xFFC2343A.toInt(), 0xFF7E1A1F.toInt(), 1.2f)
                line(c, "M50,9 V26 M36,12 Q38,19 38,26 M64,12 Q62,19 62,26", 0xFF9C1F25.toInt(), 0.9f)
                circle(c, 50f, 9f, 2.2f, 0xFF9C1F25.toInt())
            }
            LemyOutfit.SWEATBAND -> {
                both(c, "M18,30 C30,22 70,22 82,30 L82,36 C70,28 30,28 18,36 Z", 0xFF2DB3E8.toInt(), 0xFF1479A3.toInt(), 1.1f)
                line(c, "M20,31 C32,24 68,24 80,31", 0xFFFFFFFF.toInt(), 1.2f)
            }
            LemyOutfit.HEADPHONES -> {
                line(c, "M17,40 C14,6 86,6 83,40", 0xFF3B3F58.toInt(), 3.4f)
                both(c, "M11,34 Q11,30 15,30 H19 Q21,30 21,33 V47 Q21,50 19,50 H15 Q11,50 11,46 Z", 0xFF7A5CFF.toInt(), 0xFF3B2A8C.toInt(), 1.2f)
                both(c, "M89,34 Q89,30 85,30 H81 Q79,30 79,33 V47 Q79,50 81,50 H85 Q89,50 89,46 Z", 0xFF7A5CFF.toInt(), 0xFF3B2A8C.toInt(), 1.2f)
            }
            LemyOutfit.GLASSES -> {
                line(c, "M30,41 a7,7 0 1 0 14,0 a7,7 0 1 0 -14,0 M56,41 a7,7 0 1 0 14,0 a7,7 0 1 0 -14,0 M44,40 Q50,37 56,40 M30,40 L19,37 M70,40 L81,37", 0xFF2B1A12.toInt(), 1.8f)
            }
            LemyOutfit.FLOWER -> {
                circle(c, 72f, 22f, 3.4f, 0xFFFF8FB1.toInt(), 0xFFD9567E.toInt())
                circle(c, 77f, 19f, 3.4f, 0xFFFF8FB1.toInt(), 0xFFD9567E.toInt())
                circle(c, 78f, 25f, 3.4f, 0xFFFF8FB1.toInt(), 0xFFD9567E.toInt())
                circle(c, 73f, 28f, 3.4f, 0xFFFF8FB1.toInt(), 0xFFD9567E.toInt())
                circle(c, 68f, 25f, 3.4f, 0xFFFF8FB1.toInt(), 0xFFD9567E.toInt())
                circle(c, 73f, 24f, 2.4f, 0xFFFFD34D.toInt())
            }
            LemyOutfit.WIZARD -> {
                both(c, "M26,22 C38,12 44,-2 56,-12 C58,0 66,12 76,22 Z", 0xFF3F3BB5.toInt(), 0xFF211E70.toInt(), 1.2f)
                both(c, "M18,22 Q50,14 84,22 Q84,28 50,28 Q18,28 18,22 Z", 0xFF3F3BB5.toInt(), 0xFF211E70.toInt(), 1.2f)
                fill(c, "M47,6 l1,2 2.2,0.3 -1.6,1.6 0.4,2.2 -2,-1.05 -2,1.05 0.4,-2.2 -1.6,-1.6 2.2,-0.3z M60,14 l0.7,1.4 1.5,0.2 -1.1,1.1 0.3,1.5 -1.4,-0.7 -1.4,0.7 0.3,-1.5 -1.1,-1.1 1.5,-0.2z", 0xFFFFD34D.toInt())
            }
            LemyOutfit.TOP_HAT -> {
                both(c, "M34,20 L36,-6 Q50,-9 64,-6 L66,20 Z", 0xFF24212E.toInt(), 0xFF000000.toInt(), 1.2f)
                fill(c, "M35.2,12 L64.8,12 L65.4,17 L34.6,17 Z", 0xFFC2343A.toInt())
                both(c, "M20,22 Q50,16 80,22 Q80,27 50,27 Q20,27 20,22 Z", 0xFF24212E.toInt(), 0xFF000000.toInt(), 1.2f)
            }
            LemyOutfit.COWBOY -> {
                both(c, "M32,20 C32,4 40,2 50,6 C60,2 68,4 68,20 Z", 0xFFA86A33.toInt(), 0xFF6B3F1D.toInt(), 1.2f)
                line(c, "M33,16 Q50,19 67,16", 0xFF6B3F1D.toInt(), 2f)
                both(c, "M10,20 C18,28 34,26 50,26 C66,26 82,28 90,20 C88,28 70,32 50,32 C30,32 12,28 10,20 Z", 0xFFA86A33.toInt(), 0xFF6B3F1D.toInt(), 1.2f)
            }
            LemyOutfit.PIRATE -> {
                both(c, "M16,26 C22,6 78,6 84,26 C70,20 30,20 16,26 Z", 0xFF24212E.toInt(), 0xFF000000.toInt(), 1.2f)
                fill(c, "M46,12 a4,3.6 0 1 0 8,0 a4,3.6 0 1 0 -8,0 Z M46.5,18 L53.5,15 M46.5,15 L53.5,18", 0xFFFFFFFF.toInt())
                line(c, "M46.5,18 L53.5,15 M46.5,15 L53.5,18", 0xFFFFFFFF.toInt(), 1.2f)
                line(c, "M26,33 L74,49", 0xFF24212E.toInt(), 1.4f)
                fill(c, "M56,37 Q63,35 70,38 Q70,47 63,47 Q56,46 56,37 Z", 0xFF24212E.toInt())
            }
            LemyOutfit.FLOWER_CROWN -> {
                line(c, "M20,28 C30,18 70,18 80,28", 0xFF4CAF50.toInt(), 2.2f)
                circle(c, 24f, 24f, 3.2f, 0xFFFF8FB1.toInt())
                circle(c, 33f, 19f, 3.2f, 0xFFFFD34D.toInt())
                circle(c, 42f, 16.5f, 3.2f, 0xFFB98CFF.toInt())
                circle(c, 50f, 16f, 3.2f, 0xFFFF8FB1.toInt())
                circle(c, 58f, 16.5f, 3.2f, 0xFFFFD34D.toInt())
                circle(c, 67f, 19f, 3.2f, 0xFFB98CFF.toInt())
                circle(c, 76f, 24f, 3.2f, 0xFFFF8FB1.toInt())
                circle(c, 24f, 24f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 33f, 19f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 42f, 16.5f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 50f, 16f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 58f, 16.5f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 67f, 19f, 1.2f, 0xFFFFFFFF.toInt())
                circle(c, 76f, 24f, 1.2f, 0xFFFFFFFF.toInt())
            }
            LemyOutfit.HALO -> {
                line(c, "M30,2 a20,5 0 1 0 40,0 a20,5 0 1 0 -40,0", 0xFFFFD34D.toInt(), 3.2f)
                line(c, "M30,2 a20,5 0 1 0 40,0 a20,5 0 1 0 -40,0", 0xFFFFF2B8.toInt(), 1.2f)
            }
            LemyOutfit.VIKING -> {
                both(c, "M20,26 C20,4 80,4 80,26 Z", 0xFFA8B0C2.toInt(), 0xFF5C6378.toInt(), 1.2f)
                line(c, "M20,24 Q50,18 80,24", 0xFFC99A3B.toInt(), 3f)
                both(c, "M22,18 C12,16 6,6 8,-4 C14,4 20,6 26,10 Z", 0xFFFFF4E0.toInt(), 0xFFB9A98A.toInt(), 1.1f)
                both(c, "M78,18 C88,16 94,6 92,-4 C86,4 80,6 74,10 Z", 0xFFFFF4E0.toInt(), 0xFFB9A98A.toInt(), 1.1f)
                line(c, "M50,9 V24", 0xFF5C6378.toInt(), 1.2f)
            }
            LemyOutfit.TIARA -> {
                both(c, "M30,22 L34,12 L40,18 L50,6 L60,18 L66,12 L70,22 Q50,18 30,22 Z", 0xFFE8EEF9.toInt(), 0xFF9AA6C2.toInt(), 1.1f)
                circle(c, 50f, 13f, 2.6f, 0xFFFF5C8A.toInt(), 0xFFC01F48.toInt())
                circle(c, 37f, 18f, 1.5f, 0xFF4DB6FF.toInt())
                circle(c, 63f, 18f, 1.5f, 0xFF4DB6FF.toInt())
            }
            LemyOutfit.ANTENNAE -> {
                line(c, "M40,16 C38,8 34,2 30,-2 M60,16 C62,8 66,2 70,-2", 0xFF2B1A12.toInt(), 1.6f)
                circle(c, 30f, -2f, 3.6f, 0xFFFFD34D.toInt(), 0xFFB07818.toInt())
                circle(c, 70f, -2f, 3.6f, 0xFFFFD34D.toInt(), 0xFFB07818.toInt())
            }
            LemyOutfit.GRAD -> {
                both(c, "M28,22 Q50,14 72,22 L72,14 Q50,8 28,14 Z", 0xFF24212E.toInt(), 0xFF000000.toInt(), 1f)
                both(c, "M14,12 L50,0 L86,12 L50,24 Z", 0xFF2D2A3A.toInt(), 0xFF000000.toInt(), 1.2f)
                line(c, "M50,12 Q72,14 78,22 V32", 0xFFFFC83D.toInt(), 1.4f)
                circle(c, 78f, 33f, 2.2f, 0xFFFFC83D.toInt())
            }
            LemyOutfit.BOW -> {
                c.save(); c.translate(70f, 20f); c.rotate(18f)
                val pink = Color.rgb(255, 92, 138); val edge = Color.rgb(192, 31, 72)
                both(c, "M0,0 C-5,-7 -12,-6 -12,0 C-12,6 -5,7 0,0 Z", pink, edge, 1f)
                both(c, "M0,0 C5,-7 12,-6 12,0 C12,6 5,7 0,0 Z", pink, edge, 1f)
                circle(c, 0f, 0f, 2.6f, Color.rgb(255, 150, 180), edge)
                line(c, "M-8,-2 Q-6,0 -8,2 M8,-2 Q6,0 8,2", Color.WHITE, 0.8f, 0.6f)
                c.restore()
            }
            LemyOutfit.CROWN -> {
                c.save(); c.rotate(-6f, 50f, 14f)
                both(c, "M33,18 L31,4 L40,11 L50,1 L60,11 L69,4 L67,18 Z", Color.rgb(255, 200, 61), Color.rgb(176, 120, 20), 1.2f)
                line(c, "M33,15 H67", Color.rgb(176, 120, 20), 1f)
                circle(c, 50f, 9f, 2.2f, Color.rgb(229, 51, 59)); circle(c, 40.5f, 12.5f, 1.6f, Color.rgb(77, 182, 255)); circle(c, 59.5f, 12.5f, 1.6f, Color.rgb(77, 182, 255))
                circle(c, 31f, 4f, 1.5f, Color.rgb(255, 230, 150)); circle(c, 50f, 1f, 1.5f, Color.rgb(255, 230, 150)); circle(c, 69f, 4f, 1.5f, Color.rgb(255, 230, 150))
                c.restore()
            }
            else -> {}
        }
    }
}
