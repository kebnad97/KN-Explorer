package com.kn.explorer.data

import android.content.Context

/** Settings of the built-in viewers and the text editor. */
object ViewerPrefs {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("viewer", 0)
    fun builtIn(c: Context) = p(c).getBoolean("builtin", true)
    fun setBuiltIn(c: Context, v: Boolean) = p(c).edit().putBoolean("builtin", v).apply()
    fun wrap(c: Context) = p(c).getBoolean("wrap", false)
    fun setWrap(c: Context, v: Boolean) = p(c).edit().putBoolean("wrap", v).apply()
    fun lineNumbers(c: Context) = p(c).getBoolean("lines", true)
    fun setLineNumbers(c: Context, v: Boolean) = p(c).edit().putBoolean("lines", v).apply()
    fun fontSp(c: Context) = p(c).getInt("font", 14)
    fun setFontSp(c: Context, v: Int) = p(c).edit().putInt("font", v.coerceIn(10, 24)).apply()
}
