package uk.matty77o.leanline

import uk.matty77o.leanline.ui.tourTarget
import uk.matty77o.leanline.ui.bouncyClick
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.EmojiBadge
import uk.matty77o.leanline.ui.IconBadge
import uk.matty77o.leanline.ui.LeanTheme
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.LocalReducedMotion
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Nav
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SkeletonRows
import uk.matty77o.leanline.ui.Tab
import uk.matty77o.leanline.ui.emoji
import uk.matty77o.leanline.ui.mealForNow
import uk.matty77o.leanline.ui.screens.AboutScreen
import uk.matty77o.leanline.ui.screens.AssistantScreen
import uk.matty77o.leanline.ui.screens.CoFidScreen
import uk.matty77o.leanline.ui.screens.ProductCompareScreen
import uk.matty77o.leanline.ui.screens.AddExerciseScreen
import uk.matty77o.leanline.ui.screens.AddFoodScreen
import uk.matty77o.leanline.ui.screens.CravingsScreen
import uk.matty77o.leanline.ui.screens.ConnectionsScreen
import uk.matty77o.leanline.ui.screens.DataScreen
import uk.matty77o.leanline.ui.screens.DiaryScreen
import uk.matty77o.leanline.ui.screens.LayoutScreen
import uk.matty77o.leanline.ui.screens.LogWeightDialog
import uk.matty77o.leanline.ui.screens.ManualFoodScreen
import uk.matty77o.leanline.ui.screens.MeScreen
import uk.matty77o.leanline.ui.screens.PortionScreen
import uk.matty77o.leanline.ui.screens.ProfileScreen
import uk.matty77o.leanline.ui.screens.ProgressScreen
import uk.matty77o.leanline.ui.screens.TodayScreen
import uk.matty77o.leanline.ui.tint
import uk.matty77o.leanline.update.UpdateInfo
import uk.matty77o.leanline.update.Updater
import java.io.File

class LeanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        uk.matty77o.leanline.report.DoctorReport.appContext = this
        CrashNote.install(this)
        uk.matty77o.leanline.plus.Plus.load(this)
        CrashReports.apply(this)
        uk.matty77o.leanline.data.FeastPrefs.apply(this)
        // When Plus switches on or off (a purchase, an access code, a lapsed subscription), feast days follow
        val appCtx = this
        uk.matty77o.leanline.plus.Plus.onChange = { uk.matty77o.leanline.data.FeastPrefs.apply(appCtx) }
        uk.matty77o.leanline.lemy.LemyLook.load(this)
        uk.matty77o.leanline.track.ensureChannel(this)
        // Re-arming alarms, walk detection, backups and the widget doesn't need to hold up the first screen:
        // do it on a background thread, each step on its own so one failing can't stop the rest.
        val app = this
        Thread({
            listOf<() -> Unit>(
                { uk.matty77o.leanline.track.AutoWalkDetection.register(app) },
                { uk.matty77o.leanline.remind.WaterPrefs.get(app).let { uk.matty77o.leanline.remind.WaterPrefs.schedule(app, it.remind); uk.matty77o.leanline.remind.WaterPrefs.scheduleMorning(app, it.morning, it.startHour) } },
                { uk.matty77o.leanline.remind.MealReminderPrefs.schedule(app) },
                { uk.matty77o.leanline.remind.SleepTracking.schedule(app) },
                { uk.matty77o.leanline.data.AutoBackup.configure(app, uk.matty77o.leanline.data.AutoBackup.enabled(app)) },
                { uk.matty77o.leanline.widget.LeanlineWidgetProvider.refresh(app) }
            ).forEach { step -> runCatching { step() } }
        }, "leanline-startup").apply { priority = Thread.MIN_PRIORITY }.start()
    }
}

/** Things the widget asks the app to open. */
object OpenRequest { val quickAdd = kotlinx.coroutines.flow.MutableStateFlow(false); val page = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** A LemyPoints recipe to open, from a shared link or QR code. */
    val lemyPointsUid = kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }

