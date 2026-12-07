package com.hongshengli.album.ui.media.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import com.hongshengli.album.databinding.ItemMediaBinding
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.utils.DateUtils

class MediaGridAdapter(
    private val onClick: (Media, Int) -> Unit,
    private val onLongClick: (Media) -> Unit
) : ListAdapter<Media, MediaGridAdapter.MediaViewHolder>(MediaDiffCallback()) {

    var selectedIds: Set<Long> = emptySet()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    var isMultiSelectMode: Boolean = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MediaViewHolder {
        val binding = ItemMediaBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return MediaViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MediaViewHolder, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class MediaViewHolder(
        private val binding: ItemMediaBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(media: Media, position: Int) {
            binding.mediaThumbnail.load(media.uri) {
                crossfade(true)
            }

            // Video indicator
            if (media.mediaType == MediaType.VIDEO) {
                binding.icVideo.visibility = View.VISIBLE
                binding.videoDuration.visibility = View.VISIBLE
                binding.videoDuration.text = DateUtils.formatDuration(media.duration)
            } else {
                binding.icVideo.visibility = View.GONE
                binding.videoDuration.visibility = View.GONE
            }

            // Selection state
            if (isMultiSelectMode) {
                binding.icSelected.visibility = View.VISIBLE
                binding.icSelected.alpha = if (selectedIds.contains(media.id)) 1f else 0.3f
            } else {
                binding.icSelected.visibility = View.GONE
            }

            binding.root.setOnClickListener { onClick(media, position) }
            binding.root.setOnLongClickListener {
                onLongClick(media)
                true
            }
        }
    }

    private class MediaDiffCallback : DiffUtil.ItemCallback<Media>() {
        override fun areItemsTheSame(oldItem: Media, newItem: Media): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Media, newItem: Media): Boolean =
            oldItem == newItem
    }
}
