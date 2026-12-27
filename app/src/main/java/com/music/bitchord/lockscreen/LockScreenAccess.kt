package com.music.bitchord.lockscreen

import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * Checks and deep-links permissions required for showing ChordPlay over the lock screen.
 * Standard Android requires "Display over other apps"; Xiaomi/Vivo/Oppo/Huawei devices
 * may also require an OEM "Show on Lock screen" / background popup switch.
 */
object LockScreenAccess {
    enum class Maker { VIVO, OPPO, HUAWEI, XIAOMI, OTHER }

    val maker: Maker by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        when {
            "vivo" in name || "iqoo" in name -> Maker.VIVO
            "xiaomi" in name || "redmi" in name || "poco" in name -> Maker.XIAOMI
            "oppo" in name || "realme" in name || "oneplus" in name -> Maker.OPPO
            "huawei" in name || "honor" in name -> Maker.HUAWEI
            else -> Maker.OTHER
        }
    }

    fun canDrawOver(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)

    fun granted(context: Context): Boolean = canDrawOver(context) && xiaomiAllows(context)

    fun openNextMissing(context: Context) {
        when {
            !canDrawOver(context) -> openDrawOver(context)
            !xiaomiAllows(context) -> openMakerPage(context)
            else -> openDrawOver(context)
        }
    }

    fun openDrawOver(context: Context) {
        val page = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))
        if (!open(context, page)) open(context, appInfo(context))
    }

    fun openMakerPage(context: Context) {
        val pages = when (maker) {
            Maker.VIVO -> listOf(
                Intent("secure.intent.action.softPermissionDetail")
                    .setClassName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity")
                    .putExtra("packagename", context.packageName),
            )
            Maker.XIAOMI -> listOf(
                "com.miui.permcenter.permissions.PermissionsEditorActivity",
                "com.miui.permcenter.permissions.AppPermissionsEditorActivity",
            ).map { page ->
                Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setClassName("com.miui.securitycenter", page)
                    .putExtra("extra_pkgname", context.packageName)
            }
            else -> emptyList()
        }
        (pages + appInfo(context)).any { open(context, it) }
    }

    private fun appInfo(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun xiaomiAllows(context: Context): Boolean = maker != Maker.XIAOMI ||
        (xiaomiSwitchOn(context, XIAOMI_ON_LOCK_SCREEN) && xiaomiSwitchOn(context, XIAOMI_FROM_BACKGROUND))

    private fun xiaomiSwitchOn(context: Context, op: Int): Boolean = try {
        val intType = Int::class.javaPrimitiveType
        val check = AppOpsManager::class.java.getMethod("checkOpNoThrow", intType, intType, String::class.java)
        check.invoke(context.getSystemService(Context.APP_OPS_SERVICE), op, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    } catch (_: ReflectiveOperationException) {
        true
    }

    private const val XIAOMI_ON_LOCK_SCREEN = 10020
    private const val XIAOMI_FROM_BACKGROUND = 10021
}
