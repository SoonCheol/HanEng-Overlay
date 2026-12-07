package io.github.sooncheol.hanengoverlay

import java.util.Locale

internal enum class InputLanguage {
    KO, EN;

    companion object {
        fun fromSubtype(tag: String?, legacyLocale: String?, mode: String?): InputLanguage? {
            if (mode != "keyboard") return null
            val language = (tag?.takeIf { it.isNotBlank() } ?: legacyLocale.orEmpty())
                .replace('_', '-').substringBefore('-').lowercase(Locale.ROOT)
            return when (language) {
                "ko" -> KO
                "en" -> EN
                else -> null
            }
        }
    }
}
