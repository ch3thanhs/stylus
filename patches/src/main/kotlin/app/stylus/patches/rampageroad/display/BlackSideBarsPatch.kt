package app.stylus.patches.rampageroad.display

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

@Suppress("unused")
val blackSideBarsRampageRoadPatch = patch(
    name = "Use black side bars",
    description = "Makes the bars on both sides of the game pure black on wide screens.",
) {
    category("Display")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)
    extendWith("extensions/extension.mpe")

    execute {
        // System letterbox colors are outside the game's control.
        resourceXml("AndroidManifest.xml").use { manifest ->
            val activity = manifest.root.children("application").single().children("activity")
                .single { it.attribute("android:name") == "com.unity3d.player.UnityPlayerActivity" }
            activity.setAttribute("android:resizeableActivity", "true")
        }

        val method = unityPlayerActivityOnCreateFingerprint.method
        val index = method.implementation?.instructions?.indexOfFirst {
            ((it as? ReferenceInstruction)?.reference as? MethodReference)?.name == "setContentView"
        } ?: -1
        if (index < 0) throw PatchException("Missing Unity content view.")
        method.replaceInstruction(
            index,
            "invoke-static { p0, v0 }, Lapp/stylus/extension/rampageroad/patches/BlackSideBars;->attach(Landroid/app/Activity;Landroid/view/View;)V",
        )
    }
}
