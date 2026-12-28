package uk.matty77o.leanline.mood

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.MoodEntity
import uk.matty77o.leanline.engine.MoodCoach
import uk.matty77o.leanline.lemy.LemyStage
import uk.matty77o.leanline.lemy.Line
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.move.MoveReminder

/** Lemy pops out and asks how you feel, suggests some movement, and checks later that it happened. */
class MoodActivity : ComponentActivity() {
    private lateinit var stage: LemyStage
    private lateinit var grid: GridLayout
    private var leaving = false
    private var pendingPromise: (() -> Unit)? = null
    private val locationAsk = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { pendingPromise?.invoke(); pendingPromise = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; isClickable = true }
        stage = LemyStage(this).apply { sticky = true }
        stage.lemy.onHidden = { if (leaving) finish() }
        // A proper card that follows light/dark mode, with a soft tinted tile for each mood.
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val cardBg = if (night) Color.rgb(32, 34, 44) else Color.rgb(250, 250, 252)
        val ink = if (night) Color.rgb(236, 237, 243) else Color.rgb(23, 25, 43)
        fun tint(m: MoodCoach.Mood) = when (m) {
            MoodCoach.Mood.GREAT, MoodCoach.Mood.GOOD -> if (night) Color.rgb(28, 64, 48) else Color.rgb(222, 245, 232)
            MoodCoach.Mood.OKAY, MoodCoach.Mood.BORED -> if (night) Color.rgb(44, 48, 64) else Color.rgb(234, 237, 245)
            MoodCoach.Mood.TIRED, MoodCoach.Mood.LOW -> if (night) Color.rgb(36, 46, 74) else Color.rgb(226, 233, 250)
            else -> if (night) Color.rgb(72, 50, 26) else Color.rgb(253, 238, 214)
        }
        grid = GridLayout(this).apply {
            columnCount = 3; setPadding(dp(10), dp(12), dp(10), dp(12))
            background = GradientDrawable().apply { cornerRadius = 28 * d; setColor(cardBg) }
            elevation = 10 * d
        }
        MoodCoach.Mood.entries.forEach { m ->
            grid.addView(TextView(this).apply {
                text = android.text.SpannableStringBuilder().apply {
                    append(m.emoji, android.text.style.RelativeSizeSpan(1.7f), 0); append("\n")
                    append(m.label)
                }
                gravity = Gravity.CENTER; setTextColor(ink); setLineSpacing(dp(2).toFloat(), 1f)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(dp(4), dp(12), dp(4), dp(12))
                background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Color.argb(40, 128, 128, 128)),
                    GradientDrawable().apply { cornerRadius = 20 * d; setColor(tint(m)) }, null)
                contentDescription = m.label
                setOnClickListener { picked(m) }
            }, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0; setMargins(dp(4), dp(4), dp(4), dp(4))
            })
        }
        val later = TextView(this).apply {
            text = "Not now"; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = GradientDrawable().apply { cornerRadius = 50 * d; setColor(cardBg) }
            setPadding(dp(16), dp(8), dp(16), dp(8)); setOnClickListener { goHome() }
        }
        column.addView(stage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        column.addView(later, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.END; topMargin = dp(8) })
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(dp(14), 0, dp(14), dp(14)) })
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets -> val b = insets.getInsets(WindowInsetsCompat.Type.systemBars()); v.setPadding(0, b.top, 0, b.bottom); insets }
        setContentView(root)
        stage.lemy.emerge()
        val slot = MoodCoach.slotFor(Dates.nowMinute())
        stage.postDelayed({ stage.say(Line("Hey! How are you feeling this ${slot.label.lowercase()}?", Mood.HAPPY)) }, 900)
    }

    private fun picked(m: MoodCoach.Mood) {
        grid.visibility = android.view.View.GONE
        val slot = MoodCoach.slotFor(Dates.nowMinute())
        lifecycleScope.launch {
            val dao = LeanDb.get(this@MoodActivity).dao()
            val recentLow = dao.moodsSince(System.currentTimeMillis() - 14 * 86_400_000L).count { it.mood in setOf("LOW", "ANXIOUS", "STRESSED") } +
                if (m in setOf(MoodCoach.Mood.LOW, MoodCoach.Mood.ANXIOUS, MoodCoach.Mood.STRESSED)) 1 else 0
            val exercisePaused = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(this@MoodActivity)
            val face = when (m) { MoodCoach.Mood.GREAT, MoodCoach.Mood.GOOD -> Mood.HAPPY; MoodCoach.Mood.LOW, MoodCoach.Mood.TIRED -> Mood.SAD
                MoodCoach.Mood.STRESSED, MoodCoach.Mood.ANXIOUS -> Mood.WORRIED; MoodCoach.Mood.ANGRY -> Mood.SURPRISED; else -> Mood.CHEEKY }
            val note = MoodCoach.supportNote(recentLow)?.let { " $it" } ?: ""
            if (exercisePaused) {
                val text = MoodCoach.assessDuringExercisePause(m)
                dao.insertMood(MoodEntity(epochMs = System.currentTimeMillis(), slot = slot.name, mood = m.name,
                    suggestion = "Non-exercise wellbeing suggestion during post-seizure safety pause", promised = false))
                stage.say(Line(text + note, face), listOf("Got it" to { goHome() }))
                return@launch
            }
            // Mix it up: a practical tip or some movement, never exercise twice in a row.
            val last = dao.moodsSince(System.currentTimeMillis() - 24 * 3_600_000L).maxByOrNull { it.epochMs }
            val lastWasMove = last != null && !last.suggestion.startsWith("Tip: ") && !last.suggestion.startsWith("Non-exercise")
            gentle = uk.matty77o.leanline.engine.Safeguards.on(this@MoodActivity)
            val plan = MoodCoach.plan(m, slot, (System.currentTimeMillis() / 60_000L).toInt(), lastWasMove, gentle)
            val id = dao.insertMood(MoodEntity(epochMs = System.currentTimeMillis(), slot = slot.name, mood = m.name,
                suggestion = if (plan.leadWithMove) plan.move.text else "Tip: ${plan.tip}", promised = false))
            if (plan.leadWithMove) offerMove(id, plan, face, note) else offerTip(id, plan, face, note)
        }
    }

    private var gentle = false
    private fun offerTip(id: Long, plan: MoodCoach.Plan, face: Mood, note: String) {
        if (gentle) { stage.say(Line(plan.tipText + note, face), listOf("Thanks, Lemy" to { goHome() })); return }
        stage.say(Line(plan.tipText + note, face), listOf(
            "Thanks, I'll try it" to { goHome() },
            "I'd rather move" to { switchTo(id, plan.move.text); offerMove(id, plan.copy(moveText = MoodCoach.askFor(plan.move)), face, "") }))
    }

    private fun offerMove(id: Long, plan: MoodCoach.Plan, face: Mood, note: String) {
        stage.say(Line(plan.moveText + note, face), listOf(
            "I'll do it" to { promise(id, plan.move) },
            "Just a tip" to { switchTo(id, "Tip: ${plan.tip}"); stage.say(Line("No problem. Here's an idea: ${plan.tip}", face), listOf("Thanks, Lemy" to { goHome() })) },
            "Not today" to { declined(id) }))
    }

    private fun switchTo(id: Long, suggestion: String) {
        lifecycleScope.launch { val dao = LeanDb.get(this@MoodActivity).dao(); dao.mood(id)?.let { dao.updateMood(it.copy(suggestion = suggestion)) } }
    }

    private fun promise(id: Long, move: MoodCoach.Move) {
        val go = {
            lifecycleScope.launch {
                val dao = LeanDb.get(this@MoodActivity).dao()
                dao.mood(id)?.let { dao.updateMood(it.copy(promised = true)) }
                val steps = MoveReminder.readSteps(this@MoodActivity)
                MoodCheck.promise(this@MoodActivity, id, move, steps)
                stage.say(Line(if (move.outside) "Brilliant. I'm tracking your walk with GPS now, so I'll know you're really outside. Back in ${move.minutes + 20} minutes to check!"
                    else "Brilliant. I'm counting your steps. I'll check in about ${move.minutes + 20} minutes!", Mood.PROUD))
                stage.postDelayed({ goHome() }, 3500)
            }
            Unit
        }
        val need = buildList {
            if (move.outside && ContextCompat.checkSelfPermission(this@MoodActivity, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION) }
            if (android.os.Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(this@MoodActivity, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED)
                add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (need.isEmpty()) go() else { pendingPromise = { go() }; locationAsk.launch(need.toTypedArray()) }
    }

    private fun declined(id: Long) {
        lifecycleScope.launch {
            val dao = LeanDb.get(this@MoodActivity).dao()
            dao.mood(id)?.let { dao.updateMood(it.copy(promised = false, done = false, checkedMs = System.currentTimeMillis())) }
            stage.say(Line(MoodCoach.GIVE_UP, Mood.SAD))
            stage.postDelayed({ goHome() }, 6000)
        }
    }

    private fun goHome() {
        if (leaving) return
        leaving = true; stage.quiet(); stage.lemy.retreat()
        stage.postDelayed({ if (!isFinishing) finish() }, 2500)
    }

    @Deprecated("Back sends Lemy home")
    override fun onBackPressed() { goHome() }
}
