package com.example.autoreturn

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoReturnService : AccessibilityService() {

    private var lastTapTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isAutoEnabled) return
        val root = rootInActiveWindow ?: return
        val targetNode = findReviveNode(root) ?: return

        val now = System.currentTimeMillis()
        if (now - lastTapTime < GameConfig.DEFAULT_CHECK_INTERVAL_MS) return

        val rect = Rect()
        targetNode.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
            lastTapTime = now
        }
    }

    private fun findReviveNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (GameConfig.REVIVE_KEYWORDS.any { text.contains(it) || desc.contains(it) }) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findReviveNode(child)
            if (match != null) return match
        }
        return null
    }

    fun tapAt(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) instance = null
    }

    companion object {
        @Volatile
        var instance: AutoReturnService? = null
        @Volatile
        var isAutoEnabled: Boolean = false
    }
}
