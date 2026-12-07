package io.github.sooncheol.hanengoverlay

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.database.ContentObserver
import android.view.inputmethod.InputMethodManager
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.view.Display
import android.util.Log
import android.os.SystemClock
import kotlin.math.roundToInt
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class LanguageOverlayService : AccessibilityService() {
    private val ime by lazy { getSystemService(InputMethodManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    // A visual window context for the overlay and its window metrics on Android 11+.
    private val overlayContext: Context by lazy {
        if (Build.VERSION.SDK_INT >= 30) {
            val display = requireNotNull(getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY))
            createDisplayContext(display).createWindowContext(
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else this
    }
    private val wm by lazy { overlayContext.getSystemService(WindowManager::class.java) }
    private var retryBadgeAfter = 0L
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val preferences by lazy { getSharedPreferences("overlay", MODE_PRIVATE) }
    private var badge: FlagBadgeView? = null
    private var connected = false
    private var receiverRegistered = false
    private val refresh = Runnable { syncFocus() }
    private var observerRegistered = false
    private val imeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) { scheduleRefresh(0) }
    }
    @Suppress("DEPRECATION")
    private fun currentLanguage(): InputLanguage? = try {
        val subtype = ime.currentInputMethodSubtype
        InputLanguage.fromSubtype(subtype?.languageTag, subtype?.locale, subtype?.mode)
    } catch (_: RuntimeException) { null }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                handler.removeCallbacks(refresh)
                hideBadge()
            } else scheduleRefresh(0)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        if (!observerRegistered) {
            try {
                for (key in listOf("selected_input_method_subtype", Settings.Secure.DEFAULT_INPUT_METHOD)) {
                    contentResolver.registerContentObserver(Settings.Secure.getUriFor(key), false, imeObserver)
                }
                observerRegistered = true
            } catch (e: RuntimeException) {
                try { contentResolver.unregisterContentObserver(imeObserver) } catch (_: RuntimeException) {}
                Log.w("HanEngOverlay", "IME observer unavailable; using polling", e)
            }
        }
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

    // Read-only IME state; no keyboard event filtering or synthetic language switching.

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
        val focused = hasEditableInputFocus()
        val actual = if (focused) currentLanguage() else null
        if (actual != null) {
            showBadge(actual)
            updateBadgeLabel(actual)
        } else hideBadge()
        // Keep checking while focused, even if the language is temporarily unknown.
        if (focused) handler.postDelayed(refresh, 200)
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

    // Coordinates relative to the available area, not the physical screen.
    @Suppress("DEPRECATION")
    private fun availableTravel(size: Int): Point {
        fun displayExtent(): Point = Point().also { wm.defaultDisplay.getSize(it) }
        val extent = if (Build.VERSION.SDK_INT >= 30) {
            try {
                val metrics = wm.currentWindowMetrics
                val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                Point(metrics.bounds.width() - insets.left - insets.right,
                    metrics.bounds.height() - insets.top - insets.bottom)
            } catch (e: RuntimeException) {
                Log.w("HanEngOverlay", "Window metrics unavailable; using display size", e)
                displayExtent()
            }
        } else displayExtent()
        return Point((extent.x - size).coerceAtLeast(0), (extent.y - size).coerceAtLeast(0))
    }

    private fun showBadge(actual: InputLanguage) {
        if (badge != null || SystemClock.uptimeMillis() < retryBadgeAfter) return
        try {
            createAndAttachBadge(actual)
        } catch (e: RuntimeException) {
            // Includes failures during context, metrics, view creation and addView.
            retryBadgeAfter = SystemClock.uptimeMillis() + 3000
            Log.e("HanEngOverlay", "Could not show language badge", e)
            hideBadge()
        }
    }

    private fun createAndAttachBadge(actual: InputLanguage) {
        val size = dp(60)
        val travel = availableTravel(size)
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 30) {
                setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                setFitInsetsIgnoringVisibility(true)
            }
            x = if (preferences.contains("position_x")) {
                (preferences.getFloat("position_x", 1f).coerceIn(0f, 1f) * travel.x).roundToInt()
            } else (travel.x - dp(12)).coerceAtLeast(0)
            y = if (preferences.contains("position_y")) {
                (preferences.getFloat("position_y", 0f).coerceIn(0f, 1f) * travel.y).roundToInt()
            } else dp(12).coerceAtMost(travel.y)
        }
        val view = FlagBadgeView(overlayContext).apply {
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable = false
            isLongClickable = false
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var initialX = 0
        var initialY = 0
        var dragging = false
        var active = false
        fun savePosition() {
            val limits = try { availableTravel(size) } catch (e: RuntimeException) {
                Log.w("HanEngOverlay", "Could not save badge position", e)
                return
            }
            preferences.edit()
                .putFloat("position_x", if (limits.x == 0) 0f else (params.x.toFloat() / limits.x).coerceIn(0f, 1f))
                .putFloat("position_y", if (limits.y == 0) 0f else (params.y.toFloat() / limits.y).coerceIn(0f, 1f))
                .apply()
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val dx = event.x - size / 2f
                    val dy = event.y - size / 2f
                    active = dx * dx + dy * dy <= size * size / 4f
                    downX = event.rawX
                    downY = event.rawY
                    initialX = params.x
                    initialY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (active) {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        if (dx * dx + dy * dy > slop * slop) dragging = true
                        if (dragging) {
                            try {
                                val limits = availableTravel(size)
                                params.x = (initialX + dx.roundToInt()).coerceIn(0, limits.x)
                                params.y = (initialY + dy.roundToInt()).coerceIn(0, limits.y)
                                wm.updateViewLayout(view, params)
                            } catch (e: RuntimeException) {
                                active = false
                                Log.w("HanEngOverlay", "Could not move language badge", e)
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (active && dragging) savePosition()
                    // A stationary tap, long press, or double tap has no action.
                    active = false
                    true
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (active && dragging) savePosition()
                    active = false
                    true
                }
                else -> true
            }
        }
        // Outer showBadge catches both construction and attach errors.
        view.korean = actual == InputLanguage.KO
        view.contentDescription = getString(R.string.badge_desc, if (view.korean) "한국어" else "영어")
        wm.addView(view, params)
        badge = view
        retryBadgeAfter = 0L
    }

    private fun updateBadgeLabel(actual: InputLanguage) {
        badge?.apply {
            val next = actual == InputLanguage.KO
            if (korean != next) {
                korean = next
                contentDescription = getString(R.string.badge_desc, if (korean) "한국어" else "영어")
            }
        }
    }

    private fun hideBadge() {
        val view = badge ?: return
        badge = null
        try { wm.removeViewImmediate(view) } catch (e: RuntimeException) {
            Log.w("HanEngOverlay", "Could not remove language badge", e)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        retryBadgeAfter = 0L
        hideBadge()
        scheduleRefresh(0)
    }

    override fun onInterrupt() {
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
        handler.removeCallbacksAndMessages(null)
        hideBadge()
        if (observerRegistered) {
            contentResolver.unregisterContentObserver(imeObserver)
            observerRegistered = false
        }
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
    }
}
