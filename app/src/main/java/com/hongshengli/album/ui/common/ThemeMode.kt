package com.hongshengli.album.ui.common

import androidx.appcompat.app.AppCompatDelegate

/**
 * 主题偏好的统一取值与夜间模式映射，避免 Application 和设置页各写一套。
 */
object ThemeMode {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    fun toNightMode(mode: String): Int = when (mode) {
        LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        DARK -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }
}
