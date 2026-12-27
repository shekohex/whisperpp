/*
 * Which language a recording is recognized in. This is Telegram for Android's Auto-Detect, ported from
 * org.telegram.ui.Dictation (DictationAsr.route / modelFor / allowed / routeAmong, DictationLid.speechOnly /
 * minConfidence / verdict, DictationLanguages.keyboard, SharedConfig.measureDevicePerformanceClass).
 * Telegram for Android, GNU GPL v. 2 or later, https://github.com/TelegramMessenger/Telegram-Android
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Differences: only downloaded languages are ever chosen, nothing is downloaded by itself, a recording is recognized in
 * one language from start to end (the engine could change it sentence by sentence; on mixed Arabic and English speech
 * that made more errors), and a tie with Arabic goes to the app's or the phone's language.
 */
package com.github.shekohex.whisperpp.asr

import android.app.ActivityManager
import android.content.Context
import android.os.LocaleList
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import java.io.File
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A file and the language a recognition starts in. */
internal data class Route(val pack: String, val language: String)

/**
 * The downloaded languages ([packs]: each usable file's) and the phone's ([candidates]: the keyboard's, in order).
 * [packs] is in catalog order.
 */
internal class Routes(private val packs: Map<String, List<String>>, private val candidates: List<String>) {
    val languages: List<String> = packs.values.flatten().distinct()

    /** The phone lists [language] (it names bases: "uz" covers "uz-Cyrl"). */
    private fun listed(language: String) = language.substringBefore('-') in candidates

    /** The file for [language]: its own if it is here, else one sharing most of the phone's languages, else any. */
    fun packFor(language: String): String? {
        val home = SpeechCatalog.language(language)?.pack
        if (home != null && language in packs[home].orEmpty()) return home
        return packs.filterValues { language in it }.maxByOrNull { (_, all) -> all.count(::listed) }?.key
    }

    /**
     * Where Auto-Detect starts: a fast phone in the language it was last sure of, others in the keyboard's first; then
     * the other of the two, then the first downloaded.
     */
    fun initial(lastSure: String?, highPerformance: Boolean): Route {
        val phone = candidates.firstNotNullOfOrNull { code -> languages.firstOrNull { it.substringBefore('-') == code } }
        val last = lastSure?.takeIf { it in languages }
        val language = (if (highPerformance) last ?: phone else phone ?: last) ?: languages.first()
        return Route(requireNotNull(packFor(language)), language)
    }

    /** A language detection is sure of: the current file if it has it, else another. */
    fun routeFor(language: String, current: Route): Route? {
        if (language in packs[current.pack].orEmpty()) return Route(current.pack, language)
        return packFor(language)?.let { Route(it, language) }
    }

    /**
     * Detection isn't sure (a short phrase): of the languages it gives at least 10%, those of the file holding most of
     * their probability.
     */
    fun among(shares: Map<String, Float>, current: Route): Route? {
        val likely = shares.filterValues { it >= .1f }.keys.mapNotNull { key -> routeFor(key, current)?.let { key to it.pack } }
        val pack = likely.groupBy({ it.second }, { shares.getValue(it.first) }).maxByOrNull { it.value.sum() }?.key ?: return null
        val language = likely.filter { it.second == pack }.maxByOrNull { shares.getValue(it.first) }!!.first
        return Route(pack, language)
    }

    /**
     * Detection isn't sure between Arabic and another language: the one of the two the app, else the phone, is in
     * ([prefer], in order). Null: not that case.
     */
    fun tieWithArabic(shares: Map<String, Float>, prefer: List<String>, current: Route): Route? {
        val two = shares.filterValues { it >= .1f }.entries.sortedByDescending { it.value }.take(2).map { it.key }
        if (two.size < 2 || "ar" !in two) return null
        val language = prefer.firstNotNullOfOrNull { code -> two.firstOrNull { it.substringBefore('-') == code } } ?: return null
        return routeFor(language, current)
    }

    /** The downloaded language a detection class stands for: the current one, else the phone's, else any. */
    fun languageOf(lid: String, current: String): String? {
        val matching = languages.filter { SpeechCatalog.language(it)?.lid == lid }
        return matching.firstOrNull { it == current } ?: matching.firstOrNull(::listed) ?: matching.firstOrNull()
    }

    val lidCodes: String = languages.mapNotNull { SpeechCatalog.language(it)?.lid }.distinct().joinToString(",")
}

