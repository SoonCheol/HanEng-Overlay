package io.github.sooncheol.hanengoverlay

import org.junit.Assert.*
import org.junit.Test

class LanguageStateTest {
    @Test fun switchKeysToggleExactlyOnce() {
        val s = LanguageState()
        assertEquals("EN", s.label)
        for (key in listOf(204, 212, 218)) {
            val before = s.korean
            assertTrue(s.onKeyDown(key, 0))
            assertEquals(!before, s.korean)
            assertFalse(s.onKeyDown(key, 1))
            assertEquals(!before, s.korean)
        }
    }
    @Test fun rightAltTogglesOnceOnMatchingRelease() {
        val s = LanguageState()
        assertFalse(s.onKeyDown(58, 0, 3, 100))
        assertEquals("EN", s.label)
        assertFalse(s.onKeyDown(58, 1, 3, 100))
        assertTrue(s.onKeyUp(58, 3, 100))
        assertEquals("한", s.label)
        assertFalse(s.onKeyUp(58, 3, 100))
        assertEquals("한", s.label)
        assertFalse(s.onKeyDown(58, 0, 3, 200))
        assertTrue(s.onKeyUp(58, 3, 200))
        assertEquals("EN", s.label)
    }

    @Test fun rightAltShortcutsAndOtherModifiersDoNotToggle() {
        val s = LanguageState()
        s.onKeyDown(58, 0, 3, 100)
        assertFalse(s.onKeyDown(61, 0, 3, 110)) // Alt+Tab
        assertFalse(s.onKeyUp(58, 3, 100))
        s.onKeyDown(58, 0, 3, 200, otherModifiers = true)
        assertFalse(s.onKeyUp(58, 3, 200))
        s.onKeyDown(58, 0, 3, 300)
        assertFalse(s.onKeyUp(58, 3, 300, otherModifiers = true))
        assertFalse(s.onKeyDown(57, 0)) // Left Alt
        assertFalse(s.onKeyUp(57))
        assertEquals("EN", s.label)
    }

    @Test fun missingCanceledMismatchedOrResetRightAltDoesNotToggle() {
        val s = LanguageState()
        assertFalse(s.onKeyUp(58, 3, 100))
        s.onKeyDown(58, 0, 3, 100)
        assertFalse(s.onKeyUp(58, 3, 100, canceled = true))
        s.onKeyDown(58, 0, 3, 200)
        assertFalse(s.onKeyUp(58, 4, 200))
        s.onKeyDown(58, 0, 3, 300)
        assertFalse(s.onKeyUp(58, 3, 301))
        s.onKeyDown(58, 0, 3, 400)
        s.resetPending()
        assertFalse(s.onKeyUp(58, 3, 400))
        assertEquals("EN", s.label)
    }

    @Test fun enabledSpaceShortcutTogglesOnceAndOtherSpaceIgnored() {
        val s = LanguageState()
        assertFalse(s.onKeyDown(62, 0))
        assertTrue(s.onKeyDown(62, 0, spaceShortcut = true))
        assertFalse(s.onKeyDown(62, 1, spaceShortcut = true))
        assertFalse(s.onKeyUp(62))
        assertEquals("한", s.label)
        assertTrue(s.onKeyDown(62, 0, spaceShortcut = true))
        assertEquals("EN", s.label)
        s.onKeyDown(58, 0, 3, 100, rightAltEnabled = false)
        assertFalse(s.onKeyUp(58, 3, 100))
    }

    @Test fun normalKeysIgnoredAndManualToggleWorks() {
        val s = LanguageState()
        assertFalse(s.onKeyDown(29, 0))
        assertEquals("EN", s.label)
        s.toggle()
        assertEquals("한", s.label)
        s.toggle()
        assertEquals("EN", s.label)
    }
}
