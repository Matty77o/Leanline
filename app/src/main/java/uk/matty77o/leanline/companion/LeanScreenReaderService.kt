package uk.matty77o.leanline.companion

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Reads the approved app's visible text only after the user taps Scan this page. */
class LeanScreenReaderService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun scanCurrentPage(): ScanSnapshot {
        val root = rootInActiveWindow ?: return ScanSnapshot(emptyList(), "No readable page found.")
        try {
            if (root.packageName?.toString() !in ALLOWED_PACKAGES)
                return ScanSnapshot(emptyList(), "Open Sainsbury's, Deliveroo, Just Eat or Uber Eats before scanning.")
            val found = linkedSetOf<String>()
            collectText(root, found, 0)
            val lines = found.map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.length in 2..180 }.take(100)
            return ScanSnapshot(lines, if (lines.isEmpty()) "This page does not expose readable text to Android." else null)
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

    override fun onServiceConnected() { super.onServiceConnected(); connected = this }
    override fun onDestroy() { if (connected === this) connected = null; super.onDestroy() }

    companion object {
        private val ALLOWED_PACKAGES = setOf("com.sainsburys.gol", "uk.co.sainsburys.groceries",
            "com.deliveroo.orderapp", "com.justeat.app.uk", "com.ubercab.eats")
        @Volatile private var connected: LeanScreenReaderService? = null
        @Volatile var lastScan: ScanSnapshot? = null
        fun isConnected(): Boolean = connected != null
        fun scanOnce(): ScanSnapshot = (connected?.scanCurrentPage()
            ?: ScanSnapshot(emptyList(), "Lean's screen reader is not connected. Enable it in Android Accessibility Settings, then return to the shopping app.")).also { lastScan = it }
    }
}

data class ScanSnapshot(val lines: List<String>, val message: String?) {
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
