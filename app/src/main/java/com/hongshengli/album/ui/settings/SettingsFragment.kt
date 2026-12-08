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
import com.hongshengli.album.ui.common.ThemeMode
import com.hongshengli.album.ui.common.applyTopSystemBarPadding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    /**
     * 代码同步 RadioGroup 选中状态时，不能反过来触发主题切换，
     * 否则 Activity 重建后会再次 setDefaultNightMode，造成明暗来回闪烁。
     */
    private var isSyncingThemeSelection = false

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

        binding.root.applyTopSystemBarPadding()
        setupThemeRadio()
        setupColumnsRadio()
        setupTrashButton()
        observeState()
    }

    private fun setupThemeRadio() {
        binding.themeRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            if (isSyncingThemeSelection) return@setOnCheckedChangeListener

            val mode = when (checkedId) {
                R.id.radio_light -> ThemeMode.LIGHT
                R.id.radio_dark -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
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
                            ThemeMode.LIGHT -> R.id.radio_light
                            ThemeMode.DARK -> R.id.radio_dark
                            else -> R.id.radio_system
                        }
                        if (binding.themeRadioGroup.checkedRadioButtonId != radioId) {
                            isSyncingThemeSelection = true
                            try {
                                binding.themeRadioGroup.check(radioId)
                            } finally {
                                isSyncingThemeSelection = false
                            }
                        }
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
        val nightMode = ThemeMode.toNightMode(mode)
        if (AppCompatDelegate.getDefaultNightMode() == nightMode) return
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
