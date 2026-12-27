package com.github.shekohex.whisperpp.asr

/**
 * The native calls of the on-device engine (native/asr/whisperpp_asr.c). The tinyasr ones are made only by
 * [SpeechEngine]'s speech thread, the tinylid ones only by its detection thread.
 */
internal object TinyAsr {
    /** False where the library isn't built (only arm64 is). */
    val available: Boolean by lazy { runCatching { System.loadLibrary("whisperppasr") }.isSuccess }

    external fun nativeLoad(model: String, vad: String, paragraphs: String?): Long
    external fun nativeFree(models: Long)
    external fun nativeSessionNew(models: Long, languages: String, start: String, beam: Int, lowCpu: Boolean): Long
    external fun nativeSessionPush(session: Long, pcm: ShortArray, count: Int): ByteArray?
    external fun nativeSessionFree(session: Long)
    external fun nativeFileNew(models: Long, pcm: ShortArray, count: Int, languages: String, beam: Int): Long
    external fun nativeFileNext(file: Long): ByteArray?
    external fun nativeFileFree(file: Long)
    external fun nativeLidLoad(model: String): Long
    external fun nativeLidFree(lid: Long)
    external fun nativeLidLanguages(lid: Long): Array<String>
    external fun nativeLidPredict(lid: Long, pcm: ShortArray, count: Int, languages: String, probs: FloatArray): Boolean
}