/** An update APK waiting for the "install unknown apps" permission. */
object PendingInstall { var file: File? = null }

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOpen(intent)
        setContent { LeanTheme { Root(vm) } }
        Shortcuts.publish(this)
        // Google Play build: check purchases, then ask for advert consent where needed (no-op on the GitHub build)
        uk.matty77o.leanline.plus.Store.init(this)
        uk.matty77o.leanline.motivate.LowFoodAlarm.scheduleNext(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent); handleOpen(intent)
    }

    /** From the home-screen widget: open straight to adding food. */
    private fun handleOpen(i: android.content.Intent?) {
        uk.matty77o.leanline.net.LemyPointsCloud.uidFrom(i?.dataString)?.let { OpenRequest.lemyPointsUid.value = it; i?.data = null }
        when (val o = i?.getStringExtra("open")) {
            "quick_add" -> OpenRequest.quickAdd.value = true
            "in_range", "dance", "strength", "track", "scan", "weigh" -> OpenRequest.page.value = o
            // Shortcut: add the water straight away, then say so.
            "water" -> {
                vm.addWater(250); vm.message.value = "Added 250 ml of water"
            }
        }
        i?.removeExtra("open")
    }

    override fun onStop() {
        super.onStop()
        // Update the live app icon once you've left the app, so it never flickers while you're using it.
        LiveIcon.update(this)
        // A food just logged ends the fast, so the fasting chip (if on) restarts from it.
        uk.matty77o.leanline.motivate.LiveChips.updateFast(this)
    }

    override fun onResume() {
        super.onResume()
        uk.matty77o.leanline.track.AutoWalkDetection.register(this)
        uk.matty77o.leanline.remind.SleepTracking.captureSoon(this)
        vm.refreshDate()
        // Lemy's own step count (used when Health Connect has nothing or is behind).
        uk.matty77o.leanline.move.PhoneSteps.schedule(this)
        uk.matty77o.leanline.sync.HouseholdSync.schedule(this)
        uk.matty77o.leanline.sync.FriendSync.schedule(this)
        val app = applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { uk.matty77o.leanline.move.PhoneSteps.update(app) } }
        vm.syncAll(false)
        vm.refreshStride()
        uk.matty77o.leanline.widget.LeanlineWidgetProvider.refresh(this)
        PendingInstall.file?.let { f ->
            if (Updater.canInstall(this)) { PendingInstall.file = null; Updater.install(this, f) }
        }
    }
}

/** What's on screen: the top page (if any), the tab underneath, and how deep we are (for slide direction). */
private data class PageKey(val route: Route?, val tab: Tab, val depth: Int)

/** Where the last tap landed (as a fraction of the screen), so a new page can grow out of it. */
internal object TapOrigin {
    private var x = 0.5f; private var y = 0.5f; private var at = 0L
    fun set(fx: Float, fy: Float) { x = fx.coerceIn(0f, 1f); y = fy.coerceIn(0f, 1f); at = android.os.SystemClock.uptimeMillis() }
    /** The tap, if it was in the last 0.8 s (otherwise the page opened some other way). */
    fun fresh(): androidx.compose.ui.geometry.Offset? =
        if (android.os.SystemClock.uptimeMillis() - at < 800) androidx.compose.ui.geometry.Offset(x, y) else null
}

