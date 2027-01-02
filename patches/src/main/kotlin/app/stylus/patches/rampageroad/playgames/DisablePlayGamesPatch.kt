package app.stylus.patches.rampageroad.playgames

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import app.stylus.patches.rampageroad.shared.GAME_ASSEMBLY
import app.stylus.patches.rampageroad.shared.verifyGameAssemblyPatch
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Suppress("unused")
val disablePlayGamesRampageRoadPatch = patch(
    name = "Disable Google Play Games",
    description = "Saves progress on this device only and removes sign-in, leaderboards and achievements.",
) {
    category("General")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)
    dependsOn(verifyGameAssemblyPatch)

    execute {
        val assembly = resourceFile(GAME_ASSEMBLY)
        val bytes = assembly.readBytes()
        // GameServicesManager.Start: replace UsePlayServices.Get() with false.
        // The existing brfalse calls DataSaver.Load and notifies the menu when ready.
        // Leave the saved preference untouched.
        bytes.fill(0, 19022, 19032) // nop
        bytes[19032] = 0x16 // ldc.i4.0
        assembly.writeBytes(bytes)

        hideButtons("level0", games = 10580, scores = 11332, achievements = 12012)
        hideButtons("level1.split1", games = 203012, scores = 202916, achievements = 202820)
    }
}

private fun hideButtons(scene: String, games: Int, scores: Int, achievements: Int) {
    val file = resourceFile("assets/bin/Data/$scene")
    val bytes = file.readBytes()
    val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    fun hide(name: String, offset: Int) {
        // Unity serializes a length-prefixed, aligned name followed by a
        // two-byte tag and the GameObject's m_IsActive flag.
        val active = ((offset + name.length + 3) and -4) + 2
        if (active >= bytes.size || data.getInt(offset - 4) != name.length ||
            String(bytes, offset, name.length, Charsets.US_ASCII) != name || bytes[active] != 1.toByte()
        ) throw PatchException("Unexpected $name button layout in $scene.")
        bytes[active] = 0
    }
    hide("Google Play Games", games)
    hide("Leaderboards", scores)
    hide("Achievements", achievements)
    file.writeBytes(bytes)
}
