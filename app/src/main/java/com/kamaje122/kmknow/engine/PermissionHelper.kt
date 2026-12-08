package com.kamaje122.kmknow.engine

import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

object PermissionHelper {

    private const val PROCESS_TEXT_ALIAS = "com.kamaje122.kmknow.ProcessTextAlias"
    private const val SHARE_TEXT_ALIAS = "com.kamaje122.kmknow.ShareTextAlias"

    fun canDrawOverlays(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun canInstallUnknownApps(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallUnknownAppsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun setProcessTextAliasEnabled(context: Context, enabled: Boolean) {
        setComponentEnabled(context, PROCESS_TEXT_ALIAS, enabled)
    }

    fun setShareAliasEnabled(context: Context, enabled: Boolean) {
        setComponentEnabled(context, SHARE_TEXT_ALIAS, enabled)
    }

    fun isProcessTextAliasEnabled(context: Context): Boolean =
        isComponentEnabled(context, PROCESS_TEXT_ALIAS)

    fun isShareAliasEnabled(context: Context): Boolean =
        isComponentEnabled(context, SHARE_TEXT_ALIAS)

    fun readClipboardText(context: Context): String? = runCatching {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun setComponentEnabled(context: Context, className: String, enabled: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, className)
            val newState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            context.packageManager.setComponentEnabledSetting(
                component,
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    private fun isComponentEnabled(context: Context, className: String): Boolean = runCatching {
        val component = ComponentName(context.packageName, className)
        val state = context.packageManager.getComponentEnabledSetting(component)
        state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }.getOrDefault(true)
}