@Composable
private fun Root(vm: AppViewModel) {
    val loaded by vm.profileLoaded.collectAsState()
    val profile by vm.profile.collectAsState()
    val dash by vm.dashboard.collectAsState()
    val msg by vm.message.collectAsState()
    val update by vm.update.collectAsState()
    val nav = remember { Nav() }
    val snack = remember { SnackbarHostState() }
    var quickAdd by remember { mutableStateOf(false) }
    var logWeight by remember { mutableStateOf(false) }
    var tourStep by remember { mutableStateOf(-1) }
    var feastOpened by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val feastCover = uk.matty77o.leanline.engine.FeastDays.on(uk.matty77o.leanline.data.Dates.today())
        .takeIf { android.os.Build.FINGERPRINT != "robolectric" }
    var tourPending by remember { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val ctxWizard = androidx.compose.ui.platform.LocalContext.current
    var wizard by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(!uk.matty77o.leanline.setup.AppSetup.done(ctxWizard)) }

    LaunchedEffect(msg) { msg?.let { snack.showSnackbar(it); vm.message.value = null } }
    val undo by vm.undo.collectAsState()
    LaunchedEffect(undo) {
        undo?.let { (text, action) ->
            vm.undo.value = null
            if (snack.showSnackbar(text, actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long) ==
                androidx.compose.material3.SnackbarResult.ActionPerformed) action()
        }
    }
    // Something essential switched off (notifications, alarms, step counting…): offer the permissions popup, at most weekly.
    val permCtx = androidx.compose.ui.platform.LocalContext.current
    var permPopup by remember { mutableStateOf(uk.matty77o.leanline.ui.screens.AppPermissions.shouldPopUp(permCtx)) }
    if (permPopup) uk.matty77o.leanline.ui.screens.PermissionsSheet {
        uk.matty77o.leanline.ui.screens.AppPermissions.markShown(permCtx); permPopup = false
    }
    val stockAsk by vm.askStock.collectAsState()
    stockAsk?.let { uk.matty77o.leanline.ui.screens.StockAskDialog(vm, it) }
    val wantQuickAdd by OpenRequest.quickAdd.collectAsState()
    LaunchedEffect(wantQuickAdd) { if (wantQuickAdd) { quickAdd = true; OpenRequest.quickAdd.value = false } }
    // From an exercise nudge notification: open that page.
    val wantPage by OpenRequest.page.collectAsState()
    LaunchedEffect(wantPage) {
        when (wantPage) {
            "in_range" -> nav.push(Route.InRange); "dance" -> nav.push(Route.Dance); "strength" -> nav.push(Route.Strength); "track" -> nav.push(Route.Track)
            "scan" -> nav.push(Route.AddFood(mealForNow(), Dates.today(), scan = true))
            "weigh" -> logWeight = true
        }
        if (wantPage != null) OpenRequest.page.value = null
    }
    LaunchedEffect(Unit) { vm.checkUpdate(false) }
    // A shared LemyPoints recipe (link or QR code): fetch it and open it.
    val wantRecipe by OpenRequest.lemyPointsUid.collectAsState()
    val ctxLink = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(wantRecipe) {
        val uid = wantRecipe ?: return@LaunchedEffect
        OpenRequest.lemyPointsUid.value = null
        if (!uk.matty77o.leanline.net.LemyPointsCloud.available(ctxLink)) { vm.message.value = "Shared recipes need the official Lemy app."; return@LaunchedEffect }
        vm.message.value = "Opening the shared recipe…"
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { uk.matty77o.leanline.net.LemyPointsCloud.get(ctxLink, uid) } }
            .onSuccess { r -> if (r != null) nav.push(Route.LemyPointsRecipe(r, community = true)) else vm.message.value = "That recipe isn't on LemyPoints any more." }
            .onFailure { vm.message.value = uk.matty77o.leanline.net.LemyPointsCloud.friendly(it) }
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Surface(Modifier.fillMaxSize().pointerInput(Unit) {
            // Notes every tap (without taking it) so pages can open from where you touched.
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    e.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { c ->
                        if (size.width > 0 && size.height > 0) TapOrigin.set(c.position.x / size.width, c.position.y / size.height)
                    }
                }
            }
        }, color = MaterialTheme.colorScheme.background) {
            CrashNoteDialog()
            val p = profile
            val m = dash
            if (!loaded) {
                // waiting for the database
            } else if (p == null || wizard) {
                // First run (and until setup is finished): the setup wizard, which also creates the profile.
                uk.matty77o.leanline.ui.screens.SetupScreen(vm, p, onFinish = { wizard = false })
            } else if (m == null) {
                Box(Modifier.padding(top = 120.dp, start = 24.dp, end = 24.dp)) { SkeletonRows(6) }
            } else if (feastCover != null && !feastOpened) {
                // Feast days: the whole app is locked out with a festive cover (glucose alerts still run).
                uk.matty77o.leanline.ui.screens.FeastLockout(feastCover) { feastOpened = true }
            } else {
                // First open after updating to a new major version: show what's new once.
                val appCtx = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) {
                    val prefs = appCtx.getSharedPreferences("whats_new", android.content.Context.MODE_PRIVATE)
                    val major = BuildConfig.VERSION_NAME.substringBeforeLast('.')   // "2.5": shows again for each feature release
                    // Design your Lemy (after setup, or once after this update): pushed first so What's new shows on top of it.
                    if (uk.matty77o.leanline.lemy.LemyLook.designDue(appCtx)) nav.push(Route.LemyDesigner)
                    if (prefs.getString("seen_major", null) != major) {
                        prefs.edit().putString("seen_major", major).apply()
                        nav.push(Route.WhatsNew)
                    }
                    // Lemy's tour: after setup, or after an update with a newer tour (once What's new is closed).
                    if (uk.matty77o.leanline.ui.Tour.due(appCtx)) tourPending = true
                    uk.matty77o.leanline.lemy.AskLemy.post(appCtx)
                    uk.matty77o.leanline.sleep.SleepCoachPrefs.schedule(appCtx)
                    uk.matty77o.leanline.remind.LemyTipsReminder.schedule(appCtx)
                    uk.matty77o.leanline.mood.MoodCheck.schedule(appCtx)
                    uk.matty77o.leanline.insights.LemyInsights.schedule(appCtx)
                    uk.matty77o.leanline.glucose.GlucoseLemy.scheduleNs(appCtx)
                    uk.matty77o.leanline.lock.CSection.schedule(appCtx); uk.matty77o.leanline.lock.CSection.remind(appCtx)
                    if (uk.matty77o.leanline.setup.AppSetup.source(appCtx) == uk.matty77o.leanline.setup.AppSetup.GlucoseSource.CAMAPS) uk.matty77o.leanline.glucose.CamApsListener.recheck(appCtx)
                    // Lemy's daily insights play once at the start and end of the day (can be turned off in Lemy's insights).
                    if (nav.stack.isEmpty()) uk.matty77o.leanline.insights.LemyInsights.dueNow(appCtx)?.let {
                        appCtx.startActivity(uk.matty77o.leanline.insights.StoryActivity.intent(appCtx, it))
                    }
                }
                // Every page, by key: used by the animated page area, the page peeking behind a back swipe,
                // and the left pane on wide screens (foldables and tablets).
                val page: @Composable (PageKey) -> Unit = { key ->
                        when (val route = key.route) {
                            null -> when (key.tab) {
                                Tab.TODAY -> TodayScreen(m, vm)
                                Tab.DIARY -> DiaryScreen(vm, m)
                                Tab.MOVE -> uk.matty77o.leanline.ui.screens.MoveScreen(vm, m)
                                Tab.PROGRESS -> ProgressScreen(vm, m)
                                Tab.ME -> MeScreen(vm, m)
                            }
                            is Route.AddFood -> AddFoodScreen(vm, route)
                            is Route.Portion -> PortionScreen(vm, route)
                            is Route.ManualFood -> ManualFoodScreen(vm, route)
                            is Route.AddExercise -> AddExerciseScreen(vm, m, route)
                            Route.Goals -> ProfileScreen(p, onBack = { nav.pop() }) { np, _ -> vm.saveProfile(np, false); nav.pop(); vm.message.value = "Saved. Targets recalculated" }
                            Route.Connections -> ConnectionsScreen(vm)
                            Route.Layout -> LayoutScreen(vm)
                            Route.Data -> DataScreen(vm)
                            Route.About -> AboutScreen()
                            Route.Assistant -> AssistantScreen(vm)
                            Route.Lemy -> uk.matty77o.leanline.ui.screens.LemyScreen(vm)
                            Route.Shopping -> uk.matty77o.leanline.ui.screens.ShoppingScreen(vm)
                            Route.Takeaway -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.EATING_OUT) { uk.matty77o.leanline.ui.screens.TakeawayScreen(vm) }
                            Route.Report -> uk.matty77o.leanline.ui.screens.ReportScreen(vm)
                            Route.InRange -> uk.matty77o.leanline.ui.screens.InRangeScreen(vm)
                            Route.FoodInsights -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.INSIGHTS) { uk.matty77o.leanline.ui.screens.FoodInsightsScreen(m) }
                            Route.Restaurant -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.EATING_OUT) { uk.matty77o.leanline.ui.screens.RestaurantScreen(vm, m) }
                            Route.TreatScheduler -> uk.matty77o.leanline.ui.screens.SafeguardLocked("Meal & exercise") { uk.matty77o.leanline.ui.screens.TreatSchedulerScreen(vm, m) }
                            Route.Rewards -> uk.matty77o.leanline.ui.screens.RewardsScreen(vm, m)
                            Route.FeastDays -> uk.matty77o.leanline.ui.screens.FeastDaysScreen(vm)
                            Route.Battery -> uk.matty77o.leanline.ui.screens.BatteryScreen(vm)
                            is Route.Plus -> uk.matty77o.leanline.ui.screens.PlusScreen(route.feature)
                            Route.LemyDesigner -> uk.matty77o.leanline.ui.screens.LemyDesignerScreen(vm)
                            Route.Habits -> uk.matty77o.leanline.ui.screens.HabitsScreen(vm)
                            Route.WorldRecipes -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.RECIPES) { uk.matty77o.leanline.ui.screens.WorldRecipesScreen(vm, m) }
                            Route.WeekPlan -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.MEAL_PLANNER) { uk.matty77o.leanline.ui.screens.WeekPlanScreen(vm) }
                            is Route.GpView -> uk.matty77o.leanline.ui.screens.GpViewScreen(vm, route.days)
                            Route.RecipeLink -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.RECIPES) { uk.matty77o.leanline.ui.screens.RecipeLinkScreen(vm) }
                            Route.NeedMore -> uk.matty77o.leanline.ui.screens.SafeguardLocked("Earn more calories") { uk.matty77o.leanline.ui.screens.NeedMoreScreen(vm, m) }
                            Route.Dance -> uk.matty77o.leanline.ui.screens.DanceScreen(vm)
                            Route.Body -> uk.matty77o.leanline.ui.screens.SafeguardLocked("Body and photos") { uk.matty77o.leanline.ui.screens.BodyScreen(vm, m) }
                            Route.Achievements -> uk.matty77o.leanline.ui.screens.AchievementsScreen(vm)
                            Route.SoundVoice -> uk.matty77o.leanline.ui.screens.SoundVoiceScreen()
                            Route.Challenges -> uk.matty77o.leanline.ui.screens.SafeguardLocked("Challenges") { uk.matty77o.leanline.ui.screens.ChallengesScreen() }
                            Route.MealPlan -> uk.matty77o.leanline.ui.screens.PlusGate(uk.matty77o.leanline.plus.PlusFeature.MEAL_PLANNER) { uk.matty77o.leanline.ui.screens.MealPlanScreen(vm, m) }
                            Route.WhatsNew -> uk.matty77o.leanline.ui.screens.WhatsNewScreen()
                            Route.Setup -> uk.matty77o.leanline.ui.screens.SetupScreen(vm, p, onFinish = { nav.pop() })
                            Route.Pantry -> uk.matty77o.leanline.ui.screens.PantryScreen(vm)
                            Route.Health -> uk.matty77o.leanline.ui.screens.HealthScreen(vm)
                            Route.Strength -> uk.matty77o.leanline.ui.screens.StrengthScreen(vm)
                            Route.Insights -> uk.matty77o.leanline.ui.screens.InsightsScreen(vm)
                            is Route.EarnCalories -> uk.matty77o.leanline.ui.screens.EarnCaloriesScreen(vm, route)
                            Route.Cravings -> CravingsScreen()
                            is Route.CofidFoods -> CoFidScreen(vm, route.meal, route.day)
                            Route.ProductCompare -> ProductCompareScreen()
                            is Route.ExerciseDetail -> uk.matty77o.leanline.ui.screens.ExerciseDetailScreen(vm, m, route)
                            Route.Track -> uk.matty77o.leanline.ui.screens.TrackScreen(vm)
                            Route.Reminders -> uk.matty77o.leanline.ui.screens.RemindersScreen(vm)
                            is Route.ToiletEdit -> uk.matty77o.leanline.ui.screens.ToiletEditScreen(vm, route)
                            is Route.RecipeEditor -> uk.matty77o.leanline.ui.screens.RecipeEditorScreen(vm, route)
                            Route.Recipes -> uk.matty77o.leanline.ui.screens.YourRecipesScreen(vm)
                            Route.LemyPoints -> uk.matty77o.leanline.ui.screens.LemyPointsScreen(vm, m)
                            is Route.LemyPointsRecipe -> uk.matty77o.leanline.ui.screens.LemyPointsRecipeScreen(vm, route)
                        }
                }
                val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
                val pageLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
                var pagePos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                // Predictive back: the page shrinks and slides with your thumb, showing the page you're going back to.
                var backTarget by remember { mutableStateOf(0f) }
                var backEdge by remember { mutableStateOf(0) }
                val backP by androidx.compose.animation.core.animateFloatAsState(backTarget,
                    if (backTarget == 0f) androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 400f) else androidx.compose.animation.core.snap(), label = "back")
                val canBack = nav.stack.isNotEmpty() || nav.tab != Tab.TODAY
                androidx.activity.compose.PredictiveBackHandler(canBack) { progress ->
                    try {
                        progress.collect { e -> backTarget = if (reduced) 0f else e.progress; backEdge = e.swipeEdge }
                        backTarget = 0f
                        if (!nav.pop()) nav.home(Tab.TODAY)
                    } catch (e: kotlinx.coroutines.CancellationException) { backTarget = 0f; throw e }
                }
                val behind: PageKey? = when {
                    nav.stack.size >= 2 -> PageKey(nav.stack[nav.stack.size - 2], nav.tab, nav.stack.size - 1)
                    nav.stack.size == 1 -> PageKey(null, nav.tab, 0)
                    nav.tab != Tab.TODAY -> PageKey(null, Tab.TODAY, 0)
                    else -> null
                }
                val twoPane = wide && nav.stack.isNotEmpty()
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snack) },
                    // One UI 9 floating pill: pages scroll underneath it, blurred like frosted glass.
                    bottomBar = { if (nav.stack.isEmpty() || wide) BottomBar(nav, pageLayer, pagePos) { quickAdd = true } }
                ) { pad ->
                    Row(Modifier.fillMaxSize()) {
                    if (twoPane) {
                        // Wide screens: the tab's page stays on the left, what you opened shows on the right.
                        Box(Modifier.weight(0.44f).fillMaxHeight()) { page(PageKey(null, nav.tab, 0)) }
                        Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
                    }
                    Box(Modifier.weight(0.56f).fillMaxHeight()) {
                    // The page you'd go back to, waiting underneath during a back swipe.
                    if (backP > 0.001f && behind != null && !twoPane) Box(Modifier.fillMaxSize().graphicsLayer {
                        val s = 0.92f + 0.08f * backP; scaleX = s; scaleY = s; alpha = 0.5f + 0.5f * backP
                    }) { page(behind) }
                    AnimatedContent(
                        targetState = PageKey(nav.stack.lastOrNull(), nav.tab, nav.stack.size), label = "page",
                        transitionSpec = {
                            when {
                                reduced -> fadeIn() togetherWith fadeOut()
                                // Tabs: a quick cross-fade with a gentle zoom. Deeper pages slide in on a spring, the page behind eases back.
                                targetState.depth == initialState.depth -> (fadeIn(androidx.compose.animation.core.tween(220)) +
                                    androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 500f), initialScale = 0.97f)) togetherWith
                                    fadeOut(androidx.compose.animation.core.tween(120))
                                // Opening something: the new page grows out of what you tapped (a card, a row, a button).
                                targetState.depth > initialState.depth && TapOrigin.fresh() != null -> {
                                    val o = TapOrigin.fresh()!!
                                    (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 380f), initialScale = 0.82f,
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(o.x, o.y)) + fadeIn(androidx.compose.animation.core.tween(160))) togetherWith
                                        (fadeOut(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.scaleOut(targetScale = 0.95f))
                                }
                                targetState.depth > initialState.depth -> (slideInHorizontally(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f)) { it / 3 } + fadeIn()) togetherWith
                                    (fadeOut(androidx.compose.animation.core.tween(180)) + androidx.compose.animation.scaleOut(targetScale = 0.96f))
                                else -> (fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.96f)) togetherWith
                                    (slideOutHorizontally(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f)) { it / 3 } + fadeOut())
                            }
                        },
                        modifier = Modifier.padding(bottom = if (nav.stack.isEmpty() || wide) 0.dp else pad.calculateBottomPadding())
                            .onGloballyPositioned { pagePos = it.positionInRoot() }
                            .graphicsLayer {
                                // Predictive back: shrink towards the far edge, round the corners.
                                val s = 1f - 0.1f * backP; scaleX = s; scaleY = s
                                translationX = (if (backEdge == 0) 1f else -1f) * backP * 24.dp.toPx()
                                if (backP > 0f) { shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp * backP); clip = true }
                            }
                            .drawWithContent {
                                // Recorded once, drawn here and again (blurred) behind the bottom bar.
                                pageLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(pageLayer)
                            }
                            .background(MaterialTheme.colorScheme.background)
                    ) { key -> page(key) }
                    }
                    }
                }
                LaunchedEffect(nav.stack.size, tourPending) {
                    if (tourPending && nav.stack.isEmpty()) { tourPending = false; nav.home(Tab.TODAY); tourStep = 0 }
                }
                val tagFound by vm.nameTagFound.collectAsState()
                LaunchedEffect(tagFound) { if (tagFound) { vm.nameTagFound.value = false; nav.push(Route.LemyDesigner) } }
                LaunchedEffect(uk.matty77o.leanline.ui.Tour.requested) {
                    if (uk.matty77o.leanline.ui.Tour.requested) { uk.matty77o.leanline.ui.Tour.requested = false; nav.home(Tab.TODAY); tourStep = 0 }
                }
                if (quickAdd) QuickAddSheet(vm, nav, onDismiss = { quickAdd = false }, onWeight = { quickAdd = false; logWeight = true })
                if (tourStep >= 0) {
                    fun finish() { uk.matty77o.leanline.ui.Tour.done(appCtx); tourStep = -1; nav.home(Tab.TODAY) }
                    fun goTo(i: Int) { tourStep = i; nav.home(uk.matty77o.leanline.ui.Tour.STEPS[i].tab) }
                    BackHandler { if (tourStep > 0) goTo(tourStep - 1) else finish() }
                    uk.matty77o.leanline.ui.TourOverlay(tourStep,
                        onNext = { if (tourStep >= uk.matty77o.leanline.ui.Tour.STEPS.lastIndex) finish() else goTo(tourStep + 1) },
                        onBack = { if (tourStep > 0) goTo(tourStep - 1) }, onSkip = { finish() })
                }
                if (logWeight) LogWeightDialog(vm, Dates.today(), onDismiss = { logWeight = false }) { kg, bf, minute, c ->
                    vm.addWeight(kg, bf, Dates.today(), minute, c); logWeight = false
                }
            }
            update?.let { UpdatePrompt(it) { vm.update.value = null } }
        }
    }
}

