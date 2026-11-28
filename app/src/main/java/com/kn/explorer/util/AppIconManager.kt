package com.kn.explorer.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.kn.explorer.R

/**
 * Switches the launcher icon by enabling one <activity-alias> (3D dark, 3D light, 2D dark, 2D light) and disabling the others.
 * 3D dark is enabled in the manifest, so it's the default.
 */
object AppIconManager {

    const val DEFAULT = 1
    val ids = 1..4

    private val names = mapOf(1 to "IconKn3dDark", 2 to "IconKn3dLight", 3 to "IconKn2dDark", 4 to "IconKn2dLight")

    fun labelRes(id: Int): Int = when (id) {
        1 -> R.string.icon_3d_dark
        2 -> R.string.icon_3d_light
        3 -> R.string.icon_2d_dark
        else -> R.string.icon_2d_light
    }

    fun previewRes(id: Int): Int = when (id) {
        1 -> R.drawable.icon_preview_1
        2 -> R.drawable.icon_preview_2
        3 -> R.drawable.icon_preview_3
        else -> R.drawable.icon_preview_4
    }

    private fun component(context: Context, id: Int) = ComponentName(context.packageName, "com.kn.explorer.${names.getValue(id)}")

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
