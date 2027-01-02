package app.stylus.patches.rampageroad.navigation

import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.util.addMethod
import app.stylus.patches.rampageroad.shared.Constants.COMPATIBILITY_RAMPAGE_ROAD
import app.stylus.patches.rampageroad.shared.GAME_ASSEMBLY
import app.stylus.patches.rampageroad.shared.verifyGameAssemblyPatch

internal const val EXIT_METHOD = "stylusConfirmExit"

@Suppress("unused")
val backNavigationRampageRoadPatch = patch(
    name = "Enable back gestures",
    description = "Swipe back to close menus or pause a round. Swipe again to return to the main menu. " +
        "From there, swiping back asks if you want to exit.",
) {
    category("Navigation")
    compatibleWith(COMPATIBILITY_RAMPAGE_ROAD)
    dependsOn(verifyGameAssemblyPatch)
    extendWith("extensions/extension.mpe")

    execute {
        mutableClassDefBy("Lcom/unity3d/player/UnityPlayerActivity;").addMethod(
            name = EXIT_METHOD,
            smali = """
                invoke-static { p0 }, Lapp/stylus/extension/rampageroad/patches/ExitDialog;->show(Landroid/app/Activity;)V
                return-void
            """,
        )
        val assembly = resourceFile(GAME_ASSEMBLY)
        assembly.writeBytes(addBackNavigation(assembly.readBytes()))
    }
}