@Composable
internal fun BottomBar(nav: Nav, backdrop: GraphicsLayer? = null, pagePos: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Zero, onAdd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val pill = RoundedCornerShape(50)
    // 3.0 (Android 17 / Material 3 Expressive): a floating toolbar; the chosen tab grows into a pill with its name,
    // and + is a squircle button beside it.
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
        val labels = maxWidth >= 300.dp
        Row(Modifier.fillMaxWidth().height(64.dp).shadow(24.dp, pill, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(pill).frosted(backdrop, pagePos, MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, uk.matty77o.leanline.ui.glassEdge(), pill).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            fun go(t: Tab) { if (nav.tab != t) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); nav.home(t) }
            NavItem(Icons.Rounded.Home, "Today", nav.tab == Tab.TODAY, labels, Modifier.tourTarget("tab_TODAY")) { go(Tab.TODAY) }
            NavItem(Icons.Rounded.CalendarMonth, "Diary", nav.tab == Tab.DIARY, labels, Modifier.tourTarget("tab_DIARY")) { go(Tab.DIARY) }
            NavItem(Icons.AutoMirrored.Rounded.DirectionsRun, "Move", nav.tab == Tab.MOVE, labels, Modifier.tourTarget("tab_MOVE")) { go(Tab.MOVE) }
            NavItem(Icons.AutoMirrored.Rounded.ShowChart, "Progress", nav.tab == Tab.PROGRESS, labels, Modifier.tourTarget("tab_PROGRESS")) { go(Tab.PROGRESS) }
            NavItem(Icons.Rounded.Person, "Me", nav.tab == Tab.ME, labels, Modifier.tourTarget("tab_ME")) { go(Tab.ME) }
        }
        }
        Box(Modifier.size(64.dp).tourTarget("plus").shadow(24.dp, RoundedCornerShape(22.dp), clip = false).clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).bouncyClick {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); onAdd()
            }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp)) }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, showLabel: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val reduced = uk.matty77o.leanline.ui.LocalReducedMotion.current
    val spring = androidx.compose.animation.core.spring<Color>(dampingRatio = 0.7f, stiffness = 500f)
    val bg by androidx.compose.animation.animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, spring, label = "navbg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, spring, label = "navfg")
    Row(modifier.height(48.dp).clip(RoundedCornerShape(50)).background(bg).bouncyClick(onClick)
        .then(if (reduced) Modifier else Modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 450f)))
        .padding(horizontal = if (selected && showLabel) 14.dp else 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(24.dp))
        if (selected && showLabel) { Spacer(Modifier.width(6.dp)); Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(vm: AppViewModel, nav: Nav, onDismiss: () -> Unit, onWeight: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = Dates.today()
    var toilet by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Add food", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp, bottom = 14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { meal ->
                    SheetButton({ EmojiBadge(meal.emoji, meal.tint, 46.dp) }, meal.label, Modifier.weight(1f)) { onDismiss(); nav.push(Route.AddFood(meal, today)) }
                }
            }
            Text("Log", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton({ IconBadge(Icons.Rounded.QrCodeScanner, OneUi.Blue, 46.dp) }, "Scan\nbarcode", Modifier.weight(1f)) {
                    onDismiss(); nav.push(Route.AddFood(mealForNow(), today, scan = true))
                }
                SheetButton({ IconBadge(Icons.Rounded.MonitorWeight, OneUi.Purple, 46.dp) }, "Weigh-in", Modifier.weight(1f)) { onWeight() }
                SheetButton({ IconBadge(Icons.Rounded.WaterDrop, OneUi.Teal, 46.dp) }, "250 ml\nwater", Modifier.weight(1f)) {
                    vm.addWater(250, today); vm.message.value = "Added 250 ml water"; onDismiss()
                }
                SheetButton({ IconBadge(Icons.Rounded.Wc, OneUi.Blue, 46.dp) }, "Toilet", Modifier.weight(1f)) { toilet = true }
            }
            if (toilet) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton({ IconBadge(Icons.Rounded.Wc, OneUi.Blue, 46.dp) }, "Wee", Modifier.weight(1f)) { onDismiss(); nav.push(Route.ToiletEdit(today, null, urine = true, bowel = false)) }
                SheetButton({ IconBadge(Icons.Rounded.Wc, OneUi.Amber, 46.dp) }, "Poo", Modifier.weight(1f)) { onDismiss(); nav.push(Route.ToiletEdit(today, null, urine = false, bowel = true)) }
                SheetButton({ IconBadge(Icons.Rounded.Wc, OneUi.Purple, 46.dp) }, "Both", Modifier.weight(1f)) { onDismiss(); nav.push(Route.ToiletEdit(today, null, urine = true, bowel = true)) }
            }
        }
    }
}

