package com.hongshengli.album.ui.media

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.hongshengli.album.R
import com.hongshengli.album.databinding.FragmentMediaGridBinding
import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.ui.common.applyTopSystemBarPadding
import com.hongshengli.album.ui.media.adapter.MediaGridAdapter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MediaGridFragment : Fragment() {

    private var _binding: FragmentMediaGridBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MediaGridViewModel by viewModels()
    private lateinit var adapter: MediaGridAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMediaGridBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.root.applyTopSystemBarPadding()

        val albumName = arguments?.getString("albumName") ?: ""
        binding.toolbar.title = albumName

        binding.toolbar.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        setupRecyclerView()
        setupFilterChips()
        observeState()
    }

    private fun setupRecyclerView() {
        adapter = MediaGridAdapter(
            onClick = { media, position ->
                if (viewModel.isMultiSelectMode.value) {
                    viewModel.toggleSelection(media.id)
                } else {
                    val bundle = Bundle().apply {
                        putInt("startIndex", position)
                        putLong(
                            "bucketId",
                            arguments?.getLong("bucketId") ?: Album.ALL_PHOTOS_ID
                        )
                        putString("mediaType", viewModel.mediaTypeFilter.value.name)
                        putString("startUri", media.uri.toString())
                    }
                    findNavController().navigate(R.id.action_media_grid_to_viewer, bundle)
                }
            },
            onLongClick = { media ->
                viewModel.enterMultiSelectMode(media.id)
            }
        )

        binding.mediaRecyclerView.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.mediaRecyclerView.adapter = adapter
    }

    private fun setupFilterChips() {
        binding.chipAll.isChecked = true
        binding.chipAll.setOnClickListener {
            viewModel.setMediaTypeFilter(MediaType.ALL)
        }
        binding.chipImages.setOnClickListener {
            viewModel.setMediaTypeFilter(MediaType.IMAGE)
        }
        binding.chipVideos.setOnClickListener {
            viewModel.setMediaTypeFilter(MediaType.VIDEO)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                                binding.mediaRecyclerView.visibility = View.GONE
                                binding.emptyText.visibility = View.GONE
                            }
                            is UiState.Success -> {
                                binding.progressBar.visibility = View.GONE
                                if (state.data.isEmpty()) {
                                    binding.mediaRecyclerView.visibility = View.GONE
                                    binding.emptyText.visibility = View.VISIBLE
                                } else {
                                    binding.mediaRecyclerView.visibility = View.VISIBLE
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
                launch {
                    viewModel.selectedIds.collect { ids ->
                        adapter.selectedIds = ids
                        adapter.isMultiSelectMode = viewModel.isMultiSelectMode.value
                        if (viewModel.isMultiSelectMode.value) {
                            binding.toolbar.title = "已选 ${ids.size} 项"
                        }
                    }
                }
            }
        }
    }

    private fun shareSelected() {
        val uris = viewModel.getSelectedMediaUris()
        if (uris.isEmpty()) return

        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "分享到"))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
