package com.github.shekohex.whisperpp.asr

/** What has been heard so far. [settled] won't change; [open] may still. [error]: the engine failed, no live text. */
data class SpeechText(val settled: String = "", val open: String = "", val error: SpeechError? = null) {
    val all: String get() = join(settled, open)
}

internal fun join(a: String, b: String): String = when {
    a.isEmpty() -> b
    b.isEmpty() -> a
    a.endsWith('\n') || b.startsWith('\n') -> a + b
    else -> "$a $b"
}
