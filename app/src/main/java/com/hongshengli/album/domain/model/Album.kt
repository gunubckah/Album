package com.hongshengli.album.domain.model

import android.net.Uri

data class Album(
    val id: Long,
    val name: String,
    val coverUri: Uri?,
    val mediaCount: Int,
    val lastModified: Long
) {
    companion object {
        /** 虚拟相册：所有图片 + 视频，复用 MediaGridFragment 的 bucketId 参数。 */
        const val ALL_PHOTOS_ID = -1L
        const val ALL_PHOTOS_NAME = "所有照片"
    }
}
