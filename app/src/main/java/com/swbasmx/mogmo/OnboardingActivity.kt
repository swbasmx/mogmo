package com.swbasmx.mogmo

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.appcompat.app.AppCompatDelegate
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.databinding.ActivityOnboardingBinding
import com.swbasmx.mogmo.model.Accent
import com.swbasmx.mogmo.util.Moneda
import com.swbasmx.mogmo.util.ThemeManager

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private var selectedLanguage = "system"
    private var selectedCurrency = Moneda.MXN
    private var selectedTheme = "system"
    private var selectedAccent = Accent.GREEN

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyAccent(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        if (AppSettings.prefs.onboardingDone) {
            startMain()
            return
        }

        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        selectedLanguage = AppSettings.prefs.idioma
        selectedCurrency = Moneda.fromCode(AppSettings.prefs.moneda)
        selectedTheme = AppSettings.prefs.tema
        selectedAccent = Accent.fromKey(AppSettings.prefs.accent)

        binding.startButton.setOnClickListener {
            binding.welcomePage.visibility = View.GONE
            binding.privacyPage.visibility = View.VISIBLE
        }
        binding.skipButton.setOnClickListener { finishWithDefaults() }
        binding.privacyBack.setOnClickListener {
            binding.privacyPage.visibility = View.GONE
            binding.welcomePage.visibility = View.VISIBLE
        }
        binding.privacyContinue.setOnClickListener {
            binding.privacyPage.visibility = View.GONE
            binding.personalizePage.visibility = View.VISIBLE
        }
        binding.continueButton.setOnClickListener { saveAndContinue() }

        binding.languageGroup.check(
            when (selectedLanguage) {
                "es" -> R.id.btnEs
                "en" -> R.id.btnEn
                else -> R.id.btnSystemLang
            }
        )
        binding.languageGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedLanguage = when (checkedId) {
                R.id.btnEs -> "es"
                R.id.btnEn -> "en"
                else -> "system"
            }
        }

        binding.themeGroup.check(
            when (selectedTheme) {
                "light" -> R.id.btnThemeLight
                "dark" -> R.id.btnThemeDark
                else -> R.id.btnThemeSystem
            }
        )
        binding.themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedTheme = when (checkedId) {
                R.id.btnThemeLight -> "light"
                R.id.btnThemeDark -> "dark"
                else -> "system"
            }
        }

        renderCurrencies()
        renderColors()
    }

    private fun renderCurrencies() {
        binding.currencyGrid.removeAllViews()
        for (moneda in Moneda.entries) {
            val selected = moneda == selectedCurrency
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(64)
                contentDescription = "${moneda.codigo} · ${getString(moneda.nombreRes)}"
                isSelected = selected
                setPadding(dp(8), dp(12), dp(8), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(if (selected) Color.WHITE else Color.parseColor("#22FFFFFF"))
                    setStroke(dp(1), if (selected) Color.WHITE else Color.parseColor("#33FFFFFF"))
                }
                setOnClickListener {
                    selectedCurrency = moneda
                    renderCurrencies()
                }
            }
            val code = TextView(this).apply {
                text = moneda.codigo
                setTextColor(if (selected) Color.parseColor("#1C1B1F") else Color.WHITE)
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
            }
            val name = TextView(this).apply {
                text = getString(moneda.nombreRes)
                setTextColor(if (selected) Color.parseColor("#49454F") else Color.parseColor("#E6FFFFFF"))
                textSize = 13f
                gravity = Gravity.CENTER
                maxLines = 2
            }
            cell.addView(code)
            cell.addView(name)
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            binding.currencyGrid.addView(cell, lp)
        }
    }

    private fun renderColors() {
        binding.colorRow.removeAllViews()
        for (accent in Accent.entries) {
            val selected = accent == selectedAccent
            val dot = View(this).apply {
                contentDescription = accent.key
                isSelected = selected
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accent.previewColor)
                    if (selected) setStroke(dp(3), Color.WHITE)
                }
                setOnClickListener {
                    selectedAccent = accent
                    renderColors()
                }
            }
            val lp = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(8)
            }
            binding.colorRow.addView(dot, lp)
        }
    }

    private fun finishWithDefaults() {
        AppSettings.prefs.onboardingDone = true
        AppSettings.setIdioma("system")
        AppSettings.setMoneda("MXN")
        AppSettings.setTema("system")
        AppSettings.setAccent("green")
        startMain()
    }

    private fun saveAndContinue() {
        AppSettings.prefs.onboardingDone = true
        AppSettings.setIdioma(selectedLanguage)
        AppSettings.setMoneda(selectedCurrency.codigo)
        AppSettings.setTema(selectedTheme)
        AppSettings.setAccent(selectedAccent.key)

        ThemeManager.applyNightMode(this)

        val targetTag = if (selectedLanguage == "system") "" else selectedLanguage
        val currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (currentTag != targetTag) {
            ThemeManager.applyLanguage(selectedLanguage)
            return
        }
        startMain()
    }

    private fun startMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