/** 3.0: every option is the same rounded tile, like the Food tools sheet. */
@Composable
private fun SheetButton(icon: @Composable () -> Unit, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(112.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .bouncyClick(onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        icon()
        Spacer(Modifier.height(8.dp))
        Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
        }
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

    uk.matty77o.leanline.ui.LemyDialog(
        onDismissRequest = { if (!required && !busy) onClose() },
        title = { Text(if (required) "Update required" else "Update available") },
        text = {
            Column {
                Text("${info.name} is ready" + (if (info.sizeBytes > 0) " (${String.format(java.util.Locale.UK, "%.1f", info.sizeBytes / 1048576.0)} MB)" else "") + ". " +
                    (if (required) "You've skipped it ${Updater.MAX_SKIPS} times, so it needs installing now. " else "") +
                    "Android will ask you to confirm. All your data is kept.")
                progress?.let {
                    LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(8.dp))
                    Text("Downloading… $it %", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = !busy, onClick = {
                busy = true; progress = 0; status = null
                scope.launch {
                    try {
                        val f = Updater.download(ctx, info) { progress = it }
                        if (Updater.canInstall(ctx)) { Updater.install(ctx, f); status = "Confirm the install on the next screen." }
                        else {
                            PendingInstall.file = f
                            status = "Turn on \"Allow from this source\" for Lemy, then come back. The install starts by itself."
                            Updater.openInstallPermission(ctx)
                        }
                    } catch (e: Exception) { status = "Couldn't download: ${e.message}. Check your connection and try again." }
                    busy = false
                }
            }) { Text(if (status != null && !busy) "Try again" else "Update now") }
        },
        dismissButton = if (required) null else ({
            uk.matty77o.leanline.ui.SoftPillButton(enabled = !busy, onClick = { Updater.skip(ctx, info.build); onClose() }) { Text("Skip (${Updater.MAX_SKIPS - skips} left)") }
        })
    )
}


/** If Lemy closes unexpectedly, keep the error (on this phone only) so it can be copied and sent to fix it. */
object CrashNote {
    private fun file(ctx: android.content.Context) = java.io.File(ctx.noBackupFilesDir, "last_crash.txt")
    fun install(ctx: android.content.Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                file(app).writeText("Lemy ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${android.os.Build.VERSION.RELEASE}, " +
                    "${java.text.SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale.UK).format(java.util.Date())}\n\n" + android.util.Log.getStackTraceString(e))
            }
            prev?.uncaughtException(t, e)
        }
    }
    fun read(ctx: android.content.Context): String? = file(ctx).takeIf { it.exists() }?.readText()
    fun clear(ctx: android.content.Context) { file(ctx).delete() }
}

