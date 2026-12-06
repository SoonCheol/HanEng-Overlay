package io.github.sooncheol.hanengoverlay

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView

class LanguageOverlayService : AccessibilityService() {
    private val language = LanguageState()
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private var badge: TextView? = null
    private var connected = false
    private var receiverRegistered = false
    private val refresh = Runnable { syncFocus() }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                language.resetPending()
                handler.removeCallbacks(refresh)
                hideBadge()
            } else scheduleRefresh(0)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        language.resetPending()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(screenReceiver, filter)
            receiverRegistered = true
        }
        scheduleRefresh(0)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No event text, package names, typed characters or passwords are read or logged.
        if (event == null || !connected) return
        // Don't postpone forever when a screen continuously emits content-change events.
        if (!handler.hasCallbacksCompat(refresh)) handler.postDelayed(refresh, 60)
        else if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) scheduleRefresh(40)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Track recognized switch presses even while hidden; never consume a key.
        val otherModifiers = event.metaState and (
            KeyEvent.META_SHIFT_MASK or KeyEvent.META_CTRL_MASK or KeyEvent.META_META_MASK or
                KeyEvent.META_ALT_LEFT_ON or KeyEvent.META_SYM_ON or KeyEvent.META_FUNCTION_ON
            ) != 0
        val changed = when (event.action) {
            KeyEvent.ACTION_DOWN -> language.onKeyDown(event.keyCode, event.repeatCount,
                event.deviceId, event.downTime, otherModifiers)
            KeyEvent.ACTION_UP -> language.onKeyUp(event.keyCode, event.deviceId,
                event.downTime, event.isCanceled, otherModifiers)
            else -> false
        }
        if (changed) {
            updateBadgeLabel()
            scheduleRefresh(0)
        }
        return false
    }

    private fun Handler.hasCallbacksCompat(runnable: Runnable): Boolean =
        if (Build.VERSION.SDK_INT >= 29) hasCallbacks(runnable) else false

    private fun scheduleRefresh(delay: Long) {
        handler.removeCallbacks(refresh)
        if (connected) handler.postDelayed(refresh, delay)
    }

    private fun syncFocus() {
        handler.removeCallbacks(refresh)
        if (!connected || !power.isInteractive || keyguard.isKeyguardLocked || !Settings.canDrawOverlays(this)) {
            hideBadge()
            return
        }
        if (hasEditableInputFocus()) showBadge() else hideBadge()
        // Re-check while visible to catch blur even if an app misses a focus event.
        if (badge != null) handler.postDelayed(refresh, 350)
    }

    private fun hasEditableInputFocus(): Boolean {
        // Use input focus, not accessibility focus. Reject focused non-app windows.
        val currentWindows = windows
        try {
            val focused = currentWindows.firstOrNull { it.isFocused }
            if (focused != null && focused.type != AccessibilityWindowInfo.TYPE_APPLICATION) return false
            val root = if (focused != null) focused.root else rootInActiveWindow
            if (root == null) return false
            try {
                val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
                try { return node.isFocused && node.isEditable && node.isEnabled && node.isVisibleToUser }
                finally { recycleNode(node) }
            } finally { recycleNode(root) }
        } finally {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) currentWindows.forEach { it.recycle() }
        }
    }

    @Suppress("DEPRECATION")
    private fun recycleNode(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < 33) node.recycle()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    private fun showBadge() {
        if (badge != null) return
        val view = TextView(this).apply {
            gravity = Gravity.CENTER
            text = language.label
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(0xD9262B32.toInt())
                cornerRadius = dp(9).toFloat()
            }
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener {
                language.toggle()
                updateBadgeLabel()
                scheduleRefresh(0)
            }
        }
        val params = WindowManager.LayoutParams(
            dp(48), dp(36), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.RIGHT
            x = dp(12)
            y = dp(12)
        }
        try {
            wm.addView(view, params)
            badge = view
            updateBadgeLabel()
        } catch (_: SecurityException) { /* Permission revoked during addView. */ }
        catch (_: WindowManager.BadTokenException) { /* Window unavailable. */ }
    }

    private fun updateBadgeLabel() {
        badge?.apply {
            text = language.label
            contentDescription = getString(R.string.badge_desc, language.label)
        }
    }

    private fun hideBadge() {
        val view = badge ?: return
        badge = null
        try { wm.removeViewImmediate(view) } catch (_: IllegalArgumentException) { /* Already detached. */ }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideBadge()
        scheduleRefresh(0)
    }

    override fun onInterrupt() {
        language.resetPending()
        handler.removeCallbacks(refresh)
        hideBadge()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    private fun stopOverlay() {
        connected = false
        language.resetPending()
        handler.removeCallbacksAndMessages(null)
        hideBadge()
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
    }
}
