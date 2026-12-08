package com.hongshengli.album.ui.search

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.hongshengli.album.R
import com.hongshengli.album.databinding.FragmentSearchBinding
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.ui.common.applyTopSystemBarPadding
import com.hongshengli.album.ui.media.adapter.MediaGridAdapter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SearchFragment : Fragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SearchViewModel by viewModels()
    private lateinit var adapter: MediaGridAdapter
    private var scrollRestored = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.root.applyTopSystemBarPadding()
        scrollRestored = false
        // Fragment 视图重建后从 ViewModel 恢复关键词，避免返回时输入框被清空。
        binding.searchEditText.setText(viewModel.query.value)
        binding.searchEditText.setSelection(binding.searchEditText.text?.length ?: 0)
        setupRecyclerView()
        setupSearch()
        observeState()
    }

    private fun setupRecyclerView() {
        adapter = MediaGridAdapter(
            onClick = { media, position ->
                binding.searchEditText.clearFocus()
                (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(binding.searchEditText.windowToken, 0)

                val args = Bundle().apply {
                    putInt("startIndex", position)
                    putString("startUri", media.uri.toString())
                    // 预览页按同一关键词重新查询，保持“第 N 张”与搜索结果一致。
                    putString("searchQuery", viewModel.query.value)
                }
                findNavController().navigate(R.id.action_search_to_viewer, args)
            },
            onLongClick = { }
        )
        binding.searchRecyclerView.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.searchRecyclerView.adapter = adapter
    }

    private fun setupSearch() {
        binding.searchEditText.addTextChangedListener { text ->
            viewModel.onQueryChanged(text?.toString() ?: "")
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is UiState.Loading -> {
                            binding.progressBar.visibility = View.VISIBLE
                            binding.searchRecyclerView.visibility = View.GONE
                            binding.emptyState.visibility = View.GONE
                        }
                        is UiState.Success -> {
                            binding.progressBar.visibility = View.GONE
                            val query = viewModel.query.value
                            if (state.data.isEmpty() && query.isNotBlank()) {
                                binding.searchRecyclerView.visibility = View.GONE
                                binding.emptyState.visibility = View.VISIBLE
                            } else {
                                binding.searchRecyclerView.visibility = View.VISIBLE
                                binding.emptyState.visibility = View.GONE
                                adapter.submitList(state.data) {
                                    if (_binding == null || scrollRestored) return@submitList
                                    scrollRestored = true
                                    val position = viewModel.lastScrollPosition
                                    if (position > 0) {
                                        (binding.searchRecyclerView.layoutManager as? GridLayoutManager)
                                            ?.scrollToPositionWithOffset(position, 0)
                                    }
                                }
                            }
                        }
                        is UiState.Error -> {
                            binding.progressBar.visibility = View.GONE
                            binding.emptyState.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.lastScrollPosition =
            (binding.searchRecyclerView.layoutManager as? GridLayoutManager)
                ?.findFirstVisibleItemPosition()
                ?.coerceAtLeast(0)
                ?: 0
        super.onDestroyView()
        _binding = null
    }
}
