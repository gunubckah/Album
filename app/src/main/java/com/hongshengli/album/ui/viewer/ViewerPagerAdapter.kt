package com.hongshengli.album.ui.viewer

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import com.hongshengli.album.databinding.ItemViewerPageBinding
import com.hongshengli.album.domain.model.Media

/**
 * 预览页的 ViewPager2 适配器。
 *
 * 每页只负责展示一张图/视频首帧。解码成功通过 [onImageReady] 通知 Fragment，
 * 由 Fragment 把首帧占位图淡出；解码失败也通知，避免占位图永远盖住 ViewPager。
 */
class ViewerPagerAdapter(
    private val onImageReady: (position: Int) -> Unit,
    private val onPageClick: () -> Unit
) : RecyclerView.Adapter<ViewerPagerAdapter.ViewerHolder>() {

    private var items: List<Media> = emptyList()

    fun submitList(newItems: List<Media>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewerHolder {
        val binding = ItemViewerPageBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewerHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewerHolder, position: Int) {
        holder.bind(items[position], position)
    }

    inner class ViewerHolder(
        private val binding: ItemViewerPageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(media: Media, position: Int) {
            binding.viewerImage.setOnClickListener { onPageClick() }

            binding.viewerImage.load(media.uri) {
                crossfade(false)
                listener(
                    onSuccess = { _, _ ->
                        if (bindingAdapterPosition == position) {
                            onImageReady(position)
                        }
                    },
                    onError = { _, _ ->
                        if (bindingAdapterPosition == position) {
                            onImageReady(position)
                        }
                    }
                )
            }
        }
    }
}
