package com.hongshengli.album.ui.album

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
import com.hongshengli.album.databinding.FragmentAlbumListBinding
import com.hongshengli.album.ui.album.adapter.AlbumAdapter
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.ui.common.applyTopSystemBarPadding
import com.hongshengli.album.ui.common.permission.PermissionHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AlbumListFragment : Fragment() {

    private var _binding: FragmentAlbumListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AlbumListViewModel by viewModels()
    private lateinit var adapter: AlbumAdapter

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

        binding.root.applyTopSystemBarPadding()

        if (!PermissionHelper.hasPermissions(requireContext())) {
            // Navigate to permission screen or show permission request
            return
        }

        setupRecyclerView()
        observeState()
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
        viewLifecycleOwner.lifecycleScope.launch {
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
        _binding = null
    }
}
