package uk.matty77o.leanline.lemy

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Things Lemy can do. Each unlocks with something you've done; tap one to watch it. */
enum class LemyTrick(val label: String, val emoji: String, val ms: Long) {
    DANCE("Dance", "💃", 2600), JUGGLE("Juggle", "🤹", 3000), BACKFLIP("Backflip", "🤸", 1400), SKATE("Skateboard", "🛹", 3000),
    YOGA("Yoga", "🧘", 3000), FLEX("Flex", "💪", 2200), MAGIC("Magic trick", "🪄", 2600), MOONWALK("Moonwalk", "🕺", 3000),
    ZOOMIES("Zoomies", "💨", 2400), FIREWORKS("Fireworks", "🎆", 3000), SPIN("Spin", "🌀", 1200), SLEEP("Power nap", "😴", 3200);

    companion object {
        private fun d(n: Int) = Unlock("Log $n days") { it.daysLogged >= n }
        val UNLOCK: Map<LemyTrick, Unlock> = mapOf(
            DANCE to d(1), SPIN to d(2), FLEX to Unlock("Log 3 workouts") { it.workouts >= 3 },
            JUGGLE to d(5), SLEEP to Unlock("Log 3 days in a row") { it.longestStreak >= 3 },
            YOGA to Unlock("Drink 1.5 litres on 5 days") { it.waterDays >= 5 },
            MOONWALK to Unlock("Log 7 days in a row") { it.longestStreak >= 7 },
            BACKFLIP to Unlock("Walk 10,000 steps in a day") { it.bestSteps >= 10_000 },
            ZOOMIES to Unlock("Walk 100,000 steps in total") { it.totalSteps >= 100_000 },
            SKATE to d(14), MAGIC to Unlock("Earn a reward") { it.rewards >= 1 },
            FIREWORKS to Unlock("Log 30 days in a row") { it.longestStreak >= 30 })

        private fun p(ctx: Context) = ctx.getSharedPreferences("lemy_look", Context.MODE_PRIVATE)
        /** Saved when the designer works out your stats, so Lemy can pick one himself when tapped. */
        fun saveOpen(ctx: Context, s: LemyStats) = p(ctx).edit().putStringSet("tricks", entries.filter { UNLOCK[it]?.test?.invoke(s) == true }.map { it.name }.toSet()).apply()
        fun open(ctx: Context): List<LemyTrick> = p(ctx).getStringSet("tricks", setOf(DANCE.name))!!.mapNotNull { n -> entries.firstOrNull { it.name == n } }
    }
}

/** Props for tricks, drawn in Lemy's art space. */
object LemyProps {
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    fun skateboard(c: Canvas, t: Float) {
        f.color = Color.rgb(255, 92, 138); c.drawRoundRect(RectF(22f, 95f, 78f, 100f), 3f, 3f, f)
        f.color = Color.rgb(255, 200, 61); c.drawRect(30f, 96f, 70f, 97.2f, f)
        f.color = Color.rgb(43, 26, 18)
        val spin = t * 30f
        for (x in listOf(30f, 70f)) { c.drawCircle(x, 102.5f, 3f, f) }
        s.color = Color.WHITE; s.strokeWidth = 0.6f
        for (x in listOf(30f, 70f)) c.drawLine(x, 102.5f, x + cos(spin) * 2f, 102.5f + sin(spin) * 2f, s)
    }

    fun juggle(c: Canvas, t: Float) {
        val cols = intArrayOf(Color.rgb(255, 92, 138), Color.rgb(77, 182, 255), Color.rgb(255, 200, 61))
        for (i in 0..2) {
            val k = ((t * 1.4f) + i / 3f) % 1f
            // Ball goes up from one paw and down to the other
            val x = 33f + 34f * k
            val y = 78f - sin(k * PI.toFloat()) * 62f
            f.color = cols[i]; c.drawCircle(x, y, 4f, f)
            f.color = Color.argb(150, 255, 255, 255); c.drawCircle(x - 1.2f, y - 1.2f, 1.2f, f)
        }
    }

    fun magic(c: Canvas, t: Float) {
        // A puff of smoke in the middle of the trick, then stars
        val k = ((t - 0.35f) / 0.3f).coerceIn(0f, 1f)
        if (k in 0.01f..0.99f) {
            f.color = Color.argb(((1f - k) * 220).toInt(), 230, 228, 240)
            for (i in 0 until 8) { val a = i * PI.toFloat() / 4f; c.drawCircle(50f + cos(a) * 20f * k, 60f + sin(a) * 22f * k, 14f * (1f - k * 0.4f), f) }
        }
        if (t > 0.5f) for (i in 0 until 6) {
            val a = i * PI.toFloat() / 3f + t * 4f; val r = 40f + (t - 0.5f) * 30f
            f.color = Color.argb(((1f - t) * 2f * 255).toInt().coerceIn(0, 255), 255, 211, 77)
            c.drawCircle(50f + cos(a) * r, 55f + sin(a) * r * 0.7f, 2.4f, f)
        }
    }
}
