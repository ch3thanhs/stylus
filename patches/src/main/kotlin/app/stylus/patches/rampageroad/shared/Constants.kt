package app.stylus.patches.rampageroad.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.SupportedAbi

object Constants {
    val COMPATIBILITY_RAMPAGE_ROAD = Compatibility(
        name = "Rampage Road",
        packageName = "com.linebyline.rampageroad",
        apkFileType = ApkFileType.APK,
        appIconColor = 0xE87524,
        signatures = setOf(
            "b94a689322492570a872fb870c4fe9d02bee9974bfffa7fb18e5a9e7e6571022",
        ),
        targets = listOf(
            AppTarget(
                version = "1.060",
                versionCodes = mapOf(
                    SupportedAbi.ARMEABI_V7A to 1060,
                    SupportedAbi.X86 to 1060,
                ),
                minSdk = 9,
            ),
        ),
    )
}
