package com.github.shekohex.whisperpp.asr

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A take's audio (16 kHz mono PCM16) in memory: the recorder appends while the engine reads. */
class PcmBuffer(initial: ByteArray = ByteArray(0)) {
    private var bytes = initial
    private var length = initial.size

    @Synchronized
    fun append(chunk: ByteArray) {
        if (length + chunk.size > bytes.size) {
            bytes = bytes.copyOf(maxOf(bytes.size * 2, length + chunk.size, INITIAL_BYTES))
        }
        chunk.copyInto(bytes, length)
        length += chunk.size
    }

    @Synchronized
    fun size(): Int = length

    /** Up to [max] bytes from [from], as samples. */
    @Synchronized
    fun samples(from: Int, max: Int = Int.MAX_VALUE): ShortArray {
        val count = minOf(length - from, max).coerceAtLeast(0) / 2
        val out = ShortArray(count)
        ByteBuffer.wrap(bytes, from, count * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
        return out
    }

    private companion object {
        const val INITIAL_BYTES = 32_000 * 10
    }
}
