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
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi

/**
 * Shown full screen when a blocked workout app is opened during the 48 hours after a seizure: Lemy explains why, and
 * the only ways on are the home screen or Leanline. Back goes home, not into the blocked app.
 */
class SeizureBlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = intent.getStringExtra(EXTRA_APP) ?: "That app"
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goHome() })
        val seizure = SeizureSafetyPrefs.isRestricted(this)
        val end = java.time.Instant.ofEpochMilli(SeizureSafetyPrefs.restrictionEndMs(this)).atZone(uk.matty77o.leanline.data.Dates.zone)
            .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'at' HH:mm", java.util.Locale.UK))
        setContent {
            LeanTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    androidx.compose.ui.viewinterop.AndroidView(factory = { c -> LemyView(c).apply { cave = false; mood = uk.matty77o.leanline.lemy.Mood.WORRIED; showInstantly() } },
                        modifier = Modifier.size(150.dp))
                    Spacer(Modifier.height(18.dp))
                    Text("$app is paused", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(if (seizure) "You've had a seizure, so workouts and exercise apps are off until $end while you rest and recover."
                        else "Your sugar is low, so workouts and exercise apps are off until it's back up and has stayed up for 30 minutes.",
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(if (seizure) "Eat, drink and keep an eye on your sugars. Logging is optional. If you're unsure when it's safe to exercise again, check with your doctor or epilepsy nurse."
                        else "Treat the low the way your diabetes team has told you, then rest. You can turn the hypo lock off in your glucose settings.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    if (seizure) Text("Call 999 if a seizure lasts 5 minutes or more, they keep coming, or there's a serious injury or trouble breathing.",
                        style = MaterialTheme.typography.bodySmall, color = OneUi.Red, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { goHome() }, modifier = Modifier.fillMaxWidth()) { Text("Go to home screen") }
                    OutlinedButton(onClick = {
                        startActivity(Intent(this@SeizureBlockActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
                    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Open Leanline") }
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
