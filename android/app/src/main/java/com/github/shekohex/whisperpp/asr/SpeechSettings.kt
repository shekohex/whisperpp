package com.github.shekohex.whisperpp.asr

/**
 * The on-device choices of the downloads screen. [language] null: Auto-Detect. [lastSpoken] is what Auto-Detect was
 * last sure of.
 */
data class SpeechSettings(val language: String? = null, val paragraphs: Boolean = true, val lastSpoken: String? = null)
