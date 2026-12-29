package uk.matty77o.leanline.lemy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import uk.matty77o.leanline.ui.LeanTheme
import uk.matty77o.leanline.ui.Immersive
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi

/**
 * Shown full screen when a blocked workout app is opened during the 48 hours after a seizure: Lemy explains why, and
 * the only ways on are the home screen or Lemy. Back goes home, not into the blocked app.
 */
class SeizureBlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = intent.getStringExtra(EXTRA_APP) ?: "That app"
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goHome() })
        val now = System.currentTimeMillis()
        val seizure = SeizureSafetyPrefs.restrictionEndMs(this) > now
        // Why it's blocked: a seizure first, then a feast day, then a break; otherwise it's low sugar.
        val feast = if (!seizure && SeizureSafetyPrefs.feastNow(now)) uk.matty77o.leanline.engine.FeastDays.on(uk.matty77o.leanline.data.Dates.today()) else null
        val onBreak = !seizure && feast == null && uk.matty77o.leanline.data.BreakPrefs.active(this, now)
        val dayOffEnd = java.time.Instant.ofEpochMilli(if (feast != null) SeizureSafetyPrefs.feastEndMs(now) else uk.matty77o.leanline.data.BreakPrefs.endMs(this))
            .atZone(uk.matty77o.leanline.data.Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'at' HH:mm", java.util.Locale.UK))
        val end = java.time.Instant.ofEpochMilli(SeizureSafetyPrefs.restrictionEndMs(this)).atZone(uk.matty77o.leanline.data.Dates.zone)
            .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'at' HH:mm", java.util.Locale.UK))
        setContent {
            LeanTheme {
                uk.matty77o.leanline.ui.ImmersiveBackdrop(if (feast != null) Immersive.Mood.WIN else Immersive.Mood.CALM) {
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        uk.matty77o.leanline.ui.LemyHalo(if (feast != null || onBreak) uk.matty77o.leanline.lemy.Mood.HAPPY else uk.matty77o.leanline.lemy.Mood.WORRIED, 168.dp, androidx.compose.ui.graphics.Color(0xFF6FA8FF))
                        Spacer(Modifier.height(18.dp))
                        Text("$app is paused", style = MaterialTheme.typography.headlineLarge, color = Immersive.Text, textAlign = TextAlign.Center)
                        Text(if (seizure) "Until $end" else if (feast != null || onBreak) "Until $dayOffEnd" else "Until your sugar's back up", style = MaterialTheme.typography.titleMedium, color = Immersive.Accent,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(20.dp))
                        uk.matty77o.leanline.ui.GlassPanel {
                            Text(if (seizure) "You've had a seizure, so workouts and exercise apps are off while you rest and recover."
                                else if (feast != null) "It's ${feast.name}: a whole day off. Workouts and exercise apps are off until the holidays are over."
                                else if (onBreak) "You're on a break: workouts and exercise apps are off until it ends."
                                else "Your sugar is low, so workouts and exercise apps are off until it's back up and has stayed up for 30 minutes.",
                                style = MaterialTheme.typography.bodyLarge, color = Immersive.Text)
                            Text(if (seizure) "Eat, drink and keep an eye on your sugars. Logging is optional. If you're unsure when it's safe to exercise again, check with your doctor or epilepsy nurse."
                                else if (feast != null) "Enjoy it. Everything picks back up once the holidays are over."
                                else if (onBreak) "Enjoy the rest. You can end the break early from Today in Lemy."
                                else "Treat the low the way your diabetes team has told you, then rest. You can turn the hypo lock off in your glucose settings.",
                                style = MaterialTheme.typography.bodyMedium, color = Immersive.Sub, modifier = Modifier.padding(top = 10.dp))
                            if (seizure) Text("Call 999 if a seizure lasts 5 minutes or more, they keep coming, or there's a serious injury or trouble breathing.",
                                style = MaterialTheme.typography.bodySmall, color = Immersive.Danger, modifier = Modifier.padding(top = 10.dp))
                        }
                        Spacer(Modifier.height(24.dp))
                        uk.matty77o.leanline.ui.PillButton(onClick = { goHome() }, modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Immersive.Text, contentColor = androidx.compose.ui.graphics.Color(0xFF0A1024))) {
                            Text("Go to home screen", style = MaterialTheme.typography.titleMedium) }
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                            startActivity(Intent(this@SeizureBlockActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
                        }, modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Immersive.Sub.copy(alpha = 0.5f))) { Text("Open Lemy", color = Immersive.Text, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object { const val EXTRA_APP = "app" }
}
