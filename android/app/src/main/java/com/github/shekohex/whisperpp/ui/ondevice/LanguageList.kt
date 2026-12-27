package com.github.shekohex.whisperpp.ui.ondevice

import com.github.shekohex.whisperpp.asr.SpeechCatalog
import com.github.shekohex.whisperpp.asr.SpeechDownload
import com.github.shekohex.whisperpp.asr.SpeechPack
import com.github.shekohex.whisperpp.asr.SpeechPackState
import com.github.shekohex.whisperpp.asr.SpeechState
import java.text.Collator
import java.util.Locale

/** A language of the list: [pack] is the file its row acts on, [also] the other languages in that file. */
internal data class LanguageRow(
    val key: String,
    val name: String,
    val pack: SpeechPack,
    val state: SpeechPackState,
    val also: List<String>,
)

internal val SpeechDownload?.going: Boolean
    get() = this is SpeechDownload.Running || this is SpeechDownload.Waiting

internal fun languageName(key: String, locale: Locale): String {
    val tag = SpeechCatalog.language(key)?.tag ?: key
    // the two forms of a language are told apart by their script, the dialect of Arabic goes on the second line
    return Locale.forLanguageTag(tag).getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

internal fun listSeparator(locale: Locale): String = if (locale.language == "ar") "، " else ", "

/**
 * One row per language. A language in several files (English) shows the one already here, or on its way, so a second
 * file is never fetched for it. Arabic and English come first.
 */
internal fun languageRows(state: SpeechState, locale: Locale): List<LanguageRow> {
    val all = SpeechCatalog.LANGUAGES.map { language ->
        val home = SpeechCatalog.pack(language.pack)
        val having = SpeechCatalog.PACKS.filter { language.key in it.languages }.sortedBy { it.id != home.id }
        val pack = having.firstOrNull { state.packs.getValue(it.id).usable }
            ?: having.firstOrNull { state.packs.getValue(it.id).download.going }
            ?: home
        LanguageRow(
            key = language.key,
            name = languageName(language.key, locale),
            pack = pack,
            state = state.packs.getValue(pack.id),
            also = pack.languages.filter { it != language.key }.map { languageName(it, locale) },
        )
    }
    val first = listOf("ar", "en")
    val collator = Collator.getInstance(locale)
    return first.mapNotNull { key -> all.firstOrNull { it.key == key } } +
        all.filter { it.key !in first }.sortedWith { a, b -> collator.compare(a.name, b.name) }
}
