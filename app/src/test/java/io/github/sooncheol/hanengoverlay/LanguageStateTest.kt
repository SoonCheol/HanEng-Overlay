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
