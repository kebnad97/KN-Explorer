package com.kn.explorer.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.kn.explorer.R

/**
 * Switches the launcher icon by enabling one <activity-alias> (Icon1..Icon8) and disabling the others.
 * Icon 2 is enabled in the manifest, so it's the default.
 */
object AppIconManager {

    const val DEFAULT = 2
    val ids = 1..8

    fun previewRes(id: Int): Int = when (id) {
        1 -> R.drawable.icon_preview_1
        2 -> R.drawable.icon_preview_2
        3 -> R.drawable.icon_preview_3
        4 -> R.drawable.icon_preview_4
        5 -> R.drawable.icon_preview_5
        6 -> R.drawable.icon_preview_6
        7 -> R.drawable.icon_preview_7
        else -> R.drawable.icon_preview_8
    }

    private fun component(context: Context, id: Int) = ComponentName(context.packageName, "com.kn.explorer.Icon$id")

    fun current(context: Context): Int {
        val pm = context.packageManager
        return ids.firstOrNull { id ->
            when (pm.getComponentEnabledSetting(component(context, id))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id == DEFAULT
                else -> false
            }
        } ?: DEFAULT
    }

    fun set(context: Context, id: Int) {
        if (id == current(context)) return
        val pm = context.packageManager
        // Enable the new one first so the app never has zero launcher entries
        pm.setComponentEnabledSetting(component(context, id), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        ids.filter { it != id }.forEach {
            pm.setComponentEnabledSetting(component(context, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
