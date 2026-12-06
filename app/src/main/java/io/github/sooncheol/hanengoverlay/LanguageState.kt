package io.github.sooncheol.hanengoverlay

/** An estimate only: the external IME remains the source of truth. */
internal class LanguageState {
    var korean: Boolean = false
        private set
    val label: String get() = if (korean) "한" else "EN"

    fun toggle() { korean = !korean }

    // Android KeyEvent constants: EISU=212, LANGUAGE_SWITCH=204, KANA=218.
    // Numeric values keep this small state machine JVM-testable without android.jar.
    fun onKeyDown(keyCode: Int, repeatCount: Int): Boolean {
        if (repeatCount != 0 || keyCode !in switchKeys) return false
        toggle()
        return true
    }

    private companion object {
        val switchKeys = setOf(204, 212, 218)
    }
}
