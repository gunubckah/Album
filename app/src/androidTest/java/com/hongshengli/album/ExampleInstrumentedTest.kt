package com.hongshengli.album

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*

/**
 * Album 仪器化测试入口。
 * 具体测试类参见 androidTest/ 目录下各模块子包。
 */
@RunWith(AndroidJUnit4::class)
class AlbumInstrumentedTest {
    @Test
    fun verifyPackageName() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.hongshengli.album", appContext.packageName)
    }
}