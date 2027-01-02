package app.stylus.patches.rampageroad.audio

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.filePathOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val ASSETS = "assets/bin/Data/sharedassets0"
private const val SPLIT_SIZE = 1024 * 1024

@Suppress("unused")
val customBackgroundMusicRampageRoadPatch = patch(
    name = "Custom background music",
    description = "Plays your MP3 on repeat using the game's volume setting.",
    default = false,
) {
    category("Audio")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    val music by filePathOption(
        key = "backgroundMusic",
        title = "Background music",
        description = "Select an MP3 file to include in the patched game.",
        allowedExtensions = listOf("mp3"),
        required = true,
    )

    execute {
        val source = music?.let(::File)?.takeIf { it.isFile && it.canRead() }
            ?: throw PatchException("Select a readable MP3 file.")
        val track = readMp3(source)

        // Both scenes use the same Unity 5.4 AudioClip. In 1.060 it owns the entire
        // external resource, so the scene references and AudioSources can stay intact.
        val asset = resourceFile("$ASSETS.assets.split29")
        val bytes = asset.readBytes()
        val clip = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val start = 695832
        if (bytes.size < start + 96 || clip.getInt(start) != 11 ||
            String(bytes, start + 4, 11, Charsets.US_ASCII) != "Chase Music" ||
            String(bytes, start + 52, 22, Charsets.US_ASCII) != "sharedassets0.resource" ||
            clip.getLong(start + 76) != 0L || clip.getLong(start + 84) != 2696000L
        ) throw PatchException("Expected the original Rampage Road 1.060 soundtrack.")

        clip.putInt(start + 20, track.channels)
        clip.putInt(start + 24, track.sampleRate)
        clip.putFloat(start + 32, track.duration)
        clip.putLong(start + 84, track.size)
        clip.putInt(start + 92, 3) // AudioCompressionFormat.MP3
        asset.writeBytes(bytes)

        // Unity joins consecutive 1 MiB files. Stream one at a time on Manager.
        var index = 0
        source.inputStream().use { input ->
            input.channel.position(track.offset)
            val audio = DataInputStream(input)
            val buffer = ByteArray(SPLIT_SIZE)
            var remaining = track.size
            while (remaining > 0) {
                val count = minOf(remaining, SPLIT_SIZE.toLong()).toInt()
                audio.readFully(buffer, 0, count)
                val part = resourceFile("$ASSETS.resource.split$index", copy = index < 3)
                part.outputStream().use { it.write(buffer, 0, count) }
                remaining -= count
                index++
            }
        }
        for (unused in index until 3) {
            if (!resourceFile("$ASSETS.resource.split$unused").delete()) {
                throw PatchException("Could not remove an unused soundtrack segment.")
            }
        }
    }
}
