package com.github.shekohex.whisperpp.providers.ondevice

import com.github.shekohex.whisperpp.asr.PcmBuffer
import com.github.shekohex.whisperpp.asr.SpeechEngine
import com.github.shekohex.whisperpp.asr.SpeechException
import com.github.shekohex.whisperpp.data.ModelCapabilities
import com.github.shekohex.whisperpp.data.ServiceProvider
import com.github.shekohex.whisperpp.domain.providers.StreamingTranscriptionSession
import com.github.shekohex.whisperpp.domain.providers.Transcript
import com.github.shekohex.whisperpp.domain.providers.TranscriptionProvider
import com.github.shekohex.whisperpp.domain.providers.TranscriptionRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** [SpeechEngine] behind the provider interface: audio stays on the phone, and there is no other path to fall back to. */
class OnDeviceTranscription(
    private val engine: SpeechEngine,
    provider: ServiceProvider,
    override val capabilities: ModelCapabilities,
) : TranscriptionProvider {
    override val id: String = provider.id

    /** Text appears while speaking, whatever the cloud "realtime transcription" setting says. */
    override val streamingOnly: Boolean = true

    override suspend fun transcribe(audio: File, req: TranscriptionRequest): Result<Transcript> = try {
        val pcm = withContext(Dispatchers.IO) {
            val bytes = audio.readBytes()
            bytes.copyOfRange(minOf(WAV_HEADER_BYTES, bytes.size), bytes.size)
        }
        Result.success(Transcript(engine.transcribe(PcmBuffer(pcm), req.languageCode)))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override fun openStream(req: TranscriptionRequest): StreamingTranscriptionSession =
        OnDeviceSession(engine, req.languageCode)

    override suspend fun verify(): Result<Unit> =
        engine.blocker(null)?.let { Result.failure(SpeechException(it)) } ?: Result.success(Unit)

    private companion object {
        const val WAV_HEADER_BYTES = 44
    }
}
