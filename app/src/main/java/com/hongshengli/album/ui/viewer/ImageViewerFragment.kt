package com.hongshengli.album.ui.viewer

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.activity.OnBackPressedCallback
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
import com.hongshengli.album.databinding.FragmentImageViewerBinding
import com.hongshengli.album.ui.common.UiState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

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

        // 系统返回也走同一套退出动画：先收掉预览页工具栏，只让图片缩小淡出，
        // 避免和下面网格页的标题叠在一起闪一下。
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    closeViewer()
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
                                binding.toolbar.title = "没有可预览的照片"
                                binding.previewOverlay.visibility = View.GONE
                                overlayDismissed = true
                            } else {
                                setupPager(state.data)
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

    private fun setupPager(mediaList: List<com.hongshengli.album.domain.model.Media>) {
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

        val target = viewModel.startIndex.coerceIn(0, mediaList.lastIndex)
        binding.viewPager.setCurrentItem(target, false)
        binding.viewPager.alpha = if (overlayDismissed) 1f else 0f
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

    private fun closeViewer() {
        if (!isAdded || isClosing) return
        isClosing = true

        // 先收起预览页工具栏，避免返回时和网格页标题叠在一起。
        // 进入时的缩放已经做过，返回不再叠加动画，保证退出干净、不闪。
        binding.toolbar.visibility = View.GONE
        binding.bottomBar.visibility = View.GONE
        findNavController().navigateUp()
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.toolbar) { toolbar, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            toolbar.updatePadding(top = top)
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomBar) { bottomBar, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            bottomBar.updatePadding(bottom = bottom)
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
        binding.bottomBar.visibility = View.GONE
    }

    private fun exitImmersiveMode() {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
        _binding?.toolbar?.visibility = View.VISIBLE
        _binding?.bottomBar?.visibility = View.VISIBLE
    }

    override fun onDestroyView() {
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
    }
}
