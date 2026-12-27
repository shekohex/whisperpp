package com.github.shekohex.whisperpp.asr

import android.content.Context
import com.github.shekohex.whisperpp.R

class SpeechException(val error: SpeechError, cause: Throwable? = null) : Exception("On-device speech: $error", cause) {
    fun toUserMessage(context: Context): String = context.getString(
        when (error) {
            SpeechError.UNSUPPORTED -> R.string.on_device_error_unsupported
            SpeechError.NO_MODEL -> R.string.on_device_error_no_model
            SpeechError.LANGUAGE_MISSING -> R.string.on_device_error_language_missing
            SpeechError.LOW_MEMORY -> R.string.on_device_error_low_memory
            SpeechError.FAILED -> R.string.on_device_error_failed
        },
    )
}
