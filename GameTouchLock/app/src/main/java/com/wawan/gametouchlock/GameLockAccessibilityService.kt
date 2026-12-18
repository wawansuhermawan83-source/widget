package com.wawan.gametouchlock

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class GameLockAccessibilityService : AccessibilityService() {
    private var blocker: View? = null
    private lateinit var wm: WindowManager
    private val gamePackages = setOf("com.tencent.ig", "com.pubg.imobile")

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg in gamePackages) showBlocker() else hideBlocker()
    }

    private fun showBlocker() {
        if (blocker != null) return
        val view = View(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setOnTouchListener { _, e -> e.action != MotionEvent.ACTION_OUTSIDE }
        }
        val height = (32 * resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
        }
        try {
            wm.addView(view, params)
            blocker = view
        } catch (_: Exception) { blocker = null }
    }

    private fun hideBlocker() {
        blocker?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        blocker = null
    }

    override fun onInterrupt() { hideBlocker() }
    override fun onDestroy() { hideBlocker(); super.onDestroy() }
}