internal object AutoDetect {
    /** Speech heard (ms, pauses cut) at which the language is checked while recording. */
    val STEPS = intArrayOf(1000, 2000, 5000, 10000)
    /** Once a language is sure, another one needs this much to replace it. */
    const val SWITCH_CONFIRMED = .8f
    const val MAX_SPEECH = 30 * 16_000

    /** How sure the top language has to be after [speechMs] of speech; above 1: never. */
    fun minConfidence(speechMs: Int): Float = when {
        speechMs < 1000 -> 2f
        speechMs < 2000 -> .85f
        speechMs < 5000 -> .75f
        speechMs < 10000 -> .6f
        else -> .5f
    }

    class Verdict(val lid: String, val p: Float, val sure: Boolean)

    fun verdict(codes: Array<String>, probs: FloatArray, minP: Float): Verdict {
        var top = 0
        for (i in 1 until probs.size) if (probs[i] > probs[top]) top = i
        val code = codes[top]
        return Verdict(code, probs[top], code != "other" && code != "nospeech" && probs[top] >= minP)
    }

    /** 30 ms frames louder than the microphone's own noise floor (+12 dB, at least -55 dBFS), plus 200 ms around them. */
    fun speechOnly(pcm: ShortArray): ShortArray {
        val hop = 480
        val frames = pcm.size / hop
        if (frames == 0) return ShortArray(0)
        val db = FloatArray(frames) { f ->
            var energy = 0.0
            for (i in f * hop until (f + 1) * hop) { val v = pcm[i] / 32768f; energy += v * v }
            (10 * log10(energy / hop + 1e-12)).toFloat()
        }
        val sorted = db.copyOf().apply { sort() }
        val threshold = max(sorted[(frames * .1f).toInt()] + 12, -55f)
        val pad = (.2f / .03f).roundToInt()
        val keep = BooleanArray(frames)
        for (f in 0 until frames) if (db[f] > threshold) for (g in max(0, f - pad)..min(frames - 1, f + pad)) keep[g] = true
        val out = ShortArray(keep.count { it } * hop)
        var at = 0
        for (f in 0 until frames) if (keep[f]) { pcm.copyInto(out, at, f * hop, (f + 1) * hop); at += hop }
        return out
    }

    /** The language the app shows, then the phone's. */
    fun interfaceLanguages(context: Context): List<String> {
        val app = context.resources.configuration.locales
        val phone = android.content.res.Resources.getSystem().configuration.locales
        return (List(app.size()) { app[it].language } + List(phone.size()) { phone[it].language }).distinct()
    }

    /** The languages of the phone's keyboard, the current one first; without any, the system's. */
    fun keyboardLanguages(context: Context): List<String> {
        val out = LinkedHashSet<String>()
        fun add(tag: String?) {
            if (tag.isNullOrEmpty()) return
            val language = Locale.forLanguageTag(tag.replace('_', '-')).language
            if (language.isEmpty() || language == "und") return
            out.add(when (language) { "iw" -> "he"; "in" -> "id"; "nb" -> "no"; else -> language })
        }
        runCatching {
            val input = context.getSystemService(InputMethodManager::class.java)
            input.currentInputMethodSubtype?.takeIf { it.mode == "keyboard" }?.let { add(it.languageTag) }
            val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            input.enabledInputMethodList.filter { it.id == id }.forEach { method ->
                input.getEnabledInputMethodSubtypeList(method, true).filter { it.mode == "keyboard" }.forEach { add(it.languageTag) }
            }
        }
        if (out.isEmpty()) {
            val system = LocaleList.getDefault()
            for (i in 0 until system.size()) add(system[i].toLanguageTag())
        }
        return out.toList()
    }

    /** Telegram's HIGH performance class: these phones start in the last language heard and decode with a wider beam. */
    fun highPerformance(context: Context): Boolean {
        val activity = context.getSystemService(ActivityManager::class.java)
        val cores = Runtime.getRuntime().availableProcessors()
        if (cores < 8 || activity.memoryClass <= 160) return false
        val memory = ActivityManager.MemoryInfo().also(activity::getMemoryInfo)
        if (memory.totalMem < 2L * 1024 * 1024 * 1024) return false
        val frequencies = (0 until cores).mapNotNull {
            runCatching { File("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq").readText().trim().toInt() / 1000 }.getOrNull()
        }
        return frequencies.isEmpty() || frequencies.average() > 2055
    }
}
