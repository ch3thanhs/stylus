package app.stylus.patches.rampageroad.compatibility

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import java.io.InputStream

private const val RUNTIME = "rampageroad/arm32on64"
private const val ARM64 = "lib/arm64-v8a"

private fun runtimeFile(name: String): InputStream =
    Constants::class.java.getResourceAsStream("/$RUNTIME/$name")
        ?: throw PatchException("Missing arm32on64 resource: $name")

@Suppress("unused")
val arm64TranslationRampageRoadPatch = patch(
    name = "Run on 64-bit-only ARM devices",
    description = "Runs the game through arm32on64 on ARM64-only phones and hides the 32-bit warning on dual-ABI phones. " +
        "Requires Android 7 or newer. Translation may reduce performance.",
) {
    category("Compatibility")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)
    extendWith("$RUNTIME/bootstrap.dex")

    execute {
        val version = runtimeFile("version.txt").bufferedReader().use { it.readText().trim() }
        resourceXml("AndroidManifest.xml").use { manifest ->
            val sdk = manifest.root.children("uses-sdk").single()
            sdk.setAttribute("android:minSdkVersion", "24")
            val app = manifest.root.children("application").single()
            // Prefer native execution on dual-ABI phones. The runtime needs real library paths.
            app.setAttribute("android:multiArch", "true")
            app.setAttribute("android:use32bitAbi", "true")
            app.setAttribute("android:extractNativeLibs", "true")
            app.appendChild("meta-data") {
                setAttribute("android:name", "arm32on64.version")
                setAttribute("android:value", version)
            }
            app.appendChild("provider") {
                setAttribute("android:name", "arm32on64.Bootstrap")
                setAttribute("android:authorities", manifest.root.attribute("package") + ".arm32on64")
                setAttribute("android:exported", "false")
                setAttribute("android:initOrder", Int.MAX_VALUE.toString())
            }
        }

        fun output(path: String) = resourceFile(path, copy = false).apply { parentFile?.mkdirs() }
        val proxy = runtimeFile("proxy").use { it.readBytes() }
        for (name in listOf("libmain.so", "libunity.so", "libmono.so", "libgpg.so")) {
            val original = resourceFile("lib/armeabi-v7a/$name")
            if (!original.isFile) throw PatchException("Missing 32-bit ARM library: $name")
            original.copyTo(output("$ARM64/libarm32g-$name"), overwrite = true)
            output("$ARM64/$name").outputStream().use {
                it.write(proxy)
                it.write("\narm32on64 proxy for $name".toByteArray())
            }
        }
        runtimeFile("files.txt").bufferedReader().useLines { files ->
            files.forEach { name ->
                val path = if (name.endsWith(".so")) "$ARM64/$name" else "assets/arm32on64/$name"
                runtimeFile(name).use { input -> output(path).outputStream().use { input.copyTo(it) } }
            }
        }
        output("$ARM64/libarm32on64-settings.so").writeText(
            "# app: Rampage Road\n# packer: Stylus\n# runtime: $version\n# engine: unity-mono\n# signer: none\n# reads: vulkan\n",
        )
    }
}
