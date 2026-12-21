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
        grid = GridLayout(this).apply { columnCount = 3; setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply { cornerRadius = 26 * d; setColor(Color.WHITE) } }
        MoodCoach.Mood.entries.forEach { m ->
            grid.addView(TextView(this).apply {
                text = "${m.emoji}\n${m.label}"; gravity = Gravity.CENTER; setTextColor(Color.rgb(35, 30, 28))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener { picked(m) }
            }, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0 })
        }
        val later = TextView(this).apply {
            text = "Not now"; setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { goHome() }
        }
        column.addView(stage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        column.addView(later, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.END })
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
            val assessed = if (exercisePaused) null else MoodCoach.assess(m, slot, (System.currentTimeMillis() / 60_000L % 2).toInt())
            val text = assessed?.first ?: MoodCoach.assessDuringExercisePause(m)
            val move = assessed?.second
            val id = dao.insertMood(MoodEntity(epochMs = System.currentTimeMillis(), slot = slot.name, mood = m.name,
                suggestion = move?.text ?: "Non-exercise wellbeing suggestion during post-seizure safety pause", promised = false))
            val face = when (m) { MoodCoach.Mood.GREAT, MoodCoach.Mood.GOOD -> Mood.HAPPY; MoodCoach.Mood.LOW, MoodCoach.Mood.TIRED -> Mood.SAD
                MoodCoach.Mood.STRESSED, MoodCoach.Mood.ANXIOUS -> Mood.WORRIED; MoodCoach.Mood.ANGRY -> Mood.SURPRISED; else -> Mood.CHEEKY }
            val note = MoodCoach.supportNote(recentLow)?.let { " $it" } ?: ""
            if (exercisePaused) stage.say(Line(text + note, face), listOf("Got it" to { goHome() }))
            else stage.say(Line(text + note, face), listOf(
                "I'll do it" to { promise(id, move!!) },
                "Not today" to { declined(id) }))
        }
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
