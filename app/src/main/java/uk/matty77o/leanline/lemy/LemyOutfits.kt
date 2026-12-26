package uk.matty77o.leanline.lemy

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser
import java.time.LocalDate
import java.time.MonthDay

/** What Lemy's wearing. */
enum class LemyOutfit(val label: String) {
    NONE("No outfit"), SANTA("Santa hat and scarf"), PARTY("Party hat"), TAM("Tartan tam"), HEARTS("Heart headband"),
    CHEF("Chef's hat"), SHAMROCK("Shamrock"), BUNNY("Bunny ears"), CRESCENT("Eid crescent"), LANTERN("Red lantern"),
    WITCH("Halloween hat"), SHADES("Sunglasses"), BOBBLE("Bobble hat"), SALTIRE("Saltire scarf"), BOW("Bow"), CROWN("Crown"),
    CAP("Cap"), SWEATBAND("Sweatband"), HEADPHONES("Headphones"), GLASSES("Glasses"), FLOWER("Flower"), BOWTIE("Bow tie"),
    MEDAL("Gold medal"), WIZARD("Wizard hat"), TOP_HAT("Top hat"), COWBOY("Cowboy hat"), PIRATE("Pirate hat"), FLOWER_CROWN("Flower crown"),
    HALO("Halo"), VIKING("Viking helmet"), TIARA("Tiara"), ANTENNAE("Bee antennae"), GRAD("Graduation cap")
}

/** Picks what Lemy wears: his holiday outfit (by the date and the feast days this phone celebrates), else what you chose. */
object LemySeason {
    @Volatile var enabled = true

    fun outfit(d: LocalDate = LocalDate.now()): LemyItem {
        val look = LemyLook.current
        if (!enabled || !look.seasonal) return look.wear
        return seasonal(d).takeIf { it != LemyOutfit.NONE }?.let { LemyItem(it) } ?: look.wear
    }

    /** The holiday outfit for a date, or NONE. */
    fun seasonal(d: LocalDate = LocalDate.now()): LemyOutfit {
        val on = runCatching { uk.matty77o.leanline.engine.FeastDays.enabled() }.getOrDefault(emptySet())
        val y = d.year
        val md = MonthDay.from(d)
        fun between(a: MonthDay, b: MonthDay) = !md.isBefore(a) && !md.isAfter(b)
        fun near(id: String, before: Int, after: Int) = id in on && runCatching {
            uk.matty77o.leanline.engine.FeastDays.CATALOGUE.first { it.id == id }.dates(y).any { f -> !d.isBefore(f.minusDays(before.toLong())) && !d.isAfter(f.plusDays(after.toLong())) }
        }.getOrDefault(false)
        return when {
            near("eid_fitr", 1, 1) || near("eid_adha", 1, 1) -> LemyOutfit.CRESCENT
            near("lunar_new_year", 2, 3) -> LemyOutfit.LANTERN
            near("pancake", 0, 0) -> LemyOutfit.CHEF
            near("easter", 2, 0) -> LemyOutfit.BUNNY
            near("st_patricks", 2, 0) -> LemyOutfit.SHAMROCK
            near("valentines", 4, 0) -> LemyOutfit.HEARTS
            near("burns", 4, 0) -> LemyOutfit.TAM
            near("st_andrews", 4, 0) -> LemyOutfit.SALTIRE
            ("christmas" in on || "christmas_eve" in on) && between(MonthDay.of(12, 1), MonthDay.of(12, 26)) -> LemyOutfit.SANTA
            ("hogmanay" in on || "new_year" in on) && (between(MonthDay.of(12, 27), MonthDay.of(12, 31)) || between(MonthDay.of(1, 1), MonthDay.of(1, 2))) -> LemyOutfit.PARTY
            between(MonthDay.of(10, 24), MonthDay.of(10, 31)) -> LemyOutfit.WITCH
            else -> LemyOutfit.NONE
        }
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
