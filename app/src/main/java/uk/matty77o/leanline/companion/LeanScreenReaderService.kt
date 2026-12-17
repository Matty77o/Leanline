package uk.matty77o.leanline.companion

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Build
import android.view.Display
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.CoFidDatabase

/** Reads the approved app's visible text only after the user taps Scan this page. */
class LeanScreenReaderService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun scanCurrentPage(): ScanSnapshot {
        val root = rootInActiveWindow ?: return ScanSnapshot(emptyList(), "No readable page found.")
        try {
            val activePackage = root.packageName?.toString()
            if (activePackage !in ALLOWED_PACKAGES)
                return ScanSnapshot(emptyList(), "Open Sainsbury's, Deliveroo, Just Eat or Uber Eats before scanning.")
            val found = linkedSetOf<String>()
            collectText(root, found, 0)
            val lines = found.map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.length in 2..180 }.take(100)
            return ScanSnapshot(lines, if (lines.isEmpty()) "This page does not expose readable text to Android." else null,
                platform = when (activePackage) {
                    "com.deliveroo.orderapp" -> "Deliveroo"
                    "com.justeat.app.uk" -> "Just Eat"
                    "com.ubercab.eats" -> "Uber Eats"
                    else -> "Sainsbury's"
                })
        } finally {
            recycleNode(root)
        }
    }

    private fun collectText(node: AccessibilityNodeInfo, output: MutableSet<String>, depth: Int) {
        if (depth > 22 || output.size >= 160) return
        node.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let(output::add)
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let(output::add)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try { collectText(child, output, depth + 1) }
            finally { recycleNode(child) }
        }
    }

    @Suppress("DEPRECATION")
    private fun recycleNode(node: AccessibilityNodeInfo) { node.recycle() }

    /** Screenshot OCR runs only after the user taps Lean's cave. Every callback is guarded
     * because an exception inside an asynchronous ML Kit callback would otherwise crash
     * the whole app process (outside the caller's try/catch). */
    fun scanScreenshotOnce(onComplete: (() -> Unit)? = null) {
        var completed = false
        fun finish() { if (!completed) { completed = true; runCatching { onComplete?.invoke() } } }
        fun fallback(message: String) {
            val readable = runCatching { scanCurrentPage() }.getOrNull()
            publish((readable ?: lastScan ?: ScanSnapshot(emptyList(), message)).copy(message = message))
            finish()
        }
        try {
            if (Build.VERSION.SDK_INT < 30) {
                fallback("Screenshot OCR needs Android 11 or newer; visible-text scan remains available.")
                return
            }
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    var bitmap: Bitmap? = null
                    var recognizer: com.google.mlkit.vision.text.TextRecognizer? = null
                    try {
                        val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        if (hardware == null) {
                            result.hardwareBuffer.close()
                            fallback("Screenshot unavailable; showing readable page text.")
                            return
                        }
                        // Copy while the HardwareBuffer is still open. Closing it before
                        // copy() can invalidate the wrapped bitmap and crash on tap.
                        bitmap = try { hardware.copy(Bitmap.Config.ARGB_8888, false) }
                            finally {
                                runCatching { hardware.recycle() }
                                runCatching { result.hardwareBuffer.close() }
                            }
                        if (bitmap == null) { fallback("Screenshot unavailable; showing readable page text."); return }
                        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        recognizer.process(InputImage.fromBitmap(bitmap!!, 0))
                            .addOnSuccessListener { visionText ->
                                try {
                                    val lines = visionText.textBlocks.flatMap { block -> block.lines.map { it.text } }
                                    runCatching { scanOnce(applicationContext, lines) }
                                        .onFailure { publish(ScanSnapshot(emptyList(), "Lean couldn't process the scanned page. Try again.")) }
                                } catch (_: Exception) {
                                    publish(ScanSnapshot(emptyList(), "Lean couldn't process the scanned page. Try again."))
                                } finally {
                                    runCatching { bitmap?.recycle() }; runCatching { recognizer?.close() }; finish()
                                }
                            }
                            .addOnFailureListener {
                                runCatching { bitmap?.recycle() }; runCatching { recognizer?.close() }
                                fallback("OCR couldn't read this screen; showing accessible text where available.")
                            }
                    } catch (_: Exception) {
                        runCatching { bitmap?.recycle() }; runCatching { recognizer?.close() }
                        runCatching { result.hardwareBuffer.close() }
                        fallback("Screenshot scanning failed; showing accessible text where available.")
                    }
                }
                override fun onFailure(errorCode: Int) {
                    fallback("Android blocked screenshot capture on this screen; showing accessible text where available.")
                }
            })
        } catch (_: Exception) {
            fallback("Screenshot scanning is unavailable; showing accessible text where available.")
        }
    }
    override fun onServiceConnected() { super.onServiceConnected(); connected = this }
    override fun onDestroy() { if (connected === this) connected = null; super.onDestroy() }

    companion object {
        private val ALLOWED_PACKAGES = setOf("com.sainsburys.gol", "uk.co.sainsburys.groceries",
            "com.deliveroo.orderapp", "com.justeat.app.uk", "com.ubercab.eats")
        @Volatile private var connected: LeanScreenReaderService? = null
        private val _scanResults = MutableStateFlow<ScanSnapshot?>(null)
        val scanResults: StateFlow<ScanSnapshot?> = _scanResults.asStateFlow()
        @Volatile var lastScan: ScanSnapshot? = null
            private set
        private fun publish(snapshot: ScanSnapshot) { lastScan = snapshot; _scanResults.value = snapshot }
        fun clearScan() { lastScan = null; _scanResults.value = null }
        fun isConnected(): Boolean = connected != null
        fun scanPageAndOcr(context: android.content.Context, onComplete: (() -> Unit)? = null) {
            // A database/OCR problem must never crash the overlay or strand the user
            // in the delivery app. Keep the scan explicitly user-triggered.
            try {
                scanOnce(context)
            } catch (error: Exception) {
                publish(ScanSnapshot(emptyList(), "Lean couldn't finish the scan (" + error.javaClass.simpleName + "). Reopen Lean and try again."))
            }
            val service = connected
            if (service == null) { onComplete?.invoke(); return }
            try {
                service.scanScreenshotOnce(onComplete)
            } catch (error: Exception) {
                publish(ScanSnapshot(lastScan?.lines.orEmpty(), "Screenshot scanning failed (" + error.javaClass.simpleName + "); any readable page text is still shown."))
                onComplete?.invoke()
            }
        }
        fun scanOnce(context: android.content.Context, ocrLines: List<String>? = null): ScanSnapshot {
            val base = runCatching { connected?.scanCurrentPage() }.getOrNull()
                ?: ScanSnapshot(emptyList(), if (connected == null)
                    "Lean's screen reader is not connected. Enable it in Android Accessibility Settings, then return to the shopping app."
                else "The shopping page text could not be read; screenshot text is being checked.")
            val extracted = if (ocrLines.isNullOrEmpty()) base else
                base.copy(lines = (base.lines + ocrLines).distinct(), message = null)

            var lookupProblem: String? = null
            val lookup = runCatching {
                runBlocking(Dispatchers.IO) {
                    val dao = runCatching { LeanDb.get(context.applicationContext).dao() }
                        .onFailure { lookupProblem = it.javaClass.simpleName }
                        .getOrNull()
                    val matches = if (dao == null) emptyList() else {
                        val found = mutableListOf<LocalFoodMatch>()
                        for (candidate in extracted.productCandidates) {
                            val words = candidate.split(Regex("[^A-Za-z0-9]+")).filter { it.length >= 3 }.take(7)
                            val query = words.take(4).joinToString(" ")
                            if (query.isNotBlank()) {
                                val foods = try {
                                    dao.searchLocal(query)
                                } catch (error: Exception) {
                                    lookupProblem = error.javaClass.simpleName
                                    emptyList()
                                }
                                for (food in foods) {
                                    val haystack = (food.name + " " + food.brand).lowercase()
                                    val overlap = words.count { haystack.contains(it.lowercase()) }.toDouble() / words.size.coerceAtLeast(1)
                                    if (overlap >= 0.60) found += LocalFoodMatch(food.name, food.brand, food.kcal, food.carbs,
                                        food.protein, food.fat, food.fibre, (overlap * 100).toInt(), food.reliability)
                                }
                            }
                        }
                        found.distinctBy { it.name.lowercase() }.sortedByDescending { it.confidence }.take(8)
                    }

                    fun cofidSearch(query: String, limit: Int) =
                        runCatching { CoFidDatabase.search(context.applicationContext, query, limit) }
                            .onFailure { if (lookupProblem == null) lookupProblem = it.javaClass.simpleName }
                            .getOrDefault(emptyList())

                    val takeaway = extracted.takeawayDishCandidates.flatMap { dish ->
                        val direct = cofidSearch(dish, 5)
                        val fallback = if (direct.isEmpty()) {
                            val keywords = dish.split(Regex("[^A-Za-z0-9]+"))
                                .filter { it.length >= 4 && it.lowercase() !in setOf("with", "from", "meal", "large", "small", "regular") }
                                .take(2)
                            if (keywords.isEmpty()) emptyList() else cofidSearch(keywords.last(), 8)
                        } else emptyList()
                        (direct + fallback).map { food ->
                            TakeawayDishMatch(dish, food.name, food.kcal, food.carbs, food.protein, food.fat, food.fibre, food.code)
                        }
                    }.distinctBy { it.menuName.lowercase() + "|" + it.cofidCode }.take(10)
                    val generic = if (matches.isEmpty() && takeaway.isEmpty()) extracted.productCandidates.flatMap { candidate ->
                        val words = candidate.split(Regex("[^A-Za-z0-9]+"))
                            .filter { it.length >= 3 && it.lowercase() !in setOf("fresh", "pack", "with", "and", "the", "large", "small") }.take(4)
                        if (words.isEmpty()) emptyList() else cofidSearch(words.joinToString(" "), 5)
                            .map { food -> GenericFoodMatch(food.name, food.kcal, food.carbs, food.protein, food.fat, food.fibre, food.code) }
                    }.distinctBy { it.code }.take(5) else emptyList()
                    Triple(matches, generic, takeaway)
                }
            }.getOrElse {
                lookupProblem = it.javaClass.simpleName
                Triple(emptyList(), emptyList(), emptyList())
            }

            val officialMatches = runCatching { RestaurantNutritionCatalog.match(extracted.lines) }
                .getOrDefault(emptyList())
            val message = extracted.message ?: lookupProblem?.let {
                "Page text was scanned, but food matching is temporarily unavailable ($it). You can still review the scanned text."
            }
            return extracted.copy(message = message, localMatches = lookup.first, genericMatches = lookup.second,
                takeawayMatches = if (officialMatches.isNotEmpty()) emptyList() else lookup.third,
                officialMenuMatches = officialMatches).also(::publish)
        }
    }
}

