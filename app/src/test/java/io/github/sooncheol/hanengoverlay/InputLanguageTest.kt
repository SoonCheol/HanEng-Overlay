package io.github.sooncheol.hanengoverlay

import org.junit.Assert.*
import org.junit.Test

class InputLanguageTest {
    @Test fun samsungDiagnosticSamples() {
        assertEquals(InputLanguage.KO, InputLanguage.fromSubtype("ko", "ko", "keyboard"))
        assertEquals(InputLanguage.EN, InputLanguage.fromSubtype("en-US", "en_US", "keyboard"))
        assertEquals(InputLanguage.KO, InputLanguage.fromSubtype("ko", "ko", "keyboard"))
        assertEquals(InputLanguage.EN, InputLanguage.fromSubtype("en-US", "en_US", "keyboard"))
    }
    @Test fun legacyLocaleAndUnknown() {
        assertEquals(InputLanguage.EN, InputLanguage.fromSubtype("", "en_US", "keyboard"))
        assertEquals(InputLanguage.KO, InputLanguage.fromSubtype(null, "ko_KR", "keyboard"))
        assertNull(InputLanguage.fromSubtype(null, null, null))
        assertNull(InputLanguage.fromSubtype("ja", "ja_JP", "keyboard"))
        assertNull(InputLanguage.fromSubtype("en-US", "en_US", "voice"))
        assertNull(InputLanguage.fromSubtype("und", "ko", "keyboard"))
    }
}
