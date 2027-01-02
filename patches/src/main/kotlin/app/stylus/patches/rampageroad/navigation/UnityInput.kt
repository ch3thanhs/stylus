package app.stylus.patches.rampageroad.navigation

import java.nio.ByteBuffer
import java.nio.ByteOrder

// Insert one file-aligned block in .text. Its existing virtual padding fits the
// extra block, so the resource and relocation sections retain their RVAs.
internal fun addBackNavigation(original: ByteArray): ByteArray {
    val metadata = 147380
    val blockSize = 512
    val userStrings = 271112
    val blob = 318016
    val strings = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
    fun literal(value: String): Int {
        val token = 0x70000000 + blob - userStrings + strings.position()
        val bytes = value.toByteArray(Charsets.UTF_16LE)
        strings.put((bytes.size + 1).toByte()).put(bytes).put(0)
        return token
    }
    val cancel = literal("Cancel")
    val confirmExit = literal(EXIT_METHOD)
    val signature = literal("()V")
    val shift = blockSize - strings.capacity()
    val result = ByteArray(original.size + blockSize)
    val file = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
    original.copyInto(result, endIndex = metadata)
    original.copyInto(result, metadata + shift, metadata, metadata + blob)
    strings.array().copyInto(result, metadata + shift + blob)
    original.copyInto(result, metadata + blockSize + blob, metadata + blob)

    fun increase(offset: Int, delta: Int) = file.putInt(offset, file.getInt(offset) + delta)
    increase(152 + 4, blockSize) // PE SizeOfCode
    increase(376 + 8, blockSize) // .text VirtualSize
    increase(376 + 16, blockSize) // .text SizeOfRawData
    increase(416 + 20, blockSize) // .rsrc PointerToRawData
    increase(456 + 20, blockSize) // .reloc PointerToRawData
    increase(612 + 8, shift) // CLI metadata RVA
    increase(612 + 12, strings.capacity())
    val root = metadata + shift
    increase(root + 68, strings.capacity()) // #US size
    increase(root + 76, strings.capacity()) // #Blob offset
    increase(root + 92, strings.capacity()) // #GUID offset

    // Allow GameTimer to read UIManager.pauseMenu, UIManager.store,
    // UIManager.welcomeMenu and StoreUIManager.upgradeMenu within this assembly.
    for (row in listOf(0x345, 0x347, 0x344, 0x32b)) {
        file.putShort(root + 15156 + (row - 1) * 8, 3) // FieldAttributes.Assembly
    }
    // GameTimer ticks outside rounds too, unlike the vehicle InputManager.
    val method = root + 32300 + (0x1ac - 1) * 16 // GameTimer.Update
    val rvaBase = 8192 - 512
    val old = file.getInt(method) - rvaBase
    val originalSize = file.get(old).toInt() ushr 2 // tiny CIL header
    file.putInt(method, metadata + rvaBase)
    file.putShort(metadata, 0x3013) // Fat CIL header with initialized locals
    file.putShort(metadata + 2, 8)
    file.putInt(metadata + 8, 0x11000184) // locals: uint, Scene, bool.
    file.position(metadata + 12)
    file.writeBackHandler(cancel, confirmExit, signature)
    file.put(original, old + 1, originalSize)
    check(file.position() <= root) { "code ${file.position()} > metadata root $root" }
    file.putInt(metadata + 4, file.position() - metadata - 12)
    return result
}

