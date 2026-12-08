package com.hongshengli.album.ui.viewer

import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import com.hongshengli.album.R
import com.hongshengli.album.databinding.ItemViewerPageBinding
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.utils.DateUtils

/**
 * 预览页的 ViewPager2 适配器。
 *
 * 图片页继续由 Coil 显示；视频页使用独立的 ExoPlayer，只有当前选中页会播放。
 * 页面切走、Fragment 暂停或 View 被回收时都会暂停/释放播放器，避免多个视频同时出声。
 */
@OptIn(UnstableApi::class)
class ViewerPagerAdapter(
    private val onImageReady: (position: Int) -> Unit,
    private val onPageClick: () -> Unit
) : RecyclerView.Adapter<ViewerPagerAdapter.ViewerHolder>() {

    private var items: List<Media> = emptyList()
    private var activePosition = RecyclerView.NO_POSITION
    private var resumed = true
    private var recyclerView: RecyclerView? = null
    private val holders = mutableSetOf<ViewerHolder>()

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        this.recyclerView = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        this.recyclerView = null
        super.onDetachedFromRecyclerView(recyclerView)
    }

    fun submitList(newItems: List<Media>) {
        items = newItems
        if (activePosition !in newItems.indices) {
            activePosition = RecyclerView.NO_POSITION
        }
        notifyDataSetChanged()
    }

    /**
     * 当前 ViewPager2 选中页。旧页暂停，新页在 attached 且未手动暂停时自动播放。
     */
    fun setActivePosition(position: Int) {
        // onPageSelected 可能发生在 RecyclerView 的滚动/布局回调里，
        // 此时直接 notifyItemChanged 会触发 “Cannot call this method in a scroll callback”，
        // 延迟到下一帧再切页，避免暂停/播放通知打断 ViewPager2 的布局。
        val rv = recyclerView
        val apply = {
            val previous = activePosition
            activePosition = position
            if (previous != RecyclerView.NO_POSITION && previous != position) {
                notifyItemChanged(previous, PAYLOAD_PAUSE)
            }
            if (position != RecyclerView.NO_POSITION) {
                notifyItemChanged(position, PAYLOAD_PLAY)
            }
        }
        if (rv == null) {
            apply()
        } else {
            rv.post(apply)
        }
    }

    fun setResumed(resumed: Boolean) {
        if (this.resumed == resumed) return
        this.resumed = resumed
        if (activePosition != RecyclerView.NO_POSITION) {
            notifyItemChanged(
                activePosition,
                if (resumed) PAYLOAD_PLAY else PAYLOAD_PAUSE
            )
        }
    }

    fun releaseAll() {
        holders.forEach { it.release() }
        holders.clear()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewerHolder {
        val binding = ItemViewerPageBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewerHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewerHolder, position: Int) {
        holder.bind(items[position], position, activePosition == position && resumed)
    }

    override fun onBindViewHolder(
        holder: ViewerHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        if (payloads.contains(PAYLOAD_PAUSE)) {
            holder.onActiveChanged(false)
        }
        if (payloads.contains(PAYLOAD_PLAY)) {
            holder.onActiveChanged(activePosition == position && resumed)
        }
    }

    override fun onViewAttachedToWindow(holder: ViewerHolder) {
        super.onViewAttachedToWindow(holder)
        holders.add(holder)
        holder.onAttached()
    }

    override fun onViewDetachedFromWindow(holder: ViewerHolder) {
        holder.onDetached()
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: ViewerHolder) {
        holders.remove(holder)
        holder.release()
        super.onViewRecycled(holder)
    }

    inner class ViewerHolder(
        private val binding: ItemViewerPageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var player: ExoPlayer? = null
        private var media: Media? = null
        private var position = RecyclerView.NO_POSITION
        private var active = false
        private var attached = false
        private var userPaused = false
        private var isSeeking = false

        private val handler = Handler(Looper.getMainLooper())
        private val controlsBasePaddingBottom = binding.videoControls.paddingBottom
        private val progressTick = object : Runnable {
            override fun run() {
                updateProgress()
                if (player?.isPlaying == true) {
                    handler.postDelayed(this, PROGRESS_INTERVAL_MS)
                }
            }
        }

        private val playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        updateDuration()
                        notifyImageReady()
                        if (active && !userPaused) {
                            play()
                        }
                    }
                    Player.STATE_ENDED -> {
                        updateProgress()
                        updatePlayPauseIcon()
                        stopProgress()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayPauseIcon()
                if (isPlaying) {
                    startProgress()
                } else {
                    stopProgress()
                    updateProgress()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                stopProgress()
                updatePlayPauseIcon()
                if (active) {
                    Toast.makeText(
                        binding.root.context,
                        R.string.viewer_video_error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        private val seekListener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val duration = currentDuration()
                val target = duration * progress / SEEK_MAX
                binding.videoCurrentTime.text = DateUtils.formatDuration(target)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val duration = currentDuration()
                val target = duration * (seekBar?.progress ?: 0) / SEEK_MAX
                player?.seekTo(target)
                isSeeking = false
                updateProgress()
            }
        }

        init {
            binding.videoSeek.setOnSeekBarChangeListener(seekListener)
            ViewCompat.setOnApplyWindowInsetsListener(binding.videoControls) { view, insets ->
                val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
                view.updatePadding(bottom = controlsBasePaddingBottom + bottom)
                insets
            }
            ViewCompat.requestApplyInsets(binding.videoControls)
        }

        fun bind(media: Media, position: Int, active: Boolean) {
            this.media = media
            this.position = position
            this.active = active
            this.userPaused = false
            this.isSeeking = false

            releasePlayer()
            binding.viewerImage.setOnClickListener { onPageClick() }
            binding.videoPlayer.setOnClickListener { onPageClick() }
            binding.videoPlayPause.setOnClickListener { togglePlayPause() }

            if (media.mediaType == MediaType.VIDEO) {
                bindVideo(media)
            } else {
                bindImage(media)
            }
        }

        private fun bindImage(media: Media) {
            binding.viewerImage.visibility = View.VISIBLE
            binding.videoPlayer.visibility = View.GONE
            binding.videoControls.visibility = View.GONE
            binding.videoPlayPause.visibility = View.GONE

            binding.viewerImage.load(media.uri) {
                crossfade(false)
                listener(
                    onSuccess = { _, _ -> notifyImageReady() },
                    onError = { _, _ -> notifyImageReady() }
                )
            }
        }

        private fun bindVideo(media: Media) {
            binding.viewerImage.visibility = View.GONE
            binding.videoPlayer.visibility = View.VISIBLE
            binding.videoControls.visibility = View.VISIBLE
            binding.videoPlayPause.visibility = View.VISIBLE

            binding.videoSeek.progress = 0
            binding.videoCurrentTime.text = DateUtils.formatDuration(0)
            binding.videoTotalTime.text = DateUtils.formatDuration(media.duration)

            val exoPlayer = ExoPlayer.Builder(binding.root.context).build()
            player = exoPlayer
            binding.videoPlayer.player = exoPlayer
            exoPlayer.addListener(playerListener)
            exoPlayer.setMediaItem(MediaItem.fromUri(media.uri))
            exoPlayer.prepare()
            updatePlayPauseIcon()

            if (active && !userPaused) {
                play()
            }
            // 视频没有 Coil 图片回调，主动通知 Fragment 收起首帧占位。
            notifyImageReady()
        }

        fun onAttached() {
            attached = true
            if (active && !userPaused) {
                play()
            }
        }

        fun onDetached() {
            attached = false
            pause()
        }

        fun onActiveChanged(active: Boolean) {
            this.active = active
            if (active && !userPaused) {
                play()
            } else {
                pause()
            }
        }

        private fun play() {
            val exoPlayer = player ?: return
            if (!active || !attached) return
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0)
            }
            exoPlayer.play()
            updatePlayPauseIcon()
            startProgress()
        }

        private fun pause() {
            player?.pause()
            updatePlayPauseIcon()
            stopProgress()
            updateProgress()
        }

        private fun togglePlayPause() {
            val exoPlayer = player ?: return
            if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                userPaused = true
                exoPlayer.pause()
                updatePlayPauseIcon()
                stopProgress()
            } else {
                userPaused = false
                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0)
                }
                exoPlayer.play()
                updatePlayPauseIcon()
                startProgress()
            }
        }

        private fun updatePlayPauseIcon() {
            val playing = player?.isPlaying == true
            binding.videoPlayPause.setImageResource(
                if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow
            )
            binding.videoPlayPause.contentDescription = binding.root.context.getString(
                if (playing) R.string.viewer_pause else R.string.viewer_play
            )
        }

        private fun startProgress() {
            handler.removeCallbacks(progressTick)
            handler.post(progressTick)
        }

        private fun stopProgress() {
            handler.removeCallbacks(progressTick)
        }

        private fun updateDuration() {
            binding.videoTotalTime.text = DateUtils.formatDuration(currentDuration())
        }

        private fun currentDuration(): Long {
            val playerDuration = player?.duration ?: 0L
            return if (playerDuration > 0L) {
                playerDuration
            } else {
                media?.duration?.coerceAtLeast(0L) ?: 0L
            }
        }

        private fun updateProgress() {
            val exoPlayer = player ?: return
            val duration = currentDuration()
            val current = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (!isSeeking && duration > 0L) {
                binding.videoSeek.progress =
                    (current * SEEK_MAX / duration).toInt().coerceIn(0, SEEK_MAX)
            }
            binding.videoCurrentTime.text = DateUtils.formatDuration(current)
            binding.videoTotalTime.text = DateUtils.formatDuration(duration)
        }

        private fun notifyImageReady() {
            onImageReady(position)
        }

        fun release() {
            releasePlayer()
        }

        private fun releasePlayer() {
            stopProgress()
            binding.videoPlayer.player = null
            player?.removeListener(playerListener)
            player?.release()
            player = null
        }
    }

    companion object {
        private const val PAYLOAD_PLAY = "payload_play"
        private const val PAYLOAD_PAUSE = "payload_pause"
        private const val SEEK_MAX = 1000
        private const val PROGRESS_INTERVAL_MS = 250L
    }
}
