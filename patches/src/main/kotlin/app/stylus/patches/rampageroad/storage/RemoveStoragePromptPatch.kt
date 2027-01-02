package app.stylus.patches.rampageroad.storage

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD

@Suppress("unused")
val removeStoragePromptRampageRoadPatch = patch(
    name = "Remove storage permission prompt",
    description = "Stops the game from asking for storage access on Android 4.4 and newer.",
) {
    category("Privacy")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            // Unity enumerates the installed package's permissions at launch.
            // App-specific external files only require write access before API 19.
            val permission = manifest.root.children("uses-permission").singleOrNull {
                it.attribute("android:name") == "android.permission.WRITE_EXTERNAL_STORAGE"
            } ?: throw PatchException("Expected one Rampage Road storage permission.")
            permission.setAttribute("android:maxSdkVersion", "18")
        }
    }
}
