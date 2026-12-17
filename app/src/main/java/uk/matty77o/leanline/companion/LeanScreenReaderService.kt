package uk.matty77o.leanline.companion

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * User-triggered, one-shot text reader. It does not collect content from
 * accessibility events; events are used only to keep the service connected.
 */
class LeanScreenReaderService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately do not inspect event text or node trees in the background.
    }

    override fun onInterrupt() = Unit

    fun readVisibleTextOnce(): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val found = linkedSetOf<String>()
        collectText(root, found, 0)
        root.recycleIfNeeded()
        return found.toList()
    }

    private fun collectText(node: AccessibilityNodeInfo, output: MutableSet<String>, depth: Int) {
        if (depth > 24 || output.size >= 120) return
        node.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let(output::add)
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let(output::add)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, output, depth + 1)
            child.recycleIfNeeded()
        }
    }

    private fun AccessibilityNodeInfo.recycleIfNeeded() {
        @Suppress("DEPRECATION")
        recycle()
    }

    companion object {
        @Volatile private var connected: LeanScreenReaderService? = null

        fun isConnected(): Boolean = connected != null

        fun scanOnce(): List<String>? = connected?.readVisibleTextOnce()

        fun bind(service: LeanScreenReaderService?) {
            connected = service
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        bind(this)
    }

    override fun onDestroy() {
        if (connected === this) bind(null)
        super.onDestroy()
    }
}
