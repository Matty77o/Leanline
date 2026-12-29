package uk.matty77o.leanline.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.plus.Plus
import uk.matty77o.leanline.plus.PlusFeature
import uk.matty77o.leanline.plus.Store
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage

fun Context.findActivity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.findActivity(); else -> null }

/** Lemy Plus: what it adds, what's always free, prices from Google Play, restore and access codes. */
@Composable
fun PlusScreen(highlight: PlusFeature? = null) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val active by Plus.active.collectAsState()
    val offers by Store.offers.collectAsState()
    val status by Store.status.collectAsState()
    val play = true
    SubPage("Lemy Plus", { nav.pop() }, if (active && play) "You've got Plus. Thank you!" else "Optional extras. Everything that keeps you safe stays free.") {
        if (!Plus.isGenuine()) item(key = "changed") {
            AppCard(padding = 18.dp) {
                Text("⚠️ This copy of Lemy has been changed", style = MaterialTheme.typography.titleMedium, color = OneUi.Red)
                Text("Plus can't be used in a changed copy. Everything else, including all the safety features, still works. " +
                    "Install Lemy from Google Play or the official GitHub page to use Plus.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        highlight?.takeIf { play && !active }?.let { f -> item(key = "why") {
            AppCard(padding = 18.dp) {
                Text("${f.emoji} ${f.label} is part of Plus", style = MaterialTheme.typography.titleMedium)
                Text(f.blurb, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        } }
        item(key = "features") {
            AppCard(padding = 18.dp) {
                CardTitle("What Plus adds")
                PlusFeature.entries.forEach { f ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.emoji, fontSize = 24.sp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(f.label, style = MaterialTheme.typography.titleSmall, fontWeight = if (f == highlight) FontWeight.Bold else null)
                            Text(f.blurb, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
        }
        if (play && !active) item(key = "buy") {
            AppCard(padding = 18.dp) {
                CardTitle("Get Plus")
                if (offers.isEmpty()) Text(status ?: "Loading prices…", style = MaterialTheme.typography.bodyMedium, color = Muted)
                offers.forEach { o ->
                    uk.matty77o.leanline.ui.PillButton(onClick = { ctx.findActivity()?.let { Store.buy(it, o) } }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("${o.title}: ${o.price}")
                    }
                    Text(o.note, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                }
                if (offers.isNotEmpty()) status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Orange, modifier = Modifier.padding(top = 6.dp)) }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { Store.restore() }, modifier = Modifier.padding(top = 4.dp)) { Text("Restore purchases") }
            }
        }
        if (play && !active) item(key = "code") {
            var code by remember { mutableStateOf("") }
            var msg by remember { mutableStateOf<String?>(null) }
            AppCard(padding = 18.dp) {
                CardTitle("Have an access code?")
                androidx.compose.material3.TextField(code, { code = it; msg = null }, label = { Text("Access code") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { msg = if (Plus.redeem(ctx, code)) null else "That code isn't right. Check it and try again." },
                    enabled = code.isNotBlank(), modifier = Modifier.padding(top = 8.dp)) { Text("Unlock") }
                msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Red) }
            }
        }
        if (play && active) item(key = "manage") {
            AppCard(padding = 18.dp) {
                Text(if (Plus.unlockedByCode()) "Unlocked with an access code on this phone." else "Bought through Google Play.",
                    style = MaterialTheme.typography.bodyMedium)
                if (!Plus.unlockedByCode()) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://play.google.com/store/account/subscriptions?package=${ctx.packageName}&sku=${Plus.SUBSCRIPTION}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, modifier = Modifier.padding(top = 8.dp)) { Text("Manage subscription") }
            }
        }
        item(key = "free") {
            AppCard(padding = 18.dp) {
                CardTitle("Always free")
                Text("Food, drink and weight logging, calorie targets, steps, water, workouts and the exercise lock, every diabetes, hypo, " +
                    "epilepsy and seizure feature, eating-disorder safeguards, Show my GP on your phone, one doctor's report a month, rewards, feast days for your religion and Lemy.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (play) item(key = "privacy") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                uk.matty77o.leanline.ui.MoreText("Adverts are never personalised and never use anything you log. There are none for under-18s or anyone who's told Lemy about eating-disorder history.")
                ctx.findActivity()?.takeIf { Store.privacyOptionsNeeded(it) }?.let { a ->
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { Store.openPrivacyOptions(a) }) { Text("Advert privacy choices") }
                }
            }
        }
    }
}

/** Shows [content] with Plus, otherwise the Plus page for that feature. */
@Composable
fun PlusGate(feature: PlusFeature, content: @Composable () -> Unit) {
    val active by Plus.active.collectAsState()
    if (active) content() else PlusScreen(feature)
}

/** A small "Plus" note for a single locked thing inside a free screen. */
@Composable
fun PlusLocked(feature: PlusFeature, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    AppCard(modifier = modifier, padding = 16.dp, onClick = { nav.push(Route.Plus(feature)) }) {
        Text("${feature.emoji} ${feature.label}: part of Plus", style = MaterialTheme.typography.titleSmall)
        Text(feature.blurb + ". Tap to see Plus.", style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}
