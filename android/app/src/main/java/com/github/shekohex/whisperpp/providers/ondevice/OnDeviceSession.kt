package com.github.shekohex.whisperpp.providers.ondevice

import android.os.SystemClock
import android.util.Log
import com.github.shekohex.whisperpp.asr.PcmBuffer
import com.github.shekohex.whisperpp.asr.SpeechEngine
import com.github.shekohex.whisperpp.domain.providers.StreamEvent
import com.github.shekohex.whisperpp.domain.providers.StreamingTranscriptionSession
import com.github.shekohex.whisperpp.domain.providers.Transcript
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * A live on-device take. [start] doesn't wait for the model: audio is buffered and the engine, once loaded, hears the
 * recording from its first sample. A failure while recording only stops the live text; [commit] still tries the whole
 * recording and reports why it can't.
 */
class OnDeviceSession(
    private val engine: SpeechEngine,
    private val language: String,
) : StreamingTranscriptionSession {
    private val buffer = PcmBuffer()
    private val take = MutableStateFlow<SpeechEngine.Take?>(null)
    private var closed = false

    @OptIn(ExperimentalCoroutinesApi::class)
    override val events: Flow<StreamEvent> = take.filterNotNull()
        .flatMapLatest { it.text }
        .filter { it.all.isNotEmpty() }
        .map { StreamEvent.Partial(it.all) }

    override suspend fun start() {
        open()
    }

    @Synchronized
    private fun open(): SpeechEngine.Take? {
        if (closed) return null
        return take.value ?: engine.take(buffer, language).also { take.value = it }
    }

    override suspend fun sendAudio(pcm16: ByteArray) {
        buffer.append(pcm16)
        take.value?.feed()
    }

    override suspend fun commit(): Result<Transcript> {
        val current = open() ?: return Result.failure(IllegalStateException("closed"))
        val t0 = SystemClock.elapsedRealtime()
        return try {
            val text = current.finish()
            Log.i(TAG, "final text ${SystemClock.elapsedRealtime() - t0} ms after the end of speech")
            Result.success(Transcript(text))
        } catch (e: CancellationException) {
            current.cancel()
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun cancel() = close()

    @Synchronized
    private fun close() {
        closed = true
        take.value?.cancel()
    }

    private companion object {
        const val TAG = "Speech"
    }
}
