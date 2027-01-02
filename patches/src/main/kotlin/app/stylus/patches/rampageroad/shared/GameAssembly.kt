package app.stylus.patches.rampageroad.shared

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import java.security.MessageDigest

internal const val GAME_ASSEMBLY = "assets/bin/Data/Managed/Assembly-CSharp.dll"

// Both patches use offsets from 1.060. Validate once, before either modifies
// the assembly. Navigation inserts its new code after the Play Games methods.
internal val verifyGameAssemblyPatch = patch {
    execute {
        val original = resourceFile(GAME_ASSEMBLY).readBytes()
        val digest = MessageDigest.getInstance("SHA-256").digest(original)
        if (digest.joinToString("") { "%02x".format(it) } !=
            "fa597f1d64f96d14d1f71d0f03369a9cd970807bf8a4ccc8142a019d0fa150a4"
        ) throw PatchException("Expected the original Rampage Road 1.060 game assembly.")
    }
}
