import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

// The official Android packer embeds its runtime in a single native library.
// Extract data only. No host executable, game APK or signing key is needed.
val versionTag = "0.9.1"
val checksum = "ec37737837a1f14152b40a3860f40d866d947b30e91e8d6c70768ed3c27312e4"
val release = "https://github.com/kanggu12/arm32on64/releases/download/v$versionTag/arm32on64-$versionTag-android.apk"
val packer = layout.buildDirectory.file("downloads/arm32on64-$versionTag.apk")
val slices = layout.projectDirectory.file("arm32on64.txt")
val output = layout.buildDirectory.dir("generated/arm32on64")
val offline = gradle.startParameter.isOffline

tasks.register("bundleArm32on64") {
    inputs.file(slices)
    inputs.property("version", versionTag)
    inputs.property("sha256", checksum)
    outputs.dir(output)

    doLast {
        val apk = packer.get().asFile
        if (!apk.isFile) {
            check(!offline) { "Run Gradle online once to fetch $release" }
            apk.parentFile.mkdirs()
            val connection = URI(release).toURL().openConnection().apply {
                connectTimeout = 30000
                readTimeout = 60000
            }
            val download = connection.getInputStream().use { it.readBytes() }
            check(MessageDigest.getInstance("SHA-256").digest(download).toHexString() == checksum)
            apk.writeBytes(download)
        }
        check(MessageDigest.getInstance("SHA-256").digest(apk.readBytes()).toHexString() == checksum) {
            "Unexpected arm32on64 archive. Delete $apk and rerun Gradle."
        }
        val dir = output.get().dir("rampageroad/arm32on64").asFile
        dir.mkdirs()
        dir.resolve("version.txt").writeText(versionTag)
        ZipFile(apk).use { zip ->
            fun read(path: String) = zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }
            val library = read("lib/arm64-v8a/libarm32on64.so")
            // Each row names a binary, its byte offset and its length in this exact release.
            val names = slices.asFile.readLines().map { row ->
                val (name, offset, size) = row.split(" ")
                val start = offset.toInt()
                dir.resolve(name).writeBytes(library.copyOfRange(start, start + size.toInt()))
                name
            }
            val notices = listOf("NOTICES.txt", "android-NOTICE.html.gz", "ndk-NOTICE.gz")
            notices.forEach { dir.resolve(it).writeBytes(read("assets/licenses/runtime/$it")) }
            dir.resolve("LICENSE").writeBytes(read("assets/licenses/LICENSE"))
            dir.resolve("files.txt").writeText((names.filter { it.endsWith(".so") } + notices + "LICENSE").joinToString("\n"))
        }
    }
}
