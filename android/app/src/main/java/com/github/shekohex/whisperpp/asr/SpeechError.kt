package com.github.shekohex.whisperpp.asr

/** Why on-device recognition can't give a text. */
enum class SpeechError {
    /** No native engine for this phone's processor. */
    UNSUPPORTED,

    /** Nothing is downloaded yet. */
    NO_MODEL,

    /** The language asked for is not among the downloaded ones. */
    LANGUAGE_MISSING,
    LOW_MEMORY,
    FAILED,
}
