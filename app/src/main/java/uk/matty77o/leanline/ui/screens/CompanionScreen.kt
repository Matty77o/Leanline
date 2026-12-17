package uk.matty77o.leanline.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.app.AppOpsManager
import android.content.Context
import android.content.ComponentName
import android.provider.Settings.Secure
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.Dates
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.R
import uk.matty77o.leanline.companion.LeanCompanion
import uk.matty77o.leanline.companion.CompanionState
import uk.matty77o.leanline.companion.LeanScreenReaderService
import uk.matty77o.leanline.companion.ScanSnapshot
import uk.matty77o.leanline.companion.TakeawayNutrition
import uk.matty77o.leanline.companion.TakeawayDishMatch
import uk.matty77o.leanline.companion.RestaurantNutritionSources
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.SubPage

@Composable
fun CompanionScreen() {
    val context = LocalContext.current
    val nav = LocalNav.current
    var state by remember { mutableStateOf(LeanCompanion.checkIn(context)) }
    val today = Dates.today()
    val dao = remember { LeanDb.get(context).dao() }
    val waterLogs by dao.waterFor(today).collectAsState(initial = emptyList())
    val foodLogs by dao.logsFor(today).collectAsState(initial = emptyList())
    val exerciseLogs by dao.exercisesFor(today).collectAsState(initial = emptyList())
    var overlay by remember { mutableStateOf(Settings.canDrawOverlays(context) && hasLeanUsageAccess(context) && state.overlayEnabled) }
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val granted = Settings.canDrawOverlays(context) && hasLeanUsageAccess(context)
        overlay = granted
        LeanCompanion.setOverlay(context, granted)
        if (granted) context.startService(Intent(context, uk.matty77o.leanline.companion.LeanCompanionOverlayService::class.java))
        else context.stopService(Intent(context, uk.matty77o.leanline.companion.LeanCompanionOverlayService::class.java))
        state = LeanCompanion.state(context)
    }
    val usagePermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (hasLeanUsageAccess(context)) {
            if (Settings.canDrawOverlays(context)) {
                overlay = true
                LeanCompanion.setOverlay(context, true)
                context.startService(Intent(context, uk.matty77o.leanline.companion.LeanCompanionOverlayService::class.java))
            } else {
                overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
            }
        }
        state = LeanCompanion.state(context)
    }
    var popups by remember { mutableStateOf(state.popupsEnabled) }
    var screenReaderEnabled by remember { mutableStateOf(isLeanScreenReaderEnabled(context)) }
    val scanSnapshot by LeanScreenReaderService.scanResults.collectAsState(initial = LeanScreenReaderService.lastScan)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                screenReaderEnabled = isLeanScreenReaderEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val accessibilitySettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        screenReaderEnabled = isLeanScreenReaderEnabled(context)
    }
    val bob by rememberInfiniteTransition(label = "lean_bob").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lean_float"
    )
    data class Quest(val id: String, val title: String, val description: String, val points: Int)
    val quests = listOf(
        Quest("water", "Water break", "Log a glass of water and keep your hydration ticking.", 20),
        Quest("food", "Food detective", "Log one meal with its calories and carbohydrates.", 25),
        Quest("move", "Paws in motion", "Record a walk or some activity today.", 25)
    )

    SubPage("Meet Lean", { nav.pop() }, "Your little weight-loss sidekick") {
        item {
            Card(
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFF164F48), Color(0xFF237D67), Color(0xFFB8D96A))))) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("HEY, I'M LEAN!", color = Color.White.copy(alpha = .78f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("Your pocket-sized partner in progress.", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            }
                            Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .18f)).padding(10.dp)) {
                                Text("LV ${state.level}", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Image(
                            painterResource(R.drawable.lean_mascot),
                            contentDescription = "Lean the Leopard waving",
                            modifier = Modifier.size(230.dp).scale(0.98f + bob * .025f)
                        )
                        Text("“Small steps, big roars. We've got this!”", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, null, tint = Color(0xFFFFB547))
                        Text("  Level ${state.level} explorer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${state.xp} XP", color = Muted, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth(state.levelProgress / 250f).height(12.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFF67C9A5), Color(0xFFB6D85F)))))
                    }
                    Text("${250 - state.levelProgress} XP to level ${state.level + 1}", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("🔥 ${state.streak}", style = MaterialTheme.typography.titleLarge); Text("day streak", color = Muted, style = MaterialTheme.typography.labelSmall) }
                        Column { Text("🏆 ${state.xp / 100}", style = MaterialTheme.typography.titleLarge); Text("milestones", color = Muted, style = MaterialTheme.typography.labelSmall) }
                        Column { Text("🐾 ${state.level}", style = MaterialTheme.typography.titleLarge); Text("level", color = Muted, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
        item {
            Text("TODAY'S LITTLE ADVENTURES", style = MaterialTheme.typography.labelLarge, color = Muted, fontWeight = FontWeight.Bold)
            quests.forEach { quest ->
                val id = quest.id
                val claimed = LeanCompanion.questClaimed(context, id)
                val progress = when (id) {
                    "water" -> (waterLogs.sumOf { it.ml }.toFloat() / 250f).coerceIn(0f, 1f)
                    "food" -> if (foodLogs.isNotEmpty()) 1f else 0f
                    else -> (exerciseLogs.sumOf { it.minutes }.toFloat() / 10f).coerceIn(0f, 1f)
                }
                if (!claimed) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(when (id) { "water" -> "💧"; "food" -> "🥗"; else -> "👟" }, style = MaterialTheme.typography.titleLarge)
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(quest.title, fontWeight = FontWeight.Bold)
                                    Text(quest.description, color = Muted, style = MaterialTheme.typography.bodySmall)
                                    Text("+${quest.points} XP", color = Color(0xFF3D9B78), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                Text("${(progress * 100).toInt()}%", fontWeight = FontWeight.Bold, color = if (progress >= 1f) Color(0xFF3D9B78) else Muted)
                            }
                            Spacer(Modifier.height(10.dp))
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = Color(0xFF3D9B78),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when (id) { "water" -> "${waterLogs.sumOf { it.ml }} / 250 ml"; "food" -> if (foodLogs.isNotEmpty()) "Meal logged" else "Log one meal"; else -> "${exerciseLogs.sumOf { it.minutes }.toInt()} / 10 minutes" },
                                    modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall
                                )
                                if (progress >= 1f) {
                                    TextButton(onClick = {
                                        if (LeanCompanion.claimQuest(context, id, quest.points)) state = LeanCompanion.state(context)
                                    }) { Text("Claim ${quest.points} XP") }
                                } else {
                                    Text("Keep going", color = Muted, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("MAKE LEAN YOURS", style = MaterialTheme.typography.labelLarge, color = Muted, fontWeight = FontWeight.Bold)
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Bandana collection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutfitChoice("Leaf bandana", "leaf_bandana", state, 0) { LeanCompanion.setOutfit(context, it); state = LeanCompanion.state(context) }
                    OutfitChoice("Sunshine scarf", "sunshine", state, 500) { LeanCompanion.setOutfit(context, it); state = LeanCompanion.state(context) }
                    OutfitChoice("Midnight explorer", "midnight", state, 1000) { LeanCompanion.setOutfit(context, it); state = LeanCompanion.state(context) }
                }
            }
        }
        item {
            Text("HOW OFTEN SHOULD LEAN POP IN?", style = MaterialTheme.typography.labelLarge, color = Muted, fontWeight = FontWeight.Bold)
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Surprise appearances", fontWeight = FontWeight.Bold)
                        Text("Occasional cheerful tips while Leanline is open. Never during quiet hours.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = popups, onCheckedChange = { popups = it; LeanCompanion.setPopups(context, it); state = LeanCompanion.state(context) })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Floating companion", fontWeight = FontWeight.Bold)
                        Text(if (overlay) "Only appears over Sainsbury's, Deliveroo, Just Eat and Uber Eats. Drag Lean anywhere; his cave entrance follows him." else "Android needs Usage Access to recognise those four apps, plus draw-over permission. Lean stays hidden everywhere else.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = overlay, onCheckedChange = { enabled ->
                        if (!enabled) {
                            overlay = false
                            LeanCompanion.setOverlay(context, false)
                            context.stopService(Intent(context, uk.matty77o.leanline.companion.LeanCompanionOverlayService::class.java))
                        } else if (!hasLeanUsageAccess(context)) {
                            usagePermission.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        } else if (!Settings.canDrawOverlays(context)) {
                            overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
                        } else {
                            overlay = true
                            LeanCompanion.setOverlay(context, true)
                            context.startService(Intent(context, uk.matty77o.leanline.companion.LeanCompanionOverlayService::class.java))
                        }
                        state = LeanCompanion.state(context)
                    })
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Let Lean read food pages", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (screenReaderEnabled) "Accessibility is enabled. Lean can be given permission to read visible text when you request a scan."
                        else "Android needs one more setting before Lean can read product names and menu text in the supported apps.",
                        color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                    )
                    Button(onClick = {
                        accessibilitySettings.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (screenReaderEnabled) "Open accessibility settings" else "Enable screen-reading permission")
                    }
                    Text("On the next page, open Installed apps (or Installed services), choose Leanline screen reader, switch it on and approve Android's warning. Return here afterwards.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    Text("The service is restricted to Sainsbury's, Deliveroo, Just Eat and Uber Eats. It will not inspect screen text in the background; scanning will be a separate action you choose.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Lean's food detective", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Open Sainsburys, Deliveroo, Just Eat or Uber Eats and tap the cave. Lean reads the page once, uses on-device OCR if needed, and checks takeaway dishes against UK food references. Page text stays on this phone.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                    if (!screenReaderEnabled) {
                        Text("Enable the screen reader above first.", color = Color(0xFFB7791F), style = MaterialTheme.typography.labelMedium)
                    } else if (scanSnapshot == null) {
                        Text("No page scanned yet.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val result = scanSnapshot!!
                        Text("Scanned from ${result.platform}", color = Muted, style = MaterialTheme.typography.labelMedium)
                        if (result.officialMenuMatches.isNotEmpty()) {
                            Text("Exact restaurant nutrition matches", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            Text("Choose the size or variant that matches your order. These figures come from the restaurant published UK nutrition guide, not a generic food estimate.", color = Muted, style = MaterialTheme.typography.bodySmall)
                            result.officialMenuMatches.forEach { entry ->
                                Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("${entry.restaurant} · ${entry.item}", fontWeight = FontWeight.Bold)
                                        Text(entry.variant, style = MaterialTheme.typography.labelMedium)
                                        Text("${entry.kcal.toInt()} kcal · ${"%.1f".format(entry.carbs)}g carbohydrates", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                                        Text("Protein ${"%.1f".format(entry.protein)}g · Fat ${"%.1f".format(entry.fat)}g · Fibre ${entry.fibre?.let { "%.1f".format(it) } ?: "not provided"}", style = MaterialTheme.typography.bodySmall)
                                        Text("Serving: ${entry.serving}", style = MaterialTheme.typography.bodySmall)
                                        entry.perSlice?.let { slice ->
                                            Text("Per slice: ${slice.kcal.toInt()} kcal · ${"%.1f".format(slice.carbs)}g carbs · ${"%.1f".format(slice.protein)}g protein", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
                                        }
                                        Text("${entry.sourceTitle} · ${entry.sourceDate}", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 5.dp))
                                        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.sourceUrl))) } }) { Text("Open official nutrition guide") }
                                    }
                                }
                            }
                        }
                        if (result.takeawayMatches.isNotEmpty()) {
                            Text("Takeaway dish references · UK food data", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            result.takeawayMatches.forEach { match ->
                                Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(match.menuName, fontWeight = FontWeight.Bold)
                                        Text("Closest food reference: ${match.referenceFood}", style = MaterialTheme.typography.bodySmall)
                                        Text("${match.kcal.toInt()} kcal · ${"%.1f".format(match.carbs)}g carbohydrates per 100g", fontWeight = FontWeight.SemiBold)
                                        Text("Protein ${"%.1f".format(match.protein)}g · Fat ${"%.1f".format(match.fat)}g · Fibre ${match.fibre?.let { "%.1f".format(it) } ?: "not reported"}g", style = MaterialTheme.typography.bodySmall)
                                        Text("CoFID 2021 · generic reference only · code ${match.cofidCode}", color = Muted, style = MaterialTheme.typography.labelSmall)
                                        TakeawayPortionCard(match)
                                    }
                                }
                            }
                            Text("These are not the takeaway's confirmed recipe or serving figures. Portion size, sauces, oils and restaurant recipes can change the totals. Use published restaurant nutrition when available; otherwise treat these as per-100g reference values, not a whole-meal total.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                        }
                        result.message?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                        if (result.productCandidates.isNotEmpty()) {
                            Text("Possible products", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                            result.productCandidates.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (result.localMatches.isNotEmpty()) {
                            Text("Matches in your on-device food library", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            result.localMatches.forEach { match ->
                                Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(match.name, fontWeight = FontWeight.Bold)
                                        if (match.brand.isNotBlank()) Text(match.brand, style = MaterialTheme.typography.bodySmall)
                                        Text("${match.kcal.toInt()} kcal · ${"%.1f".format(match.carbs)}g carbs per 100g", fontWeight = FontWeight.SemiBold)
                                        Text("Protein ${"%.1f".format(match.protein)}g · Fat ${"%.1f".format(match.fat)}g · Fibre ${"%.1f".format(match.fibre)}g", style = MaterialTheme.typography.bodySmall)
                                        Text("${match.confidence}% text match · ${match.source}", color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        } else if (result.genericMatches.isNotEmpty()) {
                            Text("Possible generic UK food matches · not the exact branded product", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            result.genericMatches.forEach { match ->
                                Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(match.name, fontWeight = FontWeight.Bold)
                                        Text("${match.kcal.toInt()} kcal · ${"%.1f".format(match.carbs)}g carbs per 100g", fontWeight = FontWeight.SemiBold)
                                        Text("Protein ${"%.1f".format(match.protein)}g · Fat ${"%.1f".format(match.fat)}g · Fibre ${match.fibre?.let { "%.1f".format(it) } ?: "not reported"}g", style = MaterialTheme.typography.bodySmall)
                                        Text("CoFID 2021 generic food data · code ${match.code}", color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Text("These are broad food-composition estimates, not the package or restaurant's nutrition figures. Check the exact product label.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                        } else if (result.productCandidates.isNotEmpty()) {
                            Text("No confident match found. Scan the product barcode or add its label nutrition in Leanline to save an exact match for future scans.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                        }
                        val officialSources = RestaurantNutritionSources.forMenuText(result.lines.joinToString(" "))
                        if (officialSources.isNotEmpty()) {
                            Text("Official restaurant nutrition sources", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                            officialSources.forEach { source ->
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url))) }
                                }) {
                                    Column(horizontalAlignment = Alignment.Start) {
                                        Text(source.title)
                                        Text(source.checkedLabel, color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Text("These links open the restaurant's own published information. The scanned dish is not automatically treated as an exact match unless its name and serving basis can be confirmed.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        if (result.priceLines.isNotEmpty()) {
                            Text("Prices found", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                            result.priceLines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        if (result.nutritionLines.isNotEmpty()) {
                            Text("Nutrition shown on page", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                            result.nutritionLines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        TextButton(onClick = { LeanScreenReaderService.clearScan() }) { Text("Clear scan") }
                    }
                }
            }
        }
        item {
            Note("Lean will only float over Sainsbury's, Deliveroo, Just Eat and Uber Eats. Android Usage Access is used only to identify which app is in front; this feature does not read screen contents. Lean celebrates consistency, not restriction. XP is for engaging with healthy habits — never for skipping meals, undereating or hitting an unsafe calorie target. The floating shopping helper will only inspect a screen after you choose to scan it.")
        }
    }
}

@Composable
private fun OutfitChoice(title: String, id: String, state: CompanionState, unlockXp: Int, onSelect: (String) -> Unit) {
    val unlocked = state.xp >= unlockXp
    Row(Modifier.fillMaxWidth().clickable(enabled = unlocked) { onSelect(id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (unlocked) "🧣" else "🔒", modifier = Modifier.padding(end = 10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(if (unlocked) "Unlocked" else "Unlock at $unlockXp XP", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (state.outfit == id) Text("Equipped ✓", color = Color(0xFF3D9B78), fontWeight = FontWeight.Bold)
        else if (!unlocked) Icon(Icons.Rounded.Lock, null, tint = Muted)
        else Text("Equip", color = MaterialTheme.colorScheme.primary)
    }
}

private fun hasLeanUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    @Suppress("DEPRECATION")
    return appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
}

private fun isLeanScreenReaderEnabled(context: Context): Boolean {
    val expected = ComponentName(context, uk.matty77o.leanline.companion.LeanScreenReaderService::class.java).flattenToString()
    val enabled = Secure.getString(context.contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

@Composable
private fun TakeawayPortionCard(match: TakeawayDishMatch) {
    var gramsText by remember(match.menuName, match.cofidCode) { mutableStateOf("") }
    val grams = gramsText.toDoubleOrNull()
    val portion = grams?.let {
        TakeawayNutrition.portion(it, match.kcal, match.carbs, match.protein, match.fat, match.fibre)
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        OutlinedTextField(
            value = gramsText,
            onValueChange = { value -> if (value.length <= 5 && value.all { it.isDigit() || it == '.' || it == ',' }) gramsText = value.replace(',', '.') },
            label = { Text("Your portion weight (grams)") },
            supportingText = { Text("Enter the weight from the pack/menu or your own estimate. Lean won't guess it.") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        if (portion != null) {
            Text("For ${portion.grams.toInt()}g: ${portion.kcal.toInt()} kcal · ${"%.1f".format(portion.carbs)}g carbs",
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Text("Protein ${"%.1f".format(portion.protein)}g · Fat ${"%.1f".format(portion.fat)}g · Fibre ${portion.fibre?.let { "%.1f".format(it) } ?: "not reported"}g",
                style = MaterialTheme.typography.bodySmall)
        } else if (gramsText.isNotBlank()) {
            Text("Enter a portion from 1 to 3,000 grams.", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
