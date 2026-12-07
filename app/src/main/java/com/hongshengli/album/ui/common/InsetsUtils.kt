package com.hongshengli.album.ui.common

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * 给页面根布局增加系统栏顶部安全区。
 *
 * Android 15+ 强制沉浸式布局时，Fragment 内容会绘制到状态栏下方；
 * 这里保留原有 padding，再叠加状态栏/刘海高度，避免标题被裁切。
 */
fun View.applyTopSystemBarPadding() {
    val basePaddingTop = paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val safeTop = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout()
        ).top
        view.setPadding(
            view.paddingLeft,
            basePaddingTop + safeTop,
            view.paddingRight,
            view.paddingBottom
        )
        insets
    }
}
