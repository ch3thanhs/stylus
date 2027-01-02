package app.stylus.patches.rampageroad.store

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import app.stylus.patches.rampageroad.shared.GAME_ASSEMBLY
import app.stylus.patches.rampageroad.shared.verifyGameAssemblyPatch
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Suppress("unused")
val offlineCashPacksRampageRoadPatch = patch(
    name = "Free cash packs",
    description = "Makes all five cash packs free. Vehicle and upgrade prices stay the same.",
) {
    category("General")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)
    dependsOn(verifyGameAssemblyPatch)

    execute {
        val assembly = resourceFile(GAME_ASSEMBLY)
        val bytes = assembly.readBytes()
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).installOfflineStore()
        assembly.writeBytes(bytes)

        resourceXml("AndroidManifest.xml").use { manifest ->
            val billing = setOf("com.android.vending.BILLING", "com.sec.android.iap.permission.BILLING")
            manifest.root.children("uses-permission")
                .filter { it.attribute("android:name") in billing }
                .forEach { it.remove() }
        }
    }
}

private fun ByteBuffer.installOfflineStore() {
    // Back navigation can move the CLI metadata, but leaves existing method bodies in place.
    val root = getInt(620) - (8192 - 512)
    fun method(row: Int) = root + 32300 + (row - 1) * 16
    fun field(row: Int) = root + 15156 + (row - 1) * 8
    fun op(code: Int, token: Int) { put(code.toByte()).putInt(token) }
    fun ui() { put(0x02); op(0x7b, 0x040002ba) } // IAPHandler.UI
    fun body(offset: Int, emit: () -> Unit) {
        val start = offset + 12 // Fat CIL header
        val end = start + getInt(offset + 4)
        position(start)
        emit()
        put(0x2a)
        check(position() <= end)
        putInt(offset + 4, position() - start)
        array().fill(0, position(), end)
    }
    fun label(offset: Int, value: String) {
        val location = root + 271112 + offset // Existing single-byte #US entry
        val text = value.toByteArray(Charsets.UTF_16LE)
        check(text.size + 1 <= get(location).toInt())
        position(location)
        put((text.size + 1).toByte()).put(text).put(0)
    }

    // Reuse the old billing failure and purchase messages.
    label(0xb8f, "Free")
    label(0xb27, "Added ")

    // SetPurchase(amount, imageIndex) and its captured amount now use Int32
    // instead of Unity Purchasing's Product. Reuse existing signature blobs.
    putShort(method(0x290) + 12, getShort(method(0x23b) + 12)) // void(int, int)
    putShort(field(0x756) + 6, getShort(field(0x2a2) + 6)) // SaveData.Cash
    putShort(method(0x27e) + 6, 0x83) // UpdateCash: assembly visibility for the callback

    // IAPHandler.Start creates the original five cards without initializing a store.
    body(40464) {
        listOf(50_000, 125_000, 500_000, 1_000_000, 3_000_000).forEachIndexed { index, amount ->
            ui()
            op(0x20, amount)
            put((0x16 + index).toByte())
            op(0x6f, 0x06000290) // SetPurchase
        }
        ui()
        put(0x17)
        op(0x6f, 0x0600028f) // SetInteractable(true)
    }
    body(41000) {} // Retire InitUI's old Product-based call site.
    putShort(41188, 0x2a06) // Update: stop polling for a billing controller.

    // Keep the original closure setup, image lookup and SetButton listener wiring.
    val original = array().copyOfRange(41352, 41352 + 103)
    body(41340) {
        put(original, 0, 21)
        put(0x03) // amount
        op(0x28, 0x0600031d) // Game currency formatter
        op(0x72, 0x70000e74) // blank line
        op(0x72, 0x70000b8f) // Free
        op(0x28, 0x0a0000e6) // String.Concat
        val listener = 78 // ldloc.0, ldftn, newobj UnityAction
        put(original, listener, original.size - listener - 1)
    }
    // The closure passes its amount straight to UpdateCash, which saves and
    // displays a notification. No transaction or receipt is created.
    putInt(135840 + 19, 0x0600027e)
}
