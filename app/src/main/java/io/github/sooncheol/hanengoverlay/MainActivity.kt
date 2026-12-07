package io.github.sooncheol.hanengoverlay

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import android.widget.CheckBox

class MainActivity : Activity() {
    private lateinit var overlayButton: Button
    private lateinit var serviceButton: Button
    private lateinit var updater: AppUpdater
    private var checkedUpdate = false
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(24) + bars.left, dp(24) + bars.top, dp(24) + bars.right, dp(24) + bars.bottom)
                insets
            }
        }
        overlayButton = Button(this).apply {
            isAllCaps = false
            setOnClickListener {
                openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        serviceButton = Button(this).apply {
            isAllCaps = false
            setOnClickListener { openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val width = minOf(dp(360), resources.displayMetrics.widthPixels - dp(48)).coerceAtLeast(dp(160))
        root.addView(overlayButton, LinearLayout.LayoutParams(width, dp(56)))
        root.addView(serviceButton, LinearLayout.LayoutParams(width, dp(56)).apply { topMargin = dp(12) })
        val preferences = getSharedPreferences("overlay", MODE_PRIVATE)
        for ((key, label) in listOf(
            "right_alt" to "한/영 키 (오른쪽 Alt)",
            "shift_space" to "Shift + Space",
            "ctrl_space" to "Ctrl + Space"
        )) {
            root.addView(CheckBox(this).apply {
                text = label
                isChecked = preferences.getBoolean(key, true)
                setOnCheckedChangeListener { _, checked -> preferences.edit().putBoolean(key, checked).apply() }
            }, LinearLayout.LayoutParams(width, dp(44)))
        }
        val updateButton = Button(this).apply {
            isAllCaps = false
            text = "업데이트 확인 · v${BuildConfig.VERSION_NAME}"
            setOnClickListener { updater.check(manual = true) }
        }
        root.addView(updateButton, LinearLayout.LayoutParams(width, dp(56)).apply { topMargin = dp(12) })
        val diagnosticButton = Button(this).apply {
            isAllCaps = false
            text = "한영 상태 진단"
            setOnClickListener { startActivity(Intent(this@MainActivity, LanguageDiagnosticActivity::class.java)) }
        }
        root.addView(diagnosticButton, LinearLayout.LayoutParams(width, dp(56)).apply { topMargin = dp(12) })
        updater = AppUpdater(this, updateButton)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        overlayButton.setText(if (Settings.canDrawOverlays(this)) R.string.overlay_on else R.string.overlay_off)
        val manager = getSystemService(AccessibilityManager::class.java)
        val component = ComponentName(this, LanguageOverlayService::class.java)
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            val info = it.resolveInfo.serviceInfo
            ComponentName(info.packageName, info.name) == component
        }
        serviceButton.setText(if (enabled) R.string.service_on else R.string.service_off)
        if (!checkedUpdate) {
            checkedUpdate = true
            updater.check(manual = false)
        }
    }

    override fun onDestroy() {
        updater.close()
        super.onDestroy()
    }

    private fun openSettings(intent: Intent) {
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show() }
    }
}
