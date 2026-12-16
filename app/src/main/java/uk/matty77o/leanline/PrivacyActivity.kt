package uk.matty77o.leanline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.ui.LeanTheme

/** Shown by Health Connect when you ask why Leanline wants access. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LeanTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                        Text("Leanline and your health data", style = MaterialTheme.typography.headlineMedium)
                        listOf(
                            "Leanline reads steps, distance, workouts, active and total calories, weight, body fat, sleep, water and heart rate from Health Connect.",
                            "It uses them only to estimate the energy you use, set your daily calorie budget and explain your weight changes.",
                            "Everything stays on this phone in Leanline's own database. Nothing is uploaded, sold or shared, and nothing is written back to Health Connect.",
                            "You can remove access at any time in Health Connect, and delete all Leanline data in Me → Backup and data."
                        ).forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp)) }
                    }
                }
            }
        }
    }
}
