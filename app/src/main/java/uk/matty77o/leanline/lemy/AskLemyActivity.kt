package uk.matty77o.leanline.lemy

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.GlucoseWatch
import uk.matty77o.leanline.setup.AppSetup
import uk.matty77o.leanline.ui.AppViewModel

/**
 * Lemy comes out of his cave over whatever app you're in. You tell him what you fancy; he checks what you've got in,
 * suggests a lighter swap, says what that food has done to your sugar before (if your CGM has seen it), then heads home.
 */
class AskLemyActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private lateinit var stage: LemyStage
    private var leaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = FrameLayout(this).apply { setOnClickListener { goHome() } }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; isClickable = true }
        stage = LemyStage(this).apply { sticky = true }
        stage.lemy.onHidden = { if (leaving) finish() }

        val input = EditText(this).apply {
            hint = "What do you fancy?"
            setHintTextColor(Color.rgb(120, 110, 105)); setTextColor(Color.rgb(35, 30, 28))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = GradientDrawable().apply { cornerRadius = 28 * d; setColor(Color.WHITE) }
        }
        val send = TextView(this).apply {
            text = "Ask"; setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); gravity = Gravity.CENTER
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = GradientDrawable().apply { cornerRadius = 28 * d; setColor(Color.rgb(205, 120, 30)) }
        }
        val bye = TextView(this).apply {
            text = "Back to the cave"; setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { goHome() }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(send, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        }
        // Photo logging: snap a meal (saved as a recipe once you've checked it) or a menu (lightest options first).
        fun chip(label: String, onTap: () -> Unit) = TextView(this).apply {
            text = label; setTextColor(Color.rgb(35, 30, 28)); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10)); setOnClickListener { onTap() }
            maxLines = 1; isSingleLine = true
            background = GradientDrawable().apply { cornerRadius = 24 * d; setColor(Color.rgb(255, 243, 224)) }
        }
        val photos = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            addView(chip("📷 Snap a meal") { uk.matty77o.leanline.ui.screens.PhotoMealActivity.start(this@AskLemyActivity, menu = false); finish() })
            addView(chip("📋 Snap a menu") { uk.matty77o.leanline.ui.screens.PhotoMealActivity.start(this@AskLemyActivity, menu = true); finish() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        }
        // Takeaway gets its own row so the chips never squash and wrap on narrower screens.
        val photos2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            addView(chip("🧾 Takeaway order") { uk.matty77o.leanline.ui.screens.PhotoMealActivity.takeaway(this@AskLemyActivity); finish() })
        }
        column.addView(stage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(photos, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); gravity = Gravity.END })
        column.addView(photos2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); gravity = Gravity.END })
        column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        column.addView(bye, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.END })
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
            .apply { setMargins(dp(14), 0, dp(14), dp(14)) })
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, b.top, 0, b.bottom); insets
        }
        setContentView(root)

        fun ask() {
            val text = input.text.toString().trim()
            if (text.isEmpty()) return
            input.setText("")
            lifecycleScope.launch {
                // A question about your day ("how many steps today?") gets an answer from your records, not a food swap.
                if (LemyChat.isQuestion(text)) {
                    val answer = runCatching { vm.assistantReply(text) }.getOrDefault("I couldn't work that out just now. Try again in a moment.")
                    stage.say(CalorieQuiet.filter(this@AskLemyActivity, Line(answer, Mood.HAPPY))); return@launch
                }
                val relevant = runCatching { LeanDb.get(this@AskLemyActivity).dao().profileNow()?.glucoseRelevant() }.getOrNull() == true
                val g = if (relevant) glucose() else null
                val found = runCatching { vm.findSnack(text) }.getOrNull()
                val rise = if (!relevant) null else found?.let { (s, id) -> runCatching { vm.foodGlucose(id, s.name.substringBefore(" (typical"))?.avgRise }.getOrNull() }
                val line = LemyChat.reply(text, found?.first, vm.snacksInStockNow(), g, AppSetup.hypoPlan(this@AskLemyActivity), rise)
                stage.say(CalorieQuiet.filter(this@AskLemyActivity, line))
                if (line.mood == Mood.PROUD && Regex("(?i)cave|ta-ra").containsMatchIn(line.text)) stage.postDelayed({ goHome() }, 2500)
            }
        }
        send.setOnClickListener { ask() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { ask(); true } else false }

        stage.lemy.emerge()
        lifecycleScope.launch { stage.postDelayed({ lifecycleScope.launch { val rel = runCatching { LeanDb.get(this@AskLemyActivity).dao().profileNow()?.glucoseRelevant() }.getOrNull() == true
                stage.say(LemyChat.opening(if (rel) glucose() else null, if (rel) AppSetup.hypoPlan(this@AskLemyActivity) else null)) } }, 900) }
    }

    private suspend fun glucose(): LemyChat.Glucose? {
        val now = System.currentTimeMillis()
        val rs = runCatching { LeanDb.get(this).dao().glucoseSince(now - 40 * 60_000L) }.getOrDefault(emptyList())
        val last = rs.maxByOrNull { it.epochMs } ?: return null
        return LemyChat.Glucose(last.mmol, GlucoseWatch.trend(rs.map { it.epochMs to it.mmol }), (now - last.epochMs) / 60_000L)
    }

    private fun goHome() {
        if (leaving) return
        leaving = true
        stage.quiet()
        stage.lemy.retreat()
        stage.postDelayed({ if (!isFinishing) finish() }, 2500)   // in case the animation's callback doesn't come
    }

    @Deprecated("Back sends Lemy home first")
    override fun onBackPressed() { goHome() }
    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out) }
}
