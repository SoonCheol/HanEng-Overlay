package io.github.sooncheol.hanengoverlay

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var overlayStatus: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var statusTitle: TextView
    private lateinit var statusSubtitle: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var updater: AppUpdater
    private var checkedUpdate = false
    private val dark get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val bg get() = color(if (dark) "#141923" else "#F1F3F7")
    private val card get() = color(if (dark) "#212936" else "#FFFFFF")
    private val primary get() = color(if (dark) "#EEF2FA" else "#182338")
    private val secondary get() = color(if (dark) "#A9B4C7" else "#68758A")
    private val accent get() = color(if (dark) "#A3BEF7" else "#456CB0")
    private val success get() = color(if (dark) "#81D8B0" else "#228459")
    private val warning get() = color(if (dark) "#F5C078" else "#9B560B")
    private val divider get() = color(if (dark) "#344053" else "#EDF0F4")
    private fun color(hex: String) = Color.parseColor(hex)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun rounded(fill: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat()
    }
    private fun selectable() = RippleDrawable(
        ColorStateList.valueOf(color(if (dark) "#26FFFFFF" else "#18456CB0")),
        null, rounded(Color.WHITE, 12))
    private fun text(value: String, size: Float, tint: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(tint)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun image(res: Int, tint: Int? = null) = ImageView(this).apply {
        setImageResource(res)
        if (tint != null) imageTintList = ColorStateList.valueOf(tint)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun section(parent: LinearLayout, label: String): LinearLayout {
        parent.addView(text(label, 13f, secondary, true), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(20); bottomMargin = dp(9); marginStart = dp(4)
        })
        return column().apply {
            background = rounded(card, 18)
            clipToOutline = true
            parent.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }
    private fun line(parent: LinearLayout) {
        parent.addView(View(this).apply { setBackgroundColor(divider) },
            LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(54); marginEnd = dp(16) })
    }
    private fun settingRow(parent: LinearLayout, icon: Int, label: String, action: () -> Unit): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = selectable()
            isFocusable = true
            setOnClickListener { action() }
        }
        row.addView(image(icon, accent), LinearLayout.LayoutParams(dp(24), dp(24)))
        row.addView(text(label, 16f, primary, true), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
        val trailing = text("", 13f, success)
        trailing.gravity = Gravity.END
        row.addView(trailing, LinearLayout.LayoutParams(-2, -2))
        row.addView(image(R.drawable.ui_chevron, secondary), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return trailing
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.apply {
            statusBarColor = bg
            navigationBarColor = bg
            decorView.systemUiVisibility = if (dark) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true; setBackgroundColor(bg)
            clipToPadding = false; isVerticalScrollBarEnabled = false
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(20) + bars.left, dp(20) + bars.top, dp(20) + bars.right, dp(20) + bars.bottom)
                insets
            }
        }
        val frame = FrameLayout(this)
        val content = column().apply { setPadding(0, dp(12), 0, dp(12)) }
        frame.addView(content, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        frame.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val width = minOf(dp(460), right - left)
            if (width > 0 && content.layoutParams.width != width) {
                content.layoutParams = FrameLayout.LayoutParams(width, -2, Gravity.CENTER)
            }
        }
        val header = column().apply { gravity = Gravity.CENTER_HORIZONTAL }
        header.addView(image(R.drawable.launcher_icon), LinearLayout.LayoutParams(dp(80), dp(80)))
        header.addView(text(getString(R.string.app_name), 24f, primary, true), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) })
        header.addView(text("Version ${BuildConfig.VERSION_NAME.substringBefore('+')}", 13f, secondary), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) })
        content.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(22) })

        val stateCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(card, 18); setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        statusIcon = image(R.drawable.ui_check, success)
        stateCard.addView(statusIcon, LinearLayout.LayoutParams(dp(36), dp(36)))
        val stateTexts = column()
        statusTitle = text("설정 확인 중", 18f, primary, true)
        statusSubtitle = text("", 13f, secondary)
        stateTexts.addView(statusTitle)
        stateTexts.addView(statusSubtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        stateCard.addView(stateTexts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
        content.addView(stateCard, LinearLayout.LayoutParams(-1, -2))

        val permissions = section(content, "권한 설정")
        overlayStatus = settingRow(permissions, R.drawable.ui_layers, "다른 앱 위에 표시") {
            openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        line(permissions)
        serviceStatus = settingRow(permissions, R.drawable.ui_accessibility, "접근성 서비스") {
            openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        val management = section(content, "앱 관리")
        val updateButton = Button(this).apply {
            text = "업데이트 확인"; isAllCaps = false; textSize = 16f
            setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(secondary, primary)))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            minHeight = dp(64); minimumHeight = dp(64); minimumWidth = 0
            background = selectable()
            setPadding(dp(16), dp(12), dp(16), dp(12))
            val left = getDrawable(R.drawable.ui_refresh)?.mutate()?.apply {
                setTint(accent); setBounds(0, 0, dp(24), dp(24))
            }
            val right = getDrawable(R.drawable.ui_chevron)?.mutate()?.apply {
                setTint(secondary); setBounds(0, 0, dp(18), dp(18))
            }
            setCompoundDrawablesRelative(left, null, right, null)
            compoundDrawablePadding = dp(14)
            setOnClickListener { updater.check(manual = true) }
        }
        management.addView(updateButton, LinearLayout.LayoutParams(-1, -2))
        line(management)
        settingRow(management, R.drawable.ui_settings, "고급 설정") {
            AlertDialog.Builder(this)
                .setTitle("고급 설정")
                .setItems(arrayOf("한영 상태 진단")) { _, _ ->
                    startActivity(Intent(this, LanguageDiagnosticActivity::class.java))
                }
                .setNegativeButton("닫기", null).show()
        }.visibility = View.GONE
        val footer = text("국기 아이콘을 드래그하여 위치를 이동하세요.", 12f, secondary).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), 0, dp(8), 0)
        }
        content.addView(footer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        content.addView(text("HanEng Overlay", 12f, secondary).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        updater = AppUpdater(this, updateButton)
        scroll.addView(frame, FrameLayout.LayoutParams(-1, -2))
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        val overlayAllowed = Settings.canDrawOverlays(this)
        val manager = getSystemService(AccessibilityManager::class.java)
        val component = ComponentName(this, LanguageOverlayService::class.java)
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
            val info = it.resolveInfo.serviceInfo
            ComponentName(info.packageName, info.name) == component
        }
        overlayStatus.text = if (overlayAllowed) "허용됨" else "허용 필요"
        overlayStatus.setTextColor(if (overlayAllowed) success else warning)
        serviceStatus.text = if (enabled) "활성화" else "설정 필요"
        serviceStatus.setTextColor(if (enabled) success else warning)
        val ready = overlayAllowed && enabled
        statusTitle.text = if (ready) "표시기 활성화" else "설정 필요"
        statusTitle.setTextColor(if (ready) success else warning)
        statusIcon.setImageResource(if (ready) R.drawable.ui_check else R.drawable.ui_warning)
        statusIcon.imageTintList = ColorStateList.valueOf(if (ready) success else warning)
        statusSubtitle.text = if (ready) "입력창에서 현재 언어를 자동으로 표시합니다." else "아래 권한 설정을 완료해 주세요."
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
