package app.stylus.patches.rampageroad.display

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import com.android.tools.smali.dexlib2.Opcode

internal val unityPlayerActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/unity3d/player/UnityPlayerActivity;",
    name = "onCreate",
    parameters = listOf("Landroid/os/Bundle;"),
    returnType = "V",
)

@Suppress("unused")
val keepScreenOnRampageRoadPatch = patch(
    name = "Keep screen awake",
    description = "Keeps the screen on while the game is open.",
) {
    category("Display")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    execute {
        val method = unityPlayerActivityOnCreateFingerprint.method
        val body = method.implementation?.instructions
            ?: throw PatchException("Missing Rampage Road activity onCreate.")
        if (body.lastOrNull()?.opcode != Opcode.RETURN_VOID) {
            throw PatchException("Unexpected Rampage Road activity onCreate.")
        }

        // Unity clears window flags during startup. The decor view keeps its
        // own request across focus changes, including launches without sign-in.
        method.addInstructions(
            body.lastIndex,
            """
                invoke-virtual { p0 }, Landroid/app/Activity;->getWindow()Landroid/view/Window;
                move-result-object v0
                invoke-virtual { v0 }, Landroid/view/Window;->getDecorView()Landroid/view/View;
                move-result-object v0
                const/4 v1, 0x1
                invoke-virtual { v0, v1 }, Landroid/view/View;->setKeepScreenOn(Z)V
            """.trimIndent(),
        )
    }
}
