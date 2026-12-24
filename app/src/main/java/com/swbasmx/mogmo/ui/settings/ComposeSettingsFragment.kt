@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.swbasmx.mogmo.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.AboutActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.model.Accent
import com.swbasmx.mogmo.sync.SyncManager
import com.swbasmx.mogmo.ui.dialog.SyncDialogFragment
import com.swbasmx.mogmo.ui.theme.MogmoTheme
import com.swbasmx.mogmo.util.Moneda
import com.swbasmx.mogmo.util.ThemeManager
import com.swbasmx.mogmo.widget.SavingsWidgets

class ComposeSettingsFragment : Fragment() {
    private var syncEmail by mutableStateOf<String?>(null)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            consumeWindowInsets = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            val version = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.1.0"
            } catch (_: Exception) {
                "1.1.0"
            }
            setContent {
                MogmoTheme {
                    SettingsScreen(
                        version = version,
                        syncEmail = syncEmail,
                        onTheme = { value ->
                            if (value != AppSettings.prefs.tema) {
                                AppSettings.setTema(value)
                                ThemeManager.applyNightMode(requireContext())
                            }
                        },
                        onLanguage = { value ->
                            if (value != AppSettings.prefs.idioma) {
                                AppSettings.setIdioma(value)
                                ThemeManager.applyLanguage(value)
                            }
                        },
                        onAccent = { accent ->
                            if (accent.key != AppSettings.prefs.accent) {
                                AppSettings.setAccent(accent.key)
                                requireActivity().recreate()
                            }
                        },
                        onCurrency = ::showCurrencyDialog,
                        onWidgetTransparency = { value ->
                            AppSettings.setWidgetTransparent(value)
                            SavingsWidgets.refresh(requireContext())
                        },
                        onSync = { SyncDialogFragment().show(parentFragmentManager, "sync") },
                        onAbout = { startActivity(Intent(requireContext(), AboutActivity::class.java)) }
                    )
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        parentFragmentManager.setFragmentResultListener("sync_changed", viewLifecycleOwner) { _, _ -> refreshSync() }
        refreshSync()
    }

    override fun onResume() {
        super.onResume()
        refreshSync()
    }

    private fun refreshSync() {
        if (context != null) syncEmail = SyncManager.email(requireContext())
            ?.takeIf { SyncManager.isLoggedIn(requireContext()) }
    }

    private fun showCurrencyDialog() {
        val currencies = Moneda.entries
        val names = currencies.map { "${it.codigo} · ${getString(it.nombreRes)}" }.toTypedArray()
        val selected = currencies.indexOfFirst { it.codigo == AppSettings.prefs.moneda }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_currency)
            .setSingleChoiceItems(names, selected) { dialog, which ->
                AppSettings.setMoneda(currencies[which].codigo)
                dialog.dismiss()
                requireActivity().recreate()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

@Composable
private fun SettingsScreen(
    version: String,
    syncEmail: String?,
    onTheme: (String) -> Unit,
    onLanguage: (String) -> Unit,
    onAccent: (Accent) -> Unit,
    onCurrency: () -> Unit,
    onWidgetTransparency: (Boolean) -> Unit,
    onSync: () -> Unit,
    onAbout: () -> Unit
) {
    val prefs = AppSettings.prefs
    var selectedTheme by remember { mutableStateOf(prefs.tema) }
    var selectedLanguage by remember { mutableStateOf(prefs.idioma) }
    var selectedAccent by remember { mutableStateOf(Accent.fromKey(prefs.accent)) }
    var widgetTransparent by remember { mutableStateOf(prefs.widgetTransparent) }
    val currency = Moneda.fromCode(prefs.moneda)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) },
                subtitle = { Text(stringResource(R.string.settings_sub)) },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        }
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { SettingsHeading(stringResource(R.string.settings_appearance)) }
            item {
                SettingsPanel {
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(3) { index ->
                            val values = listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark)
                            val (key, label) = values[index]
                            FilterChip(selected = selectedTheme == key, onClick = {
                                selectedTheme = key
                                onTheme(key)
                            }, label = { Text(stringResource(label)) })
                        }
                    }
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(3) { index ->
                            val values = listOf("system" to R.string.language_system, "es" to R.string.language_spanish, "en" to R.string.language_english)
                            val (key, label) = values[index]
                            FilterChip(selected = selectedLanguage == key, onClick = {
                                selectedLanguage = key
                                onLanguage(key)
                            }, label = { Text(stringResource(label)) })
                        }
                    }
                    Text(stringResource(R.string.settings_color), style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(Accent.entries.size) { index ->
                            val accent = Accent.entries[index]
                            FilterChip(
                                selected = selectedAccent == accent,
                                onClick = { selectedAccent = accent; onAccent(accent) },
                                label = { Text(if (accent == Accent.INK) stringResource(R.string.accent_ink)
                                    else accent.key.replaceFirstChar { it.uppercaseChar() }) },
                                leadingIcon = {
                                    Box(Modifier.size(18.dp).background(Color(accent.previewColor), CircleShape))
                                }
                            )
                        }
                    }
                }
            }
            item { SettingsHeading(stringResource(R.string.settings_data)) }
            item {
                SettingsAction(stringResource(R.string.settings_currency), "${currency.codigo} · ${stringResource(currency.nombreRes)}", onCurrency)
            }
            item {
                SettingsAction(
                    stringResource(R.string.settings_sync),
                    syncEmail?.let { stringResource(R.string.sync_connected, it) } ?: stringResource(R.string.sync_not_connected),
                    onSync
                )
            }
            item {
                SettingsPanel {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(stringResource(R.string.settings_widget_transparent), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = widgetTransparent, onCheckedChange = {
                            widgetTransparent = it
                            onWidgetTransparency(it)
                        })
                    }
                }
            }
            item {
                Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
            }
            item { SettingsHeading(stringResource(R.string.settings_about)) }
            item { SettingsAction(stringResource(R.string.about_title), stringResource(R.string.about_version, version), onAbout) }
        }
    }
}

@Composable
private fun SettingsHeading(label: String) {
    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun SettingsPanel(content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun SettingsAction(title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
