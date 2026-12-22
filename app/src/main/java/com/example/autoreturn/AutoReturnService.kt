package com.example.autoreturn

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoReturnService : AccessibilityService() {

    private var lastTapTime = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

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

    fun tapAt(x: Float, y: Float, onResult: ((Boolean) -> Unit)? = null) {
        val now = System.currentTimeMillis()
        if (now - lastTapTime < GameConfig.DEFAULT_CHECK_INTERVAL_MS) {
            onResult?.invoke(false)
            return
        }
        lastTapTime = now

        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult?.invoke(true) }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult?.invoke(false) }
                }
            },
            null
        )

        if (!dispatched) {
            mainHandler.post { onResult?.invoke(false) }
        }
    }

    fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 700L,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult?.invoke(true) }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    mainHandler.post { onResult?.invoke(false) }
                }
            },
            null
        )

        if (!dispatched) {
            mainHandler.post { onResult?.invoke(false) }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        if (instance == this) instance = null
    }

    companion object {
        @Volatile
        var instance: AutoReturnService? = null
        @Volatile
        var isAutoEnabled: Boolean = false
    }
}
