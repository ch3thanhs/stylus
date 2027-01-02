package app.stylus.patches.rampageroad.audio

import app.morphe.patcher.patch.PatchException
import java.io.DataInputStream
import java.io.File

internal data class Mp3(
    val offset: Long,
    val size: Long,
    val channels: Int,
    val sampleRate: Int,
    val duration: Float,
)

private val mpeg1Rates = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
private val mpeg2Rates = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
private val sampleRates = intArrayOf(44100, 48000, 32000)

// Count Layer III frames instead of estimating VBR duration from the first bitrate.
// Leave tags (including album artwork) out of the game's audio stream.
internal fun readMp3(file: File): Mp3 = DataInputStream(file.inputStream().buffered()).use { input ->
    fun invalid(): Nothing = throw PatchException("Select a valid, complete MP3 file.")
    val length = file.length()
    if (length < 10) invalid()
    input.mark(10)
    val tag = ByteArray(10)
    input.readFully(tag)
    var offset = 0L
    if (String(tag, 0, 3, Charsets.US_ASCII) == "ID3") {
        for (i in 6..9) {
            if (tag[i] < 0) invalid()
            offset = (offset shl 7) + tag[i]
        }
        if (tag[3].toInt() == 4 && tag[5].toInt() and 16 != 0) offset += 10
        if (input.skipBytes(offset.toInt()).toLong() != offset) invalid()
        offset += 10
    } else {
        input.reset()
    }

    var position = offset
    var channels = 0
    var rate = 0
    var samples = 0L
    while (position + 4 <= length) {
        val header = input.readInt()
        if (header ushr 8 == 0x544147 || header == 0x41504554) break // ID3v1 or APE tag
        val version = header ushr 19 and 3
        if (header ushr 21 != 0x7ff || version == 1 || header ushr 17 and 3 != 1) invalid()
        val rates = if (version == 3) mpeg1Rates else mpeg2Rates
        val bitrate = rates.getOrNull(header ushr 12 and 15) ?: invalid()
        val base = sampleRates.getOrNull(header ushr 10 and 3) ?: invalid()
        val frequency = base shr (if (version == 0) 2 else 3 - version)
        val count = if (header ushr 6 and 3 == 3) 1 else 2
        if (samples > 0 && (frequency != rate || channels != count)) invalid()
        channels = count
        rate = frequency
        val frameSamples = if (version == 3) 1152 else 576
        val size = frameSamples * 125 * bitrate / rate + (header ushr 9 and 1)
        if (size < 4 || position + size > length || input.skipBytes(size - 4) != size - 4) invalid()
        position += size
        samples += frameSamples
    }
    if (samples == 0L || length - position in 1L..3L) invalid()
    Mp3(offset, position - offset, channels, rate, samples.toFloat() / rate)
}
