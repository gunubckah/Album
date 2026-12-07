package com.hongshengli.album.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.hongshengli.album.R
import com.hongshengli.album.databinding.FragmentSettingsBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupThemeRadio()
        setupColumnsRadio()
        setupTrashButton()
        observeState()
    }

    private fun setupThemeRadio() {
        binding.themeRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.radio_light -> "light"
                R.id.radio_dark -> "dark"
                else -> "system"
            }
            viewModel.setThemeMode(mode)
            applyTheme(mode)
        }
    }

    private fun setupColumnsRadio() {
        binding.columnsRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            val columns = when (checkedId) {
                R.id.radio_2_columns -> 2
                R.id.radio_4_columns -> 4
                else -> 3
            }
            viewModel.setGridColumns(columns)
        }
    }

    private fun setupTrashButton() {
        binding.btnTrash.setOnClickListener {
            findNavController().navigate(R.id.action_settings_to_trash)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.themeMode.collect { mode ->
                        val radioId = when (mode) {
                            "light" -> R.id.radio_light
                            "dark" -> R.id.radio_dark
                            else -> R.id.radio_system
                        }
                        binding.themeRadioGroup.check(radioId)
                    }
                }
                launch {
                    viewModel.gridColumns.collect { columns ->
                        val radioId = when (columns) {
                            2 -> R.id.radio_2_columns
                            4 -> R.id.radio_4_columns
                            else -> R.id.radio_3_columns
                        }
                        binding.columnsRadioGroup.check(radioId)
                    }
                }
            }
        }
    }

    private fun applyTheme(mode: String) {
        val nightMode = when (mode) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
