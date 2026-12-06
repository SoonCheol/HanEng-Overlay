package io.github.sooncheol.hanengoverlay

/** An estimate only: the external IME remains the source of truth. */
internal class LanguageState {
    var korean: Boolean = false
        private set
    val label: String get() = if (korean) "한" else "EN"

    private data class AltPress(val deviceId: Int, val downTime: Long)
    private var pendingRightAlt: AltPress? = null

    fun toggle() { korean = !korean }
    fun resetPending() { pendingRightAlt = null }

    // Dedicated language keys and enabled Shift/Ctrl+Space toggle on first DOWN.
    // Right Alt toggles on its matching UP only if no other key was pressed.
    // No character, key history, or event log is retained.
    fun onKeyDown(keyCode: Int, repeatCount: Int, deviceId: Int = 0,
                  downTime: Long = 0, otherModifiers: Boolean = false,
                  spaceShortcut: Boolean = false, rightAltEnabled: Boolean = true): Boolean {
        if (keyCode == RIGHT_ALT) {
            if (repeatCount == 0) {
                pendingRightAlt = if (otherModifiers || !rightAltEnabled) null else AltPress(deviceId, downTime)
            } else if (otherModifiers) resetPending()
            return false
        }
        resetPending()
        if (repeatCount != 0 || (keyCode !in switchKeys && !(keyCode == 62 && spaceShortcut))) return false
        toggle()
        return true
    }

    fun onKeyUp(keyCode: Int, deviceId: Int = 0, downTime: Long = 0,
                canceled: Boolean = false, otherModifiers: Boolean = false): Boolean {
        if (keyCode != RIGHT_ALT) return false
        val pending = pendingRightAlt
        resetPending()
        if (canceled || otherModifiers || pending != AltPress(deviceId, downTime)) return false
        toggle()
        return true
    }

    private companion object {
        const val RIGHT_ALT = 58
        val switchKeys = setOf(204, 212, 218)
    }
}
