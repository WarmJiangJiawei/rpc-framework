package org.ginger.im.client.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * 微信/iOS 1:1 动态日夜主题与跟随系统模式管理器
 * 支持跟随系统外观、强制清爽明亮 (浅色模式) 与强制曜石暗黑 (深色模式)
 *
 * @author ginger
 */
object ThemeManager {

    private const val PREFS_NAME = "im_theme_prefs"
    private const val KEY_THEME_MODE = "key_theme_mode"

    const val MODE_SYSTEM = 0 // 跟随系统 (Default)
    const val MODE_LIGHT = 1  // 强制清爽明亮 (浅色)
    const val MODE_DARK = 2   // 强制曜石深色 (暗黑)

    fun initTheme(context: Context) {
        val mode = getCurrentMode(context)
        applyAppCompatMode(mode)
    }

    fun setThemeMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_MODE, mode)
            .apply()

        applyAppCompatMode(mode)
    }

    fun getCurrentMode(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_THEME_MODE, MODE_SYSTEM)
    }

    fun getModeTitle(mode: Int): String {
        return when (mode) {
            MODE_LIGHT -> "☀️ 清爽明亮 (浅色)"
            MODE_DARK -> "🌙 曜石暗黑 (深色)"
            else -> "🌓 跟随系统 (默认)"
        }
    }

    private fun applyAppCompatMode(mode: Int) {
        val appCompatMode = when (mode) {
            MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(appCompatMode)
    }
}
