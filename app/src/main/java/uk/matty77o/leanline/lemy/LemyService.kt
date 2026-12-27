package uk.matty77o.leanline.lemy

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lemy's eyes. Android delivers app-switch events from every app, but Lemy only looks at the
 * package name of those; screen text is read ONLY in supermarket apps and Uber Eats, Deliveroo and Just Eat.
 * Nothing read here is stored or sent anywhere. The only network call is an Open Food Facts search
 * for a supermarket product name, and only when you tap Lemy on a product page.
 */
class LemyService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stage: LemyStage? = null
    private var params: WindowManager.LayoutParams? = null
    private var currentApp: String? = null
    private var dismissedFor: String? = null
    private var lastScreenHash = 0
    private var lastTexts: List<ScreenText> = emptyList()
    private var lastSaidMenuHash = 0
    /** Menu items seen in this app visit, so an item page can suggest something similar but lighter. Memory only. */
    private val seenMenu = LinkedHashMap<String, MenuItem>()
    private val chains by lazy { LemyChains.all(this) }
    private val learned by lazy { LemyLearned(java.io.File(filesDir, "lemy_learned.json")) }
    private var currentChain: Chain? = null

    /** Everything Lemy knows for this place: what's on screen this visit, the chain's official list, and what he learned before. */
    private fun candidates(): List<MenuItem> {
        val c = currentChain
        val all = seenMenu.values.toList() + (c?.items.orEmpty()) + (c?.let { learned.items(it.name) }.orEmpty())
        return all.distinctBy { LemyChains.norm(it.name) }
    }
    private val analyse = Runnable { readScreen() }
    private val confirmLeave = Runnable {
        val front = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (front == null || !supported(front)) leaveApp()
    }
    private val ignorePackages = setOf("com.android.systemui", "android")
    /** Shop or takeaway name for an app, by its ID or, for other supermarkets, by its name on the phone. */
    private val shopNames = HashMap<String, String?>()
    private fun shopName(pkg: String?): String? {
        if (pkg == null) return null
        LemyBrain.apps[pkg]?.let { return it }
        return shopNames.getOrPut(pkg) {
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
                ?.let { LemyBrain.groceryByLabel(it) }
        }
    }
    private fun supported(pkg: String?) = shopName(pkg) != null
    private fun isGrocery(pkg: String?) = pkg != null && pkg !in LemyBrain.takeaways && supported(pkg)

    override fun onServiceConnected() { running = true; instance = this }

    /** Lemy pops out over whatever app is open to say something about glucose. */
    fun glucoseAlert(line: Line, onOpen: () -> Unit) {
        main.post {
            val s = showStage()
            s.sticky = true
            s.lemy.mood = line.mood
            s.lemy.emerge()
            fun away() { s.sticky = false; s.quiet(); if (currentApp == null || dismissedFor == currentApp) { s.lemy.onHidden = { removeStage() }; s.lemy.retreat() } }
            main.postDelayed({
                s.say(line, listOf("Got it" to { away() }, "Open Lemy" to { away(); onOpen() }))
            }, 900)
            // Don't stay forever: tuck away after 2 minutes if nobody answers.
            main.postDelayed({ if (s.sticky) away() }, 120_000L)
        }
    }

    override fun onDestroy() {
        running = false; instance = null
        scope.cancel()
        removeStage()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    private var lastBlockToast = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        // After a seizure: workout apps you've chosen can't be opened until the 48-hour pause ends.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != packageName &&
            runCatching { uk.matty77o.leanline.data.SeizureAppBlock.shouldBlock(this, pkg) }.getOrDefault(false)) {
            // Lemy covers it full screen and explains why (back or "Go to home screen" leaves; never back into the app).
            val now = System.currentTimeMillis()
            if (now - lastBlockToast > 1500) {
                lastBlockToast = now
                val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("That app")
                runCatching {
                    startActivity(android.content.Intent(this, SeizureBlockActivity::class.java).putExtra(SeizureBlockActivity.EXTRA_APP, label)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP))
                }.onFailure { performGlobalAction(GLOBAL_ACTION_HOME) }
            }
            return
        }
        runCatching { lockTick(pkg, event) }
        if (pkg == packageName || pkg in ignorePackages || pkg.contains("inputmethod") || pkg.contains("honeyboard") || pkg.contains("keyboard")) return
        if (!LemyPrefs.enabled(this)) { removeStage(); return }
        // Feast days: Lemy takes the day off in other apps too.
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.feastNow()) { removeStage(); return }
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (supported(pkg)) {
                    main.removeCallbacks(confirmLeave)
                    if (currentApp != pkg) enterApp(pkg)
                    scheduleRead()
                } else if (currentApp != null && event.isFullScreenWindow()) {
                    // Pop-ups, heads-up notifications and system panels also send this event. Only leave
                    // if, a moment later, the food app really isn't the app on screen any more.
                    main.removeCallbacks(confirmLeave)
                    main.postDelayed(confirmLeave, 800)
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.TYPE_VIEW_SCROLLED ->
                if (pkg == currentApp) scheduleRead()
        }
    }

    // ---------------- Lemy's exercise lock ----------------
    private var lastBounce = 0L
    /** Recent taps, scrolls and typing: proof someone is actually using the phone right now. */
    private val interactions = ArrayDeque<Long>()

    private fun noteInteraction(event: AccessibilityEvent, pkg: String) {
        val real = event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED || event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        if (!real || pkg == "com.android.systemui" || pkg.contains("aod") || pkg.contains("keyguard")) return
        val now = System.currentTimeMillis()
        interactions.addLast(now)
        while (interactions.isNotEmpty() && now - interactions.first() > 90_000L) interactions.removeFirst()
    }

    /** Screen on, phone unlocked, and at least 2 taps/scrolls/typing in the last 90 seconds. */
    private fun inUse(now: Long): Boolean {
        while (interactions.isNotEmpty() && now - interactions.first() > 90_000L) interactions.removeFirst()
        val power = getSystemService(android.os.PowerManager::class.java)
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        return power.isInteractive && !keyguard.isKeyguardLocked && interactions.size >= 2
    }
    private fun isCallApp(pkg: String) = pkg.contains("dialer") || pkg.contains("incall") || pkg.contains("telecom") ||
        pkg == "com.android.phone" || pkg.contains("emergency") || pkg.contains("sos")

    private fun showLock() {
        runCatching {
            startActivity(android.content.Intent(this, uk.matty77o.leanline.lock.LockActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    /** Runs on every screen change: starts a lock when one is due, and keeps you on the lock screen until it's done. */
    private fun lockTick(pkg: String, event: AccessibilityEvent) {
        val L = uk.matty77o.leanline.lock.LockPrefs
        if (!L.enabled(this)) return
        noteInteraction(event, pkg)
        val now = System.currentTimeMillis()
        // After a seizure or during a hypo: no exercise lock at all. Clear one that's set so it can't keep bouncing.
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(this, now)) { if (L.locked(this)) L.unlock(this); if (L.nextAt(this) <= now) L.postpone(this, 30); return }
        if (isCallApp(pkg)) { L.allowEmergency(this, 10); return }   // calls always get through
        if (L.locked(this)) {
            // Low (or under 5 and falling) while locked: let them out straight away, no exercise needed.
            if (!LemyPrefs.glucoseOkForExercise(this, now)) { L.unlock(this); L.postpone(this, 60); return }
            if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            if (pkg == packageName || pkg == "com.android.systemui" || now < L.emergencyUntil(this)) return
            if (now - lastBounce > 800) { lastBounce = now; showLock() }
            return
        }
        // High (over 10.1): bring the next lock forward, but never more than once an hour.
        if (LemyPrefs.glucoseGate(this, now) == uk.matty77o.leanline.engine.GlucoseGate.Gate.BOOST &&
            now - L.lastAt(this) >= 60 * 60_000L && L.nextAt(this) > now && L.inWindow(now)) L.dueNow(this, now)
        if (now < L.nextAt(this)) return
        // Only when you're actually using the phone: not when a notification lights it up on the table.
        if (!inUse(now)) return
        if (!uk.matty77o.leanline.lock.LockPrefs.inWindow(now)) { L.scheduleNext(this, now); return }
        if (now < L.emergencyUntil(this)) return
        if (pkg == "com.android.systemui" || pkg.contains("aod") || pkg.contains("keyguard")) return
        if (!LemyPrefs.glucoseOkForExercise(this, now)) { L.postpone(this, 30); return }
        // Only at home (if that's switched on): try again in 30 minutes when you're out.
        if (uk.matty77o.leanline.move.HomePlace.awayNow(this)) { L.postpone(this, 30); return }
        L.lockNow(this)
        showLock()
    }

    /** Ignore pop-ups and dialogs from other apps; only a real app switch sends Lemy home. */
    private fun AccessibilityEvent.isFullScreenWindow(): Boolean {
        val cls = className?.toString() ?: return true
        return !(cls.contains("Dialog") || cls.contains("PopupWindow") || cls.contains("Toast"))
    }

    private fun enterApp(pkg: String) {
        currentApp = pkg
        lastScreenHash = 0; lastSaidMenuHash = 0
        seenMenu.clear()
        currentChain = null
        if (dismissedFor == pkg) return
        dismissedFor = null
        val s = showStage()
        main.postDelayed({
            s.lemy.emerge()
            main.postDelayed({ s.say(CalorieQuiet.filter(this, LemyBrain.greeting(shopName(pkg) ?: "here", LemyPrefs.snapshot(this)))) }, 1150)
        }, 500)
    }

    private fun leaveApp() {
        val pkg = currentApp ?: return
        currentApp = null
        if (dismissedFor != pkg) dismissedFor = null
        main.removeCallbacks(analyse)
        stage?.let { s ->
            s.quiet()
            s.lemy.onHidden = { removeStage() }
            s.lemy.retreat()
        }
    }

    private fun scheduleRead() {
        main.removeCallbacks(analyse)
        main.postDelayed(analyse, 1400)
    }

    /** Collect visible text in reading order (top to bottom, left to right). */
    private fun collect(): List<ScreenText> {
        val root = rootInActiveWindow ?: return emptyList()
        val pkg = root.packageName?.toString()
        if (!supported(pkg)) return emptyList()
        if (pkg != currentApp) currentApp = pkg
        val out = mutableListOf<Triple<Int, Int, String>>()
        val r = Rect()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || out.size > 400) return
            if (n.isPassword) return
            if (n.isVisibleToUser) {
                // Visible text only. Hidden labels on icons and buttons ("Navigate up", "Share") aren't food.
                val cls = n.className?.toString().orEmpty()
                val iconLike = cls.contains("Image") || (n.text == null && n.isClickable)
                val t = (n.text ?: if (iconLike) null else n.contentDescription)?.toString()?.trim()
                if (!t.isNullOrEmpty() && t.length < 300) { n.getBoundsInScreen(r); out += Triple(r.top, r.left, t) }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out.sortedWith(compareBy({ it.first / 12 }, { it.second })).map { ScreenText(it.third, it.first) }
    }

    private fun readScreen() {
        val pkg = currentApp ?: return
        val s = stage ?: return
        if (s.lemy.phase != LemyView.Phase.OUT) { scheduleRead(); return }
        val texts = runCatching { collect() }.getOrDefault(emptyList())
        val hash = texts.joinToString("|") { it.text }.hashCode()
        if (hash == lastScreenHash) return
        lastScreenHash = hash
        lastTexts = texts
        lastSeen = texts.joinToString("\n") { it.text }
        if (isGrocery(pkg)) return // products are looked up when you tap Lemy
        val pageNow = LemyBrain.itemPage(texts)
        remember(texts, pageNow?.title)
        pageNow?.let { page ->
            val h = (page.title + page.options.joinToString { it.name }).hashCode()
            if (h != lastSaidMenuHash) { lastSaidMenuHash = h; if (CalorieQuiet.on(this)) s.say(CalorieQuiet.restLine) else s.say(LemyBrain.itemLine(page, LemyPrefs.snapshot(this), candidates()), logButtons(page)) }
            return
        }
        // Menu lists and scrolling: stay quiet, just remember the calories for swaps later. Tap him to hear about the list.
    }

    /** "Log it" buttons for an item page: one per size choice, or the item (one / the whole pack). */
    private fun logButtons(page: LemyBrain.ItemPage): List<Pair<String, () -> Unit>> {
        val app = shopName(currentApp) ?: "takeaway"
        val choices = LemyBrain.logChoices(page)
        if (choices.isEmpty()) {
            // No calories on the menu: estimate from UK food data instead (dish name, any size like 12", and the description).
            val texts = runCatching { collect().map { it.text.trim() } }.getOrDefault(emptyList())
            val desc = texts.firstOrNull { t -> t != page.title && !t.contains("£") && t.count { it == ',' } >= 1 && t.split(' ').size >= 4 }
            val size = texts.firstOrNull { Regex("""^\d{1,2}\s*(?:"|”|inch)""").containsMatchIn(it) }
            val dish = page.title + (size?.let { ", ${it.trim()}" } ?: "")
            return listOf("Estimate it" to { uk.matty77o.leanline.ui.screens.PhotoMealActivity.takeaway(this, dish, desc) })
        }
        return choices.map { c -> "Log ${c.label} (${String.format(java.util.Locale.UK, "%,d", c.kcal)})" to { logTakeaway(c.name, c.kcal, app) } }
    }

    private fun logTakeaway(name: String, kcal: Int, app: String) {
        val ctx = applicationContext
        scope.launch(Dispatchers.IO) {
            val meal = uk.matty77o.leanline.ui.mealForNow()
            uk.matty77o.leanline.data.LeanDb.get(ctx).dao().insertLog(uk.matty77o.leanline.data.FoodLogEntity(
                epochDay = uk.matty77o.leanline.data.Dates.today(), minuteOfDay = uk.matty77o.leanline.data.Dates.nowMinute(),
                meal = meal.name, foodId = null, name = "$name · $app (takeaway)", grams = 1.0,
                kcal = kcal.toDouble(), protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0))
            LemyPrefs.addEaten(ctx, kcal.toDouble())
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                stage?.say(Line("Logged $name (${String.format(java.util.Locale.UK, "%,d", kcal)} kcal) in ${meal.name.lowercase()}. " +
                    "Only calories are shown here, so carbs and the rest aren't counted for it.", Mood.HAPPY))
            }
        }
    }

    private fun remember(texts: List<ScreenText>, title: String? = null) {
        LemyChains.detect(texts, chains, title)?.let { currentChain = it }
        val items = LemyBrain.menuItems(texts)
        items.forEach { seenMenu[it.name.lowercase()] = it }
        currentChain?.let { learned.learn(it.name, items) }
        while (seenMenu.size > 300) seenMenu.remove(seenMenu.keys.first())
    }

    /** Tap: tell me about this screen. */
    private fun onTap() {
        val s = stage ?: return
        val texts = runCatching { collect() }.getOrDefault(emptyList()).ifEmpty { lastTexts }
        val pkg = currentApp ?: return
        lastSeen = texts.joinToString("\n") { it.text }
        if (isGrocery(pkg)) {
            val title = LemyBrain.productTitle(texts)
            if (title == null) { s.say(LemyBrain.idle()); return }
            val per100 = LemyBrain.per100(texts)
            s.say(Line("Hang on, checking $title against everything like it on Open Food Facts…", Mood.CHEEKY))
            scope.launch {
                fun g(f: uk.matty77o.leanline.net.FoundProduct) =
                    LemyBrain.Grocery(f.name, f.brand, f.kcal ?: 0.0, f.categories, f.nutritionPer100ml)
                // 1) find this product on Open Food Facts, 2) look at other products in its exact category, 3) lighter ones.
                val found = runCatching { uk.matty77o.leanline.net.OpenFoodFacts.searchUk(LemyBrain.searchTerms(title)) }
                val results = found.getOrDefault(emptyList()).filter { it.kcal != null }.map(::g)
                // The nutrition label on screen, if showing, beats the database figure.
                val ref = LemyBrain.bestMatch(title, results)?.let { r -> if (per100 != null) r.copy(kcal = per100.toDouble()) else r }
                val cat = ref?.let { LemyBrain.category(it) }
                val sameKind = if (cat != null) runCatching { uk.matty77o.leanline.net.OpenFoodFacts.categoryUk(cat) }.getOrDefault(emptyList()).map(::g)
                    else emptyList()
                val alts = if (ref != null) LemyBrain.lighterGroceries(ref, sameKind + results.filter { r -> cat != null && cat in r.categories }, title) else emptyList()
                stage?.say(CalorieQuiet.filter(this@LemyService, LemyBrain.groceryLine(title, ref, alts, offline = found.isFailure)))
            }
            return
        }
        val page = LemyBrain.itemPage(texts)
        remember(texts, page?.title)
        page?.let { if (CalorieQuiet.on(this)) s.say(CalorieQuiet.restLine) else s.say(LemyBrain.itemLine(it, LemyPrefs.snapshot(this), candidates()), logButtons(it)); return }
        val items = LemyBrain.menuItems(texts)
        val line = when {
            items.isNotEmpty() -> LemyBrain.takeaway(shopName(pkg) ?: "", items, LemyPrefs.snapshot(this))
            texts.any { it.text.contains("£") } -> LemyBrain.noCalories(shopName(pkg) ?: "")
            else -> null
        } ?: LemyBrain.idle()
        s.say(CalorieQuiet.filter(this, line))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showStage(): LemyStage {
        stage?.let { return it }
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val s = LemyStage(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            y = LemyPrefs.offsetY(this@LemyService, resources.displayMetrics.density)
        }
        // Tap = talk, drag = move up/down, long-press = back in the cave until next time.
        var downY = 0f; var startY = 0; var moved = false; var downAt = 0L
        val longPress = Runnable {
            if (!moved) {
                dismissedFor = currentApp
                s.say(LemyBrain.goodbye())
                main.postDelayed({ s.quiet(); s.lemy.onHidden = { removeStage() }; s.lemy.retreat() }, 1500)
            }
        }
        s.lemy.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; startY = lp.y; moved = false; downAt = System.currentTimeMillis(); main.postDelayed(longPress, 650) }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - downY
                    if (abs(dy) > 12 * resources.displayMetrics.density) { moved = true; main.removeCallbacks(longPress) }
                    if (moved) {
                        lp.y = (startY - dy).toInt().coerceIn(0, resources.displayMetrics.heightPixels - 300)
                        runCatching { wm.updateViewLayout(s, lp) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    if (moved) LemyPrefs.saveOffsetY(this, lp.y)
                    else if (System.currentTimeMillis() - downAt < 600 && e.actionMasked == MotionEvent.ACTION_UP) onTap()
                }
            }
            true
        }
        runCatching { wm.addView(s, lp) }.onFailure { return s }
        stage = s; params = lp
        return s
    }

    private fun removeStage() {
        val s = stage ?: return
        stage = null
        runCatching { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(s) }
    }

    companion object {
        @Volatile var instance: LemyService? = null
        @Volatile var running = false
            private set
        /** What Lemy last read (memory only, never saved), so you can copy it from the Lemy page if he gets confused. */
        @Volatile var lastSeen: String = ""
    }
}
