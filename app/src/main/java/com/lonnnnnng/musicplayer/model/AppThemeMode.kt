package com.lonnnnnng.musicplayer.model

enum class AppThemeMode(
    val value: String,
    val label: String,
) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    fun resolveDarkTheme(systemInDarkTheme: Boolean): Boolean {
        return when (this) {
            SYSTEM -> systemInDarkTheme
            LIGHT -> false
            DARK -> true
        }
    }

    companion object {
        fun fromValue(value: String?): AppThemeMode {
            return values().firstOrNull { it.value == value } ?: SYSTEM
        }
    }
}