@Composable
private fun CrashNoteDialog() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var text by remember { mutableStateOf(CrashNote.read(ctx)) }
    val t = text ?: return
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { CrashNote.clear(ctx); text = null },
        title = { Text("Lemy closed unexpectedly") },
        text = { Text("Sorry about that. Copy the details below and send them on so it can be fixed. Nothing personal is in them.\n\n" + t.lineSequence().take(8).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall) },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
            ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Lemy crash", t))
            CrashNote.clear(ctx); text = null }) { Text("Copy details") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { CrashNote.clear(ctx); text = null }) { Text("Close") } })
}


/**
 * Frosted glass (Android 12+): draws the page behind this element, blurred, then a see-through tint on top,
 * so content softly shows through as it scrolls underneath. Older phones get a solid tint instead.
 */
@Composable
internal fun Modifier.frosted(backdrop: GraphicsLayer?, pagePos: androidx.compose.ui.geometry.Offset, tint: Color): Modifier {
    if (backdrop == null || android.os.Build.VERSION.SDK_INT < 31 || uk.matty77o.leanline.ui.LocalReducedMotion.current)
        return this.background(tint)
    var myPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val blur = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    val glass = androidx.compose.ui.graphics.rememberGraphicsLayer()
    return this
        .onGloballyPositioned { myPos = it.positionInRoot() }
        .drawBehind {
            // Only the copy of the page is blurred; the bar's own icons and labels stay sharp.
            val d = myPos - pagePos
            glass.renderEffect = androidx.compose.ui.graphics.BlurEffect(blur, blur, androidx.compose.ui.graphics.TileMode.Clamp)
            glass.clip = true
            glass.record { translate(-d.x, -d.y) { drawLayer(backdrop) } }
            drawLayer(glass)
        }
        .background(tint.copy(alpha = 0.72f))
}
