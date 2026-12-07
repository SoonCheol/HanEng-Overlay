package io.github.sooncheol.hanengoverlay

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Foreground-only diagnostic. No input string is read, classified, logged or exported.
 * Samples are explicitly labeled by the user, not inferred from a switch key.
 */
class LanguageDiagnosticActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val imm by lazy { getSystemService(InputMethodManager::class.java) }
    private lateinit var live: TextView
    private lateinit var status: TextView
    private var last: Map<String, String>? = null
    private var changes = 0
    private val samples = ArrayList<Pair<String, Map<String, String>>>()
    private val poll = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 500)
        }
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n + .5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
            isFocusableInTouchMode = true
        }
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(20) + bars.left, dp(16) + bars.top, dp(20) + bars.right, dp(24) + bars.bottom)
                insets
            }
        }
        fun addText(value: String, size: Float = 15f, bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                textSize = size
                if (bold) typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(6), 0, dp(6))
                root.addView(this)
            }
        fun addButton(parent: LinearLayout, label: String, action: () -> Unit) {
            parent.addView(Button(this).apply {
                text = label
                isAllCaps = false
                isFocusable = false
                setOnClickListener { action() }
            }, if (parent.orientation == LinearLayout.HORIZONTAL)
                LinearLayout.LayoutParams(0, dp(52), 1f)
            else LinearLayout.LayoutParams(-1, dp(52)))
        }
        addText("한영 상태 진단", 23f, true)
        addText("아래 입력칸에 임의의 글자만 입력해 실제 언어를 확인하세요. 한영 키로 전환한 뒤 실제 한글/영어에 해당하는 버튼을 누르세요. 각각 두 번 이상 반복하세요. 국기 배지는 현재 시스템 언어 조회값을 표시합니다.")
        val testInput = EditText(this).apply {
            hint = "여기에 테스트 글자만 입력"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        root.addView(testInput, LinearLayout.LayoutParams(-1, dp(56)))
        val marks = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(marks)
        addButton(marks, "실제 한글 기록") { capture("KO") }
        addButton(marks, "실제 영어 기록") { capture("EN") }
        status = addText("기록 0개")
        addButton(root, "진단 결과 복사") {
            if (samples.isEmpty()) {
                Toast.makeText(this, "먼저 실제 한글·영어 상태를 기록하세요.", Toast.LENGTH_SHORT).show()
            } else {
                val report = buildString {
                    appendLine("HanEng Overlay ${BuildConfig.VERSION_NAME} / SDK ${Build.VERSION.SDK_INT}")
                    samples.forEachIndexed { i, (label, data) ->
                        appendLine("--- ${i + 1}. 실제 상태: $label ---")
                        data.forEach { (key, value) -> appendLine("$key = $value") }
                    }
                    appendLine("--- 비교 ---")
                    appendLine(comparison())
                }
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("한영 상태 진단", report))
                Toast.makeText(this, "진단 정보만 복사했습니다.", Toast.LENGTH_SHORT).show()
            }
        }
        addButton(root, "기록 초기화") {
            samples.clear()
            changes = 0
            last = null
            refresh()
        }
        addText("실시간 시스템 조회값 (0.5초 간격)", 17f, true)
        live = addText("", 13f).apply { typeface = Typeface.MONOSPACE }
        addButton(root, "닫기") { finish() }
        scroll.addView(root)
        setContentView(scroll)
        root.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(poll)
        poll.run()
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        samples.clear()
        super.onDestroy()
    }

    private fun readSafely(block: () -> String?): String =
        try { block()?.takeIf { it.isNotEmpty() } ?: "(없음)" }
        catch (e: RuntimeException) { "(조회 불가: ${e.javaClass.simpleName})" }

    @Suppress("DEPRECATION")
    private fun describe(subtype: InputMethodSubtype?): String? =
        subtype?.let { "hash=${it.hashCode()}, tag=${it.languageTag}, locale=${it.locale}, mode=${it.mode}, extra=${it.extraValue}" }

    @Suppress("DEPRECATION")
    private fun snapshot(): Map<String, String> {
        // Explicit allowlist: IME metadata only. Never enumerate unrelated settings.
        val values = linkedMapOf<String, String>()
        val current = try { imm.currentInputMethodSubtype } catch (_: RuntimeException) { null }
        values["current.languageTag"] = readSafely { current?.languageTag }
        values["current.locale"] = readSafely { current?.locale }
        values["current.subtypeHash"] = readSafely { current?.hashCode()?.toString() }
        values["current.mode"] = readSafely { current?.mode }
        values["current.extraValue"] = readSafely { current?.extraValue }
        if (Build.VERSION.SDK_INT >= 34) {
            values["current.physicalLanguageHint"] = readSafely { current?.physicalKeyboardHintLanguageTag?.toLanguageTag() }
            values["current.physicalLayoutHint"] = readSafely { current?.physicalKeyboardHintLayoutType }
        }
        values["lastSubtype"] = readSafely { describe(imm.lastInputMethodSubtype) }
        for (key in listOf("default_input_method", "selected_input_method_subtype", "enabled_input_methods")) {
            values["secure.$key"] = readSafely { Settings.Secure.getString(contentResolver, key) }
        }
        return values
    }

    private fun capture(label: String) {
        if (samples.size >= 12) {
            Toast.makeText(this, "최대 12개입니다. 복사 후 초기화하세요.", Toast.LENGTH_SHORT).show()
            return
        }
        samples.add(label to snapshot())
        refresh()
    }

    private fun comparison(): String {
        val ko = samples.filter { it.first == "KO" }.map { it.second }
        val en = samples.filter { it.first == "EN" }.map { it.second }
        if (ko.size < 2 || en.size < 2) return "한글·영어 각각 2회 이상 기록 필요"
        val keys = ko.first().keys
        val candidates = keys.filter { key ->
            val a = ko.map { it[key] }.toSet()
            val b = en.map { it[key] }.toSet()
            a.size == 1 && b.size == 1 && a != b &&
                (a + b).all { it != null && !it.startsWith("(") }
        }
        return if (candidates.isEmpty()) "반복 기록에서 실제 언어를 구분하는 안정적 조회값을 찾지 못했습니다."
        else "일관된 구분 후보(실기 추가 검증 필요): ${candidates.joinToString()}"
    }

    private fun refresh() {
        val now = snapshot()
        if (now != last) {
            if (last != null) changes++
            last = now
            live.text = now.entries.joinToString("\n\n") { "${it.key}\n${it.value}" }
        }
        status.text = "한글 ${samples.count { it.first == "KO" }}회 / 영어 ${samples.count { it.first == "EN" }}회 / 조회값 변경 $changes 회\n${comparison()}"
    }
}
