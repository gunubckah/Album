package com.hongshengli.album.ui.viewer

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import coil3.load
import coil3.request.crossfade
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hongshengli.album.R
import com.hongshengli.album.databinding.FragmentImageViewerBinding
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.utils.DateUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale

@AndroidEntryPoint
class ImageViewerFragment : Fragment() {

    private var _binding: FragmentImageViewerBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ViewerViewModel by viewModels()

    private var pagerAdapter: ViewerPagerAdapter? = null
    private var pagerInitialized = false
    private var overlayDismissed = false
    private var isImmersive = false
    private var isClosing = false
    private var previousLightStatusBars: Boolean? = null
    private var previousLightNavigationBars: Boolean? = null
    private var pendingDeleteMedia: Media? = null

    /**
     * Android 11+ 删除其它应用创建的媒体需要系统确认；
     * Android 10 的可恢复安全异常也复用这个入口。
     */
    private val deleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val media = pendingDeleteMedia
        pendingDeleteMedia = null
        if (result.resultCode == Activity.RESULT_OK && media != null) {
            onMediaDeleted(media)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentImageViewerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toolbar.setNavigationOnClickListener {
            closeViewer()
        }
        binding.btnMore.setOnClickListener {
            showOverflowMenu()
        }
        binding.menuScrim.setOnClickListener {
            dismissOverflowMenu()
        }
        binding.menuShare.setOnClickListener {
            dismissOverflowMenu()
            shareCurrentMedia()
        }
        binding.menuDetails.setOnClickListener {
            dismissOverflowMenu()
            showCurrentMediaDetails()
        }
        binding.menuDelete.setOnClickListener {
            dismissOverflowMenu()
            confirmDeleteCurrentMedia()
        }
        binding.toolbar.navigationIcon?.setTint(Color.WHITE)

        // 系统返回也走同一套退出动画：先收掉预览页工具栏，只让图片缩小淡出，
        // 避免和下面网格页的标题叠在一起闪一下。
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (binding.menuPanel.visibility == View.VISIBLE) {
                        dismissOverflowMenu()
                    } else {
                        closeViewer()
                    }
                }
            }
        )

        applySystemBarInsets()
        useLightSystemBarIcons()
        startContentZoom()

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                viewModel.setCurrentIndex(position)
                updateTitle(position)
                pagerAdapter?.setActivePosition(position)
            }
        })

        loadStartFrame()
        observeState()

        // 首帧兜底：如果 Coil 回调异常没有触发，也不能让占位图一直盖住 ViewPager。
        binding.root.postDelayed({
            if (isAdded && pagerInitialized) {
                revealPager()
            }
        }, OVERLAY_SAFETY_MS)
    }

    /**
     * 只缩放图片内容，不缩放整页。Fragment 根布局保持纯黑，
     * 这样从网格进入时不会把底下的网格/标题透出来，也不会出现黑帧。
     */
    private fun startContentZoom() {
        binding.previewOverlay.scaleX = START_SCALE
        binding.previewOverlay.scaleY = START_SCALE
        binding.viewPager.scaleX = START_SCALE
        binding.viewPager.scaleY = START_SCALE

        binding.previewOverlay.post {
            if (!isAdded || _binding == null) return@post
            val interpolator = DecelerateInterpolator()
            binding.previewOverlay.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(CONTENT_ZOOM_MS)
                .setInterpolator(interpolator)
                .start()
            binding.viewPager.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(CONTENT_ZOOM_MS)
                .setInterpolator(interpolator)
                .start()
        }
    }

    /**
     * 点击缩略图时已经拿到 URI，先用它铺满首帧。
     * 这张图通常还在 Coil 的缩略图缓存里，能在页面创建后的第一帧就显示，
     * 不会先露出一帧纯黑再慢慢解码。
     */
    private fun loadStartFrame() {
        val startUri = viewModel.startUri
        if (startUri == null) {
            binding.previewOverlay.visibility = View.GONE
            overlayDismissed = true
            return
        }

        binding.previewOverlay.visibility = View.VISIBLE
        binding.previewOverlay.alpha = 1f
        binding.previewOverlay.load(startUri) {
            crossfade(false)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is UiState.Loading -> Unit
                        is UiState.Success -> {
                            if (state.data.isEmpty()) {
                                if (pagerInitialized) {
                                    closeViewer()
                                } else {
                                    binding.toolbar.title = "没有可预览的照片"
                                    binding.previewOverlay.visibility = View.GONE
                                    overlayDismissed = true
                                }
                            } else if (!pagerInitialized) {
                                setupPager(state.data)
                            } else {
                                refreshPager(state.data)
                            }
                        }
                        is UiState.Error -> {
                            binding.toolbar.title = state.message
                            binding.previewOverlay.visibility = View.GONE
                            overlayDismissed = true
                        }
                    }
                }
            }
        }
    }

    private fun setupPager(mediaList: List<Media>) {
        if (pagerInitialized) return
        pagerInitialized = true

        val adapter = ViewerPagerAdapter(
            onImageReady = { position ->
                if (position == binding.viewPager.currentItem) {
                    revealPager()
                }
            },
            onPageClick = { toggleImmersive() }
        )
        pagerAdapter = adapter
        binding.viewPager.adapter = adapter
        adapter.submitList(mediaList)

        val target = mediaList.indexOfFirst { it.uri == viewModel.startUri }
            .takeIf { it >= 0 }
            ?: viewModel.startIndex.coerceIn(0, mediaList.lastIndex)
        binding.viewPager.setCurrentItem(target, false)
        pagerAdapter?.setActivePosition(target)
        binding.viewPager.alpha = if (overlayDismissed) 1f else 0f
        updateTitle(target)
    }

    /**
     * 删除或 MediaStore 内容变化后，保持 ViewPager 当前页并刷新页数。
     */
    private fun refreshPager(mediaList: List<Media>) {
        val adapter = pagerAdapter ?: return
        val target = binding.viewPager.currentItem.coerceIn(0, mediaList.lastIndex)
        adapter.submitList(mediaList)
        if (binding.viewPager.currentItem != target) {
            binding.viewPager.setCurrentItem(target, false)
        }
        pagerAdapter?.setActivePosition(target)
        updateTitle(target)
    }

    private fun revealPager() {
        if (overlayDismissed || _binding == null) return
        overlayDismissed = true

        binding.viewPager.animate()
            .alpha(1f)
            .setDuration(REVEAL_DURATION_MS)
            .start()

        binding.previewOverlay.animate()
            .alpha(0f)
            .setDuration(REVEAL_DURATION_MS)
            .withEndAction {
                _binding?.previewOverlay?.visibility = View.GONE
            }
            .start()
    }

    private fun updateTitle(position: Int) {
        val count = pagerAdapter?.itemCount ?: 0
        if (count > 0) {
            binding.toolbar.title = "${position + 1} / $count"
        }
    }

    private fun showOverflowMenu() {
        if (binding.menuPanel.visibility == View.VISIBLE) {
            dismissOverflowMenu()
            return
        }

        binding.menuScrim.visibility = View.VISIBLE
        binding.menuPanel.visibility = View.VISIBLE
        binding.menuPanel.alpha = 0f
        binding.menuPanel.translationY = -8f * resources.displayMetrics.density
        binding.menuPanel.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(MENU_ANIMATION_MS)
            .start()
    }

    private fun dismissOverflowMenu() {
        val binding = _binding ?: return
        binding.menuScrim.visibility = View.GONE
        val panel = binding.menuPanel
        if (panel.visibility != View.VISIBLE) return
        panel.animate().cancel()
        panel.visibility = View.GONE
        panel.alpha = 1f
        panel.translationY = 0f
    }

    private fun shareCurrentMedia() {
        val media = viewModel.currentMedia() ?: return
        val mimeType = media.mimeType.takeIf { it.isNotBlank() }
            ?: if (media.mediaType == MediaType.VIDEO) "video/*" else "image/*"

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, media.uri)
            clipData = ClipData.newRawUri(media.displayName.ifBlank { "media" }, media.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        runCatching {
            startActivity(
                Intent.createChooser(sendIntent, getString(R.string.viewer_share_chooser))
            )
        }.onFailure {
            Toast.makeText(requireContext(), R.string.viewer_share_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCurrentMediaDetails() {
        val media = viewModel.currentMedia() ?: return
        val unknown = getString(R.string.viewer_details_unknown)
        val type = when (media.mediaType) {
            MediaType.VIDEO -> "视频"
            MediaType.IMAGE -> "照片"
            else -> unknown
        }
        val location = if (media.latitude != null && media.longitude != null) {
            String.format(Locale.US, "%.6f, %.6f", media.latitude, media.longitude)
        } else {
            unknown
        }

        val details = buildString {
            appendLine(getString(R.string.viewer_details_name, media.displayName.ifBlank { unknown }))
            appendLine(getString(R.string.viewer_details_type, type))
            if (media.width > 0 && media.height > 0) {
                appendLine(getString(R.string.viewer_details_resolution, media.width, media.height))
            }
            appendLine(getString(R.string.viewer_details_size, DateUtils.formatFileSize(media.size)))
            if (media.mediaType == MediaType.VIDEO && media.duration > 0) {
                appendLine(
                    getString(
                        R.string.viewer_details_duration,
                        DateUtils.formatDuration(media.duration)
                    )
                )
            }
            appendLine(getString(R.string.viewer_details_taken, formatTakenTime(media)))
            appendLine(
                getString(
                    R.string.viewer_details_added,
                    formatDateTimeOrUnknown(media.dateAdded)
                )
            )
            appendLine(
                getString(
                    R.string.viewer_details_album,
                    media.bucketName.ifBlank { unknown }
                )
            )
            append(getString(R.string.viewer_details_location, location))
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.viewer_details_title)
            .setMessage(details)
            .setPositiveButton(R.string.viewer_details_close, null)
            .show()
    }

    private fun formatTakenTime(media: Media): String {
        if (media.dateTaken <= 0L) {
            return formatDateTimeOrUnknown(media.dateAdded)
        }
        // DATE_TAKEN 在部分设备/媒体上是毫秒，DATE_ADDED 是秒。
        val seconds = if (media.dateTaken > 10_000_000_000L) {
            media.dateTaken / 1000
        } else {
            media.dateTaken
        }
        return DateUtils.formatDateTime(seconds)
    }

    private fun formatDateTimeOrUnknown(seconds: Long): String {
        return if (seconds > 0L) {
            DateUtils.formatDateTime(seconds)
        } else {
            getString(R.string.viewer_details_unknown)
        }
    }

    private fun confirmDeleteCurrentMedia() {
        val media = viewModel.currentMedia() ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.viewer_delete_title)
            .setMessage(R.string.viewer_delete_message)
            .setNegativeButton(R.string.viewer_delete_cancel, null)
            .setPositiveButton(R.string.viewer_delete_confirm) { _, _ ->
                deleteMedia(media)
            }
            .show()
    }

    private fun deleteMedia(media: Media) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(
                    requireContext().contentResolver,
                    listOf(media.uri)
                )
            }.onSuccess { pendingIntent ->
                pendingDeleteMedia = media
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            }.onFailure {
                showDeleteFailed()
            }
            return
        }

        // Android 10 及以下没有系统批量删除 API，直接删除；
        // Android 10 若遇到可恢复安全异常，再用系统授权 IntentSender 继续。
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.deleteMedia(media)
                .onSuccess { onMediaDeleted(media) }
                .onFailure { error ->
                    val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        (error as? RecoverableSecurityException)
                            ?.userAction
                            ?.actionIntent
                            ?.intentSender
                    } else {
                        null
                    }
                    if (sender != null) {
                        pendingDeleteMedia = media
                        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    } else {
                        showDeleteFailed()
                    }
                }
        }
    }

    private fun onMediaDeleted(media: Media) {
        if (!isAdded) return
        viewModel.removeMedia(media.id)
        val remaining = (viewModel.uiState.value as? UiState.Success)?.data.orEmpty()
        Toast.makeText(requireContext(), R.string.viewer_delete_success, Toast.LENGTH_SHORT).show()
        if (remaining.isEmpty()) {
            closeViewer()
        }
    }

    private fun showDeleteFailed() {
        Toast.makeText(requireContext(), R.string.viewer_delete_failed, Toast.LENGTH_SHORT).show()
    }

    private fun closeViewer() {
        if (!isAdded || isClosing) return
        isClosing = true
        dismissOverflowMenu()
        // 先收起预览页工具栏，避免返回时和网格页标题叠在一起。
        // 进入时的缩放已经做过，返回不再叠加动画，保证退出干净、不闪。
        binding.toolbar.visibility = View.GONE
        findNavController().navigateUp()
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.toolbar) { toolbar, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            toolbar.updatePadding(top = top)
            insets
        }

        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun useLightSystemBarIcons() {
        val window = requireActivity().window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        previousLightStatusBars = controller.isAppearanceLightStatusBars
        previousLightNavigationBars = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    private fun restoreSystemBarIcons() {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        previousLightStatusBars?.let { controller.isAppearanceLightStatusBars = it }
        previousLightNavigationBars?.let { controller.isAppearanceLightNavigationBars = it }
    }

    private fun toggleImmersive() {
        isImmersive = !isImmersive
        if (isImmersive) {
            enterImmersiveMode()
        } else {
            exitImmersiveMode()
        }
    }

    private fun enterImmersiveMode() {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        binding.toolbar.visibility = View.GONE
    }

    private fun exitImmersiveMode() {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
        _binding?.toolbar?.visibility = View.VISIBLE
    }

    override fun onResume() {
        super.onResume()
        pagerAdapter?.setResumed(true)
    }

    override fun onPause() {
        super.onPause()
        // 分享面板、系统删除授权等场景会先暂停当前页，
        // 离开前暂停视频并收起菜单，回到页面后再恢复自动播放。
        pagerAdapter?.setResumed(false)
        dismissOverflowMenu()
    }

    override fun onDestroyView() {
        dismissOverflowMenu()
        pagerAdapter?.releaseAll()
        if (isImmersive) {
            exitImmersiveMode()
        }
        restoreSystemBarIcons()
        super.onDestroyView()
        pagerAdapter = null
        _binding = null
    }

    companion object {
        private const val REVEAL_DURATION_MS = 180L
        private const val CONTENT_ZOOM_MS = 260L
        private const val START_SCALE = 0.92f
        private const val OVERLAY_SAFETY_MS = 1200L
        private const val MENU_ANIMATION_MS = 120L
    }
}
