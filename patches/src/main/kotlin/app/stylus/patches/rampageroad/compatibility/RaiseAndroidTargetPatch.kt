package app.stylus.patches.rampageroad.compatibility

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD

@Suppress("unused")
val raiseAndroidTargetRampageRoadPatch = patch(
    name = "Remove outdated app warning",
    description = "Hides the warning that the game was made for an older version of Android.",
) {
    category("Compatibility")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            val sdk = manifest.root.children("uses-sdk").singleOrNull()
                ?: throw PatchException("Expected one Rampage Road SDK declaration.")
            // API 28 meets Android 14's target threshold without introducing
            // scoped storage or package visibility changes for the legacy plugins.
            if (sdk.attribute("android:targetSdkVersion") == "24") {
                sdk.setAttribute("android:targetSdkVersion", "28")
            } else {
                throw PatchException("Expected Rampage Road to target Android API 24.")
            }
        }
    }
}
