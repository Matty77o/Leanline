package uk.matty77o.leanline

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LeanTheme
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.SkeletonRows
import uk.matty77o.leanline.ui.screens.ActivityScreen
import uk.matty77o.leanline.ui.screens.DashboardScreen
import uk.matty77o.leanline.ui.screens.FoodScreen
import uk.matty77o.leanline.ui.screens.ProfileScreen
import uk.matty77o.leanline.ui.screens.SettingsScreen
import uk.matty77o.leanline.ui.screens.WeightScreen
import uk.matty77o.leanline.update.UpdateInfo
import uk.matty77o.leanline.update.Updater
import java.io.File

class LeanApp : Application()

/** An update APK waiting for the "install unknown apps" permission. */
object PendingInstall { var file: File? = null }

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LeanTheme { Root(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshDate()
        PendingInstall.file?.let { f ->
            if (Updater.canInstall(this)) { PendingInstall.file = null; Updater.install(this, f) }
        }
    }
}

private data class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
private val TABS = listOf(Tab("Today", Icons.Filled.Home), Tab("Food", Icons.Filled.ShoppingCart), Tab("Weight", Icons.Filled.DateRange),
    Tab("Activity", Icons.Filled.PlayArrow), Tab("Settings", Icons.Filled.Settings))

@Composable
private fun Root(vm: AppViewModel) {
    val loaded by vm.profileLoaded.collectAsState()
    val profile by vm.profile.collectAsState()
    val dash by vm.dashboard.collectAsState()
    val msg by vm.message.collectAsState()
    val update by vm.update.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(msg) { msg?.let { snack.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(Unit) { vm.checkUpdate(false) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val p = profile
        if (!loaded) {
            // waiting for the database
        } else if (p == null) {
            Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
                Box(Modifier.padding(pad)) { ProfileScreen(null) { np, first -> vm.saveProfile(np, first) } }
            }
        } else Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TABS.forEachIndexed { i, t ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(t.icon, null) }, label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer))
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val m = dash
                if (m == null && tab != 1 && tab != 4) OCard { SkeletonRows(6) }
                else when (tab) {
                    0 -> DashboardScreen(m!!, vm.cardOrder.collectAsState().value, vm.hiddenCards.collectAsState().value, vm)
                    1 -> FoodScreen(vm)
                    2 -> WeightScreen(vm, m!!)
                    3 -> ActivityScreen(vm, m!!)
                    4 -> SettingsScreen(vm, p)
                }
            }
        }
        update?.let { UpdatePrompt(it) { vm.update.value = null } }
    }
}

@Composable
private fun UpdatePrompt(info: UpdateInfo, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val skips = remember(info.build) { Updater.skips(ctx, info.build) }
    val required = skips >= Updater.MAX_SKIPS
    var progress by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!required && !busy) onClose() },
        title = { Text(if (required) "Update required" else "Update available") },
        text = {
            Column {
                Text("${info.name} is ready" + (if (info.sizeBytes > 0) " (${String.format(java.util.Locale.UK, "%.1f", info.sizeBytes / 1048576.0)} MB)" else "") + ". " +
                    (if (required) "You've skipped it ${Updater.MAX_SKIPS} times, so it needs installing now. " else "") +
                    "Android will ask you to confirm. All your data is kept.")
                progress?.let {
                    LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(8.dp))
                    Text("Downloading… $it %", style = MaterialTheme.typography.bodySmall)
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true; progress = 0; status = null
                scope.launch {
                    try {
                        val f = Updater.download(ctx, info) { progress = it }
                        if (Updater.canInstall(ctx)) { Updater.install(ctx, f); status = "Confirm the install on the next screen." }
                        else {
                            PendingInstall.file = f
                            status = "Turn on \"Allow from this source\" for Leanline, then come back. The install starts by itself."
                            Updater.openInstallPermission(ctx)
                        }
                    } catch (e: Exception) { status = "Couldn't download: ${e.message}. Check your connection and try again." }
                    busy = false
                }
            }) { Text(if (status != null && !busy) "Try again" else "Update now") }
        },
        dismissButton = if (required) null else ({
            TextButton(enabled = !busy, onClick = { Updater.skip(ctx, info.build); onClose() }) {
                Text("Skip (${Updater.MAX_SKIPS - skips} left)")
            }
        })
    )
}