// Unity maps Android Back to Escape, which is the stock Cancel input. Run on
// Unity's own thread so menu objects and the round state are safe to access.
private fun ByteBuffer.writeBackHandler(cancel: Int, confirmExit: Int, signature: Int) {
    fun op(code: Int, token: Int) { put(code.toByte()).putInt(token) }
    fun call(token: Int) = op(0x28, token)
    fun virtual(token: Int) = op(0x6f, token)
    fun unlessFalse(body: () -> Unit) {
        val start = position()
        put(0x39) // brfalse
        val offset = position()
        putInt(0)
        body()
        val bodySize = position() - offset - 4
        if (bodySize <= 127) {
            val bodyStart = offset + 4
            for (i in 0 until bodySize) put(start + 2 + i, get(bodyStart + i))
            position(start + 2 + bodySize)
            put(start, 0x2c) // brfalse.s
            put(start + 1, bodySize.toByte())
        } else {
            putInt(offset, bodySize)
        }
    }
    fun menu(field: Int) {
        call(0x060002ee) // UIManager.Instance
        op(0x7b, field)
    }
    fun active(field: Int, action: () -> Unit) {
        menu(field)
        call(0x0a000214) // Unity's null check includes destroyed objects.
        unlessFalse {
            menu(field)
            virtual(0x0a000038) // Component.gameObject
            virtual(0x0a000039) // activeInHierarchy
            unlessFalse(action)
        }
    }
    fun inRound() {
        op(0x7e, 0x040001dd) // GameStateManager.Instance
        virtual(0x060001a1) // CurrentGameState
        call(0x0600031e) // InRound
    }

    op(0x72, cancel)
    call(0x0a0002ef) // Input.GetButtonDown
    unlessFalse {
        call(0x060002ee)
        call(0x0a000214)
        unlessFalse {
            active(0x04000345) {
                // The prefab is instantiated at startup and only fades its CanvasGroup.
                // Treat it as open only once it has a visible alpha.
                menu(0x04000345)
                op(0x7b, 0x04000318) // MenuBase.FadeParent
                virtual(0x0a000225) // CanvasGroup.get_alpha
                put(0x22).putInt(0) // ldc.r4 0.0
                put(0xfe.toByte()).put(0x02) // cgt produces the integer required by brfalse.
                unlessFalse {
                    inRound()
                    unlessFalse {
                        call(0x06000266) // DataSaver.Save
                        // TileMapManager.Update skips the final frame only in GameState.Dead.
                        // Transition before clearing its target. GameManager.Die would also
                        // record a death and settle the round, so don't call it here.
                        put(0x19) // ldc.i4.3
                        call(0x060001a3) // GameStateManager.ChangeGameState
                        call(0x0600016b) // GameManager.EndRound discards the active round.
                        put(0x22).putInt(0x3f800000) // ldc.r4 1.0
                        call(0x0a000215) // Time.set_timeScale
                        call(0x0a0001f9) // SceneManager.GetActiveScene
                        put(0x0b) // stloc.1 (Scene)
                        put(0x12).put(1) // ldloca.s 1
                        call(0x0a0001fa) // Scene.get_name
                        call(0x0a0001fb) // SceneManager.LoadScene
                        put(0x2a)
                    }
                    menu(0x04000345)
                    op(0x74, 0x02000081) // SettingsMenu
                    virtual(0x060002e1) // Exit saves settings and returns home outside a round.
                    put(0x2a)
                }
            }
            active(0x04000347) {
                fun store() {
                    menu(0x04000347)
                    op(0x74, 0x02000082) // StoreUIManager
                }
                store()
                op(0x7b, 0x0400032b) // upgradeMenu
                virtual(0x0a000039)
                unlessFalse {
                    store()
                    virtual(0x060002e9) // CloseUpgradeMenu
                    put(0x2a)
                }
                store()
                virtual(0x060002ea) // Exit
                put(0x2a)
            }
            inRound()
            unlessFalse {
                op(0x7e, 0x040001b0) // GameManager.Instance
                virtual(0x06000180) // Pause
                put(0x2a)
            }
            active(0x04000344) {
                // Keep the wrapper alive until the JNI call returns. This assembly
                // only runs in 32-bit processes, so the class handle fits in uint.
                call(0x060006b7) // GetActivity
                put(0x25) // dup
                virtual(0x0a00036a) // GetRawClass
                put(0x6d) // conv.u4
                put(0x0a) // stloc.0
                put(0x25) // dup for Dispose
                virtual(0x0a000366) // GetRawObject
                put(0x06) // ldloc.0
                put(0xd3.toByte()) // conv.i
                op(0x72, confirmExit)
                op(0x72, signature)
                call(0x0a00038a) // AndroidJNI.GetMethodID
                put(0x16) // ldc.i4.0
                op(0x8d, 0x010000b2) // new jvalue[0]
                call(0x0a00038b) // AndroidJNI.CallVoidMethod
                virtual(0x0a000032) // IDisposable.Dispose
            }
        }
        put(0x2a)
    }
}
