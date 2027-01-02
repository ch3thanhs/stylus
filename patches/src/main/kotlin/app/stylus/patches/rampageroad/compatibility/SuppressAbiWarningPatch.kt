package app.stylus.patches.rampageroad.compatibility

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD

private const val MARKER_PATH = "lib/arm64-v8a/libstylus_marker.so"

@Suppress("unused")
val suppressAbiWarningRampageRoadPatch = patch(
    name = "Remove 32-bit app warning",
    description = "Hides the 32-bit warning on ARM devices that support both 32-bit and 64-bit apps.",
) {
    category("Compatibility")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    execute {
        if (!resourceFile("lib/armeabi-v7a/libunity.so").isFile) {
            throw PatchException("Keep the original 32-bit ARM libraries when patching Rampage Road.")
        }
        // Android 14 checks for a secondary ABI before showing DeprecatedAbiDialog.
        // Both flags are needed so the marker never takes priority over Unity.
        resourceXml("AndroidManifest.xml").use { manifest ->
            val app = manifest.root.children("application").single()
            app.setAttribute("android:multiArch", "true")
            app.setAttribute("android:use32bitAbi", "true")
        }
        val marker = resourceFile(MARKER_PATH, copy = false)
        marker.parentFile?.mkdirs()
        val input = Constants::class.java.getResourceAsStream("/rampageroad/$MARKER_PATH")
            ?: throw PatchException("Missing ARM64 marker in the Stylus bundle.")
        input.use { marker.outputStream().use { output -> input.copyTo(output) } }
    }
}
