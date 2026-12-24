package com.swbasmx.mogmo.ui.settings

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.R as MaterialR
import com.swbasmx.mogmo.AboutActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.databinding.FragmentSettingsBinding
import com.swbasmx.mogmo.sync.SyncManager
import com.swbasmx.mogmo.ui.dialog.SyncDialogFragment
import com.swbasmx.mogmo.model.Accent
import com.swbasmx.mogmo.util.Moneda
import com.swbasmx.mogmo.util.ThemeManager
import com.swbasmx.mogmo.widget.SavingsWidgets

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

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

        styleToggleGroup(
            binding.themeGroup,
            binding.btnThemeSystem,
            binding.btnThemeLight,
            binding.btnThemeDark
        )
        styleToggleGroup(
            binding.languageGroup,
            binding.btnLangSystem,
            binding.btnLangEs,
            binding.btnLangEn
        )

        binding.themeGroup.check(
            when (AppSettings.prefs.tema) {
                "light" -> R.id.btnThemeLight
                "dark" -> R.id.btnThemeDark
                else -> R.id.btnThemeSystem
            }
        )
        binding.languageGroup.check(
            when (AppSettings.prefs.idioma) {
                "es" -> R.id.btnLangEs
                "en" -> R.id.btnLangEn
                else -> R.id.btnLangSystem
            }
        )

        binding.themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val value = when (checkedId) {
                R.id.btnThemeLight -> "light"
                R.id.btnThemeDark -> "dark"
                else -> "system"
            }
            if (value != AppSettings.prefs.tema) {
                AppSettings.setTema(value)
                ThemeManager.applyNightMode(requireContext())
            }
        }

        binding.languageGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val value = when (checkedId) {
                R.id.btnLangEs -> "es"
                R.id.btnLangEn -> "en"
                else -> "system"
            }
            if (value != AppSettings.prefs.idioma) {
                AppSettings.setIdioma(value)
                ThemeManager.applyLanguage(value)
            }
        }

        binding.widgetTransparentSwitch.isChecked = AppSettings.prefs.widgetTransparent
        binding.widgetTransparentSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked != AppSettings.prefs.widgetTransparent) {
                AppSettings.setWidgetTransparent(checked)
                SavingsWidgets.refresh(requireContext())
            }
        }

        renderColors()
        renderCurrencyValue()

        binding.currencyRow.setOnClickListener { showCurrencyDialog() }
        parentFragmentManager.setFragmentResultListener(
            "sync_changed",
            viewLifecycleOwner
        ) { _, _ -> renderSyncValue() }
        binding.syncRow.setOnClickListener {
            SyncDialogFragment().show(parentFragmentManager, "sync")
        }
        binding.aboutRow.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }
        renderSyncValue()

        val version = try {
            requireContext().packageManager
                .getPackageInfo(requireContext().packageName, 0).versionName ?: "1.1.0"
        } catch (_: Exception) {
            "1.1.0"
        }
        binding.aboutVersion.text = getString(R.string.about_version, version)
    }

    private fun renderSyncValue() {
        val email = SyncManager.email(requireContext())
        binding.syncValue.text = if (email != null && SyncManager.isLoggedIn(requireContext())) {
            getString(R.string.sync_connected, email)
        } else {
            getString(R.string.sync_not_connected)
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) renderSyncValue()
    }

    private fun renderCurrencyValue() {
        val moneda = Moneda.fromCode(AppSettings.prefs.moneda)
        binding.currencyValue.text = "${moneda.codigo} · ${getString(moneda.nombreRes)}"
    }

    private fun showCurrencyDialog() {
        val monedas = Moneda.entries
        val names = monedas.map {
            "${it.codigo} · ${getString(it.nombreRes)}"
        }.toTypedArray()
        val actual = monedas.indexOfFirst { it.codigo == AppSettings.prefs.moneda }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_currency)
            .setSingleChoiceItems(names, actual.coerceAtLeast(0)) { dialog, which ->
                AppSettings.setMoneda(monedas[which].codigo)
                dialog.dismiss()
                requireActivity().recreate()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun renderColors() {
        binding.colorRow.removeAllViews()
        val selected = Accent.fromKey(AppSettings.prefs.accent)
        for (accent in Accent.entries) {
            val dot = View(requireContext()).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accent.previewColor)
                    if (accent == selected) {
                        setStroke(
                            dp(3),
                            MaterialColors.getColor(binding.root, MaterialR.attr.colorOnSurface)
                        )
                    }
                }
                contentDescription = accent.key
                isFocusable = true
                isClickable = true
                setOnClickListener {
                    if (AppSettings.prefs.accent != accent.key) {
                        AppSettings.setAccent(accent.key)
                        requireActivity().recreate()
                    }
                }
            }
            val lp = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = dp(4)
            }
            binding.colorRow.addView(dot, lp)
        }
    }

    private fun styleToggleGroup(group: MaterialButtonToggleGroup, vararg buttons: MaterialButton) {
        val accent = MaterialColors.getColor(group, MaterialR.attr.colorPrimary)
        val onAccent = MaterialColors.getColor(group, MaterialR.attr.colorOnPrimary)
        val container = MaterialColors.getColor(group, MaterialR.attr.colorPrimaryContainer)
        val onContainer = MaterialColors.getColor(group, MaterialR.attr.colorOnPrimaryContainer)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val background = ColorStateList(states, intArrayOf(accent, container))
        val foreground = ColorStateList(states, intArrayOf(onAccent, onContainer))
        buttons.forEach { button ->
            button.backgroundTintList = background
            button.setTextColor(foreground)
            button.strokeWidth = 0
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
