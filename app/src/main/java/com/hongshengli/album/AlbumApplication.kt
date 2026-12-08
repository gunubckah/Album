package com.hongshengli.album

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.hongshengli.album.data.source.local.datastore.SettingsDataSource
import com.hongshengli.album.ui.common.ThemeMode
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@HiltAndroidApp
class AlbumApplication : Application() {

    @Inject
    lateinit var settingsDataSource: SettingsDataSource

    override fun onCreate() {
        super.onCreate()

        // 在首个 Activity 创建前恢复主题，避免深色偏好只在设置页内生效。
        val mode = runCatching {
            runBlocking { settingsDataSource.themeMode.first() }
        }.getOrDefault(ThemeMode.SYSTEM)

        AppCompatDelegate.setDefaultNightMode(ThemeMode.toNightMode(mode))
    }
}
