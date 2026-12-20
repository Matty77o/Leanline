package uk.matty77o.leanline.glucose

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import uk.matty77o.leanline.lemy.LemyStage
import uk.matty77o.leanline.lemy.Line
import uk.matty77o.leanline.lemy.Mood

/** Lemy popping out over whatever's on screen (and over the lock screen for lows) to say something about glucose. */
class GlucoseAlertActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context, title: String, text: String, mood: Mood) = Intent(ctx, GlucoseAlertActivity::class.java)
            .putExtra("title", title).putExtra("text", text).putExtra("mood", mood.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        val d = resources.displayMetrics.density
        val root = FrameLayout(this).apply { setOnClickListener { finish() } }
        val stage = LemyStage(this).apply { sticky = true }
        stage.lemy.onHidden = { finish() }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END; isClickable = true }
        col.addView(stage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            setMargins((14 * d).toInt(), 0, (14 * d).toInt(), (14 * d).toInt()) })
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets -> val b = insets.getInsets(WindowInsetsCompat.Type.systemBars()); v.setPadding(0, b.top, 0, b.bottom); insets }
        setContentView(root)
        val mood = runCatching { Mood.valueOf(intent.getStringExtra("mood") ?: "") }.getOrDefault(Mood.WORRIED)
        stage.lemy.mood = mood
        stage.lemy.emerge()
        val text = (intent.getStringExtra("title")?.let { "$it\n" } ?: "") + intent.getStringExtra("text").orEmpty()
        stage.postDelayed({
            stage.say(Line(text, mood), listOf(
                "Got it" to { stage.quiet(); stage.lemy.retreat() },
                "Open Leanline" to { startActivity(Intent(this, uk.matty77o.leanline.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }))
        }, 900)
    }
}