data class LocalFoodMatch(val name: String, val brand: String, val kcal: Double, val carbs: Double, val protein: Double, val fat: Double, val fibre: Double, val confidence: Int, val source: String)
data class GenericFoodMatch(val name: String, val kcal: Double, val carbs: Double, val protein: Double, val fat: Double, val fibre: Double?, val code: String)
data class TakeawayDishMatch(val menuName: String, val referenceFood: String, val kcal: Double, val carbs: Double, val protein: Double, val fat: Double, val fibre: Double?, val cofidCode: String)

data class ScanSnapshot(val lines: List<String>, val message: String?, val localMatches: List<LocalFoodMatch> = emptyList(), val genericMatches: List<GenericFoodMatch> = emptyList(), val takeawayMatches: List<TakeawayDishMatch> = emptyList(), val platform: String = "Supported app", val officialMenuMatches: List<OfficialMenuNutrition> = emptyList()) {
    val takeawayDishCandidates: List<String> get() {
        val dishWords = listOf("chicken", "beef", "pork", "lamb", "fish", "chips", "pizza", "burger", "kebab", "curry", "tikka", "masala", "biryani", "noodle", "rice", "wrap", "sandwich", "salad", "sushi", "ramen", "soup", "pasta", "lasagne", "fries", "wings", "doner", "gyro", "falafel", "shawarma", " fajita", "taco", "burrito", "quesadilla", "paneer", "korma", "vindaloo", "pad thai")
        return lines.filter { line ->
            val s = line.lowercase()
            s.length in 5..110 && dishWords.any { s.contains(it.trim()) } &&
                !s.contains("kcal") && !s.contains("carbohydrate") && !s.contains("protein")
        }.distinct().take(12)
    }
    val nutritionLines: List<String> get() = lines.filter {
        val s = it.lowercase()
        listOf("kcal", "kj", "carbohydrate", "protein", "fat", "fibre", "saturates", "sugars", "salt").any(s::contains)
    }.take(20)
    val priceLines: List<String> get() = lines.filter { it.contains("£") }.take(12)
    val productCandidates: List<String> get() = lines.filter { line ->
        val s = line.lowercase()
        line.length in 4..90 && !line.contains("£") &&
            !listOf("kcal", "carbohydrate", "protein", "fibre", "saturates", "sugars", "salt", "basket", "checkout", "delivery").any(s::contains)
    }.take(15)
}
