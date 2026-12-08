package com.hongshengli.album.ui.album

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hongshengli.album.R
import com.hongshengli.album.databinding.FragmentAlbumListBinding
import com.hongshengli.album.ui.album.adapter.AlbumAdapter
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.ui.common.applyTopSystemBarPadding
import com.hongshengli.album.ui.common.permission.PermissionHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AlbumListFragment : Fragment() {

    private var _binding: FragmentAlbumListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AlbumListViewModel by viewModels()
    private lateinit var adapter: AlbumAdapter
    private var contentInitialized = false
    private var permissionRequestInFlight = false
    private var permissionDialog: AlertDialog? = null
    private var stateJob: Job? = null

    private val permissionPrefs by lazy {
        requireContext().getSharedPreferences(PERMISSION_PREFS, Context.MODE_PRIVATE)
    }

    private var hasRequestedMediaPermission = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRequestInFlight = false
        if (!isAdded || _binding == null) return@registerForActivityResult
        if (PermissionHelper.hasMediaAccess(requireContext())) {
            permissionDialog?.dismiss()
            setupContentIfNeeded()
        } else {
            showPermissionPlaceholder()
            showPermissionDialog()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAlbumListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        hasRequestedMediaPermission = permissionPrefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
        binding.root.applyTopSystemBarPadding()
        binding.emptyText.setOnClickListener { onPermissionCardClick() }

        if (!PermissionHelper.hasMediaAccess(requireContext())) {
            if (!hasRequestedMediaPermission && !shouldShowPermissionRationale()) {
                // 首次进入：自动拉起系统权限申请，不先弹 App 对话框
                requestMediaPermissions()
            } else {
                // 已申请过或被永久拒绝：只展示提示卡片，避免反复弹系统框
                showPermissionPlaceholder()
            }
            return
        }

        setupContentIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        if (permissionRequestInFlight) return

        if (PermissionHelper.hasMediaAccess(requireContext())) {
            permissionDialog?.dismiss()
            if (!contentInitialized) {
                setupContentIfNeeded()
            }
        } else {
            // 用户可能在系统设置里撤销了权限，需要清掉旧内容并回到授权卡片
            if (contentInitialized) {
                resetContentForPermissionLoss()
            }
            showPermissionPlaceholder()
        }
    }

    private fun setupContentIfNeeded() {
        if (contentInitialized) return
        contentInitialized = true
        binding.emptyText.setOnClickListener(null)
        binding.emptyText.text = "暂无相册"
        setupRecyclerView()
        observeState()
        viewModel.loadAlbums()
    }

    private fun requestMediaPermissions() {
        if (!isAdded || permissionRequestInFlight) return

        hasRequestedMediaPermission = true
        permissionPrefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()

        permissionRequestInFlight = true
        binding.emptyText.visibility = View.GONE
        binding.albumRecyclerView.visibility = View.GONE
        binding.progressBar.visibility = View.VISIBLE
        permissionLauncher.launch(PermissionHelper.getRequiredPermissions())
    }

    private fun shouldShowPermissionRationale(): Boolean {
        return PermissionHelper.getRequiredPermissions().any { permission ->
            shouldShowRequestPermissionRationale(permission)
        }
    }

    private fun onPermissionCardClick() {
        if (!isAdded) return

        if (shouldShowPermissionRationale()) {
            // 普通拒绝：直接再次申请
            requestMediaPermissions()
        } else {
            // 系统设置里撤销或永久拒绝：只能去设置页重新开启
            openAppSettings()
        }
    }

    private fun showPermissionPlaceholder() {
        val canRequest = shouldShowPermissionRationale()
        binding.progressBar.visibility = View.GONE
        binding.albumRecyclerView.visibility = View.GONE
        binding.emptyText.visibility = View.VISIBLE
        binding.emptyText.text = if (canRequest) {
            "需要照片和视频权限\n点击此处授予权限"
        } else {
            "需要照片和视频权限\n点击此处前往设置"
        }
        binding.emptyText.setOnClickListener { onPermissionCardClick() }
    }

    private fun showPermissionDialog() {
        if (!isAdded || permissionDialog?.isShowing == true) return

        val canRequest = shouldShowPermissionRationale()
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle("需要照片和视频权限")
            .setMessage("相册需要读取设备上的照片和视频，才能显示所有照片。")

        if (canRequest) {
            builder
                .setPositiveButton("授予权限") { _, _ ->
                    requestMediaPermissions()
                }
                .setNegativeButton("前往设置") { _, _ ->
                    openAppSettings()
                }
        } else {
            // 权限被系统标记为不再询问（例如在设置中关闭），
            // 再次 requestPermissions 不会弹系统面板，直接引导去设置。
            builder
                .setPositiveButton("前往设置") { _, _ ->
                    openAppSettings()
                }
                .setNegativeButton("取消", null)
        }

        val dialog = builder.create()
        dialog.setOnDismissListener {
            if (permissionDialog === dialog) {
                permissionDialog = null
            }
        }
        permissionDialog = dialog
        dialog.show()
    }

    private fun openAppSettings() {
        if (!isAdded) return
        permissionDialog?.dismiss()
        startActivity(PermissionHelper.createSettingsIntent(requireContext()))
    }

    private fun resetContentForPermissionLoss() {
        contentInitialized = false
        stateJob?.cancel()
        stateJob = null
        if (::adapter.isInitialized) {
            adapter.submitList(null)
        }
        binding.albumRecyclerView.adapter = null
        binding.albumRecyclerView.visibility = View.GONE
        binding.progressBar.visibility = View.GONE
    }

    private fun setupRecyclerView() {
        adapter = AlbumAdapter { album ->
            val bundle = Bundle().apply {
                putLong("bucketId", album.id)
                putString("albumName", album.name)
            }
            findNavController().navigate(R.id.action_album_to_media_grid, bundle)
        }

        binding.albumRecyclerView.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.albumRecyclerView.adapter = adapter
    }

    private fun observeState() {
        stateJob = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is UiState.Loading -> {
                            binding.progressBar.visibility = View.VISIBLE
                            binding.albumRecyclerView.visibility = View.GONE
                            binding.emptyText.visibility = View.GONE
                        }
                        is UiState.Success -> {
                            binding.progressBar.visibility = View.GONE
                            if (state.data.isEmpty()) {
                                binding.albumRecyclerView.visibility = View.GONE
                                binding.emptyText.visibility = View.VISIBLE
                            } else {
                                binding.albumRecyclerView.visibility = View.VISIBLE
                                binding.emptyText.visibility = View.GONE
                                adapter.submitList(state.data)
                            }
                        }
                        is UiState.Error -> {
                            binding.progressBar.visibility = View.GONE
                            binding.emptyText.visibility = View.VISIBLE
                            binding.emptyText.text = state.message
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Fragment 返回栈中会保留实例但销毁 View；下次 onViewCreated 必须重新绑定
        // RecyclerView 和状态订阅，否则 contentInitialized 仍为 true，页面会空白。
        contentInitialized = false
        stateJob?.cancel()
        stateJob = null
        permissionDialog?.dismiss()
        permissionDialog = null
        _binding = null
    }

    companion object {
        private const val PERMISSION_PREFS = "permission_prefs"
        private const val KEY_PERMISSION_REQUESTED = "media_permission_requested"
    }
}
