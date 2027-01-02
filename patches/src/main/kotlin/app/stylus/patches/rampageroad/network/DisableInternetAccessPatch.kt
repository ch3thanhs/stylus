package app.stylus.patches.rampageroad.network

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD

@Suppress("unused")
val disableInternetAccessRampageRoadPatch = patch(
    name = "Disable internet access",
    description = "Stops the game from accessing the internet or checking your connection.",
) {
    category("Privacy")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)

    execute {
        val permissions = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
        )
        resourceXml("AndroidManifest.xml").use { manifest ->
            manifest.root.children("uses-permission")
                .filter { it.attribute("android:name") in permissions }
                .forEach { it.remove() }
        }
    }
}
