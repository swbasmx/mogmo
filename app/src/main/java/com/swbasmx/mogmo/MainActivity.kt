package com.swbasmx.mogmo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.data.Repositorio
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.databinding.ActivityMainBinding
import com.swbasmx.mogmo.export.AccountExportData
import com.swbasmx.mogmo.export.CsvExporter
import com.swbasmx.mogmo.export.XlsxExporter
import com.swbasmx.mogmo.importcsv.CsvImporter
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.sync.SyncManager
import com.swbasmx.mogmo.ui.debt.ComposeDebtDetailFragment
import com.swbasmx.mogmo.ui.home.ComposeHomeFragment
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.ui.investment.InvestmentDetailFragment
import com.swbasmx.mogmo.ui.savings.ComposeSavingsDetailFragment
import com.swbasmx.mogmo.ui.movements.ComposeMovementsFragment
import com.swbasmx.mogmo.ui.settings.ComposeSettingsFragment
import com.swbasmx.mogmo.util.ThemeManager
import com.swbasmx.mogmo.widget.SavingsWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    val repositorio by lazy { Repositorio(this) }
    val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    private var pendingExportAccountId: Long? = null
    private var pendingCsvAccountId: Long? = null
    private var pendingCsvCategories: Set<Categoria>? = null
    private var pendingCsvMonth: YearMonth? = null
    private var appliedAccent: String? = null
    private var selectedNavId: Int = R.id.nav_home
    private var lastInsets: WindowInsetsCompat? = null

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
            val accountId = pendingExportAccountId
            pendingExportAccountId = null
            if (uri != null && accountId != null) exportAccountTo(accountId, uri)
        }

    private val csvLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val accountId = pendingCsvAccountId
            val categories = pendingCsvCategories
            val month = pendingCsvMonth
            pendingCsvAccountId = null
            pendingCsvCategories = null
            pendingCsvMonth = null
            if (uri != null) exportCsvTo(accountId, categories, month, uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) previewImport(uri)
        }

    private val templateLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) writeTemplate(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedAccent = AppSettings.prefs.accent
        ThemeManager.applyAccent(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            selectedNavId = R.id.nav_home
            binding.bottomNav.selectedItemId = R.id.nav_home
            showRoot(ComposeHomeFragment())
        } else {
            selectedNavId = savedInstanceState.getInt(KEY_NAV, R.id.nav_home)
            binding.bottomNav.selectedItemId = selectedNavId
            setBottomNavVisible(savedInstanceState.getBoolean(KEY_NAV_VISIBLE, true))
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == selectedNavId &&
                binding.bottomNav.visibility == View.VISIBLE &&
                supportFragmentManager.backStackEntryCount == 0
            ) {
                return@setOnItemSelectedListener true
            }
            selectedNavId = item.itemId
            when (item.itemId) {
                R.id.nav_home -> showRoot(ComposeHomeFragment())
                R.id.nav_movements -> showRoot(ComposeMovementsFragment())
                R.id.nav_settings -> showRoot(ComposeSettingsFragment())
            }
            true
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            lastInsets = insets
            applyInsets(insets)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                    setBottomNavVisible(true)
                } else {
                    finish()
                }
            }
        })

        if (savedInstanceState == null) handleWidgetIntent(intent)
        SavingsWidgets.refresh(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent == null) return
        val accountId = intent.getLongExtra(EXTRA_WIDGET_ACCOUNT, 0L)
        if (accountId <= 0L) return
        val action = intent.getStringExtra(EXTRA_WIDGET_ACTION)
        intent.removeExtra(EXTRA_WIDGET_ACCOUNT)
        intent.removeExtra(EXTRA_WIDGET_ACTION)
        lifecycleScope.launch {
            val cuenta = withContext(Dispatchers.IO) {
                repositorio.obtenerCuenta(accountId)
            } ?: return@launch
            openAccount(cuenta)
            if (action == WIDGET_ACTION_CONTRIBUTE) {
                supportFragmentManager.executePendingTransactions()
                MovementDialog.newInstance(accountId, Categoria.APORTE)
                    .show(supportFragmentManager, "aporte_widget")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (appliedAccent != null && appliedAccent != AppSettings.prefs.accent) {
            recreate()
            return
        }
        SyncManager.request(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_NAV, selectedNavId)
        outState.putBoolean(KEY_NAV_VISIBLE, binding.bottomNav.visibility == View.VISIBLE)
        super.onSaveInstanceState(outState)
    }

    private fun showRoot(fragment: Fragment) {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        setBottomNavVisible(true)
    }

    private fun setBottomNavVisible(visible: Boolean) {
        binding.bottomNav.visibility = if (visible) View.VISIBLE else View.GONE
        binding.bottomDivider.visibility = if (visible) View.VISIBLE else View.GONE
        lastInsets?.let { applyInsets(it) }
    }

    private fun applyInsets(insets: WindowInsetsCompat) {
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val navVisible = binding.bottomNav.visibility == View.VISIBLE
        binding.fragmentContainer.updatePadding(
            top = bars.top,
            bottom = if (navVisible) 0 else bars.bottom
        )
        binding.bottomNav.updatePadding(bottom = if (navVisible) bars.bottom else 0)
    }

    fun showHome() {
        selectedNavId = R.id.nav_home
        if (binding.bottomNav.selectedItemId != R.id.nav_home) {
            binding.bottomNav.selectedItemId = R.id.nav_home
        }
        showRoot(ComposeHomeFragment())
    }

    fun openFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
        setBottomNavVisible(false)
    }

    fun openAccount(cuenta: Cuenta) {
        val fragment = when (cuenta.tipo) {
            CuentaTipo.DEUDA -> ComposeDebtDetailFragment.newInstance(cuenta.id)
            CuentaTipo.INVERSION -> InvestmentDetailFragment.newInstance(cuenta.id)
            CuentaTipo.AHORRO -> ComposeSavingsDetailFragment.newInstance(cuenta.id)
        }
        openFragment(fragment)
    }

    fun notifyDataChanged() {
        dataChanged.tryEmit(Unit)
        SavingsWidgets.refresh(this)
        SyncManager.request(this)
    }

    // ------------------------------------------------------------- exportar

    fun exportAccount(cuenta: Cuenta) {
        pendingExportAccountId = cuenta.id
        exportLauncher.launch(suggestedFileName(cuenta.nombre))
    }

    private fun exportAccountTo(accountId: Long, uri: Uri) {
        lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                try {
                    val cuenta = repositorio.obtenerCuenta(accountId) ?: return@withContext null
                    val movimientos = repositorio.listarMovimientos(accountId)
                    val resumen = repositorio.resumen(accountId)
                    val duraciones = repositorio.duraciones(accountId)
                    AccountExportData(cuenta, movimientos, resumen, duraciones)
                } catch (e: Exception) {
                    null
                }
            }
            if (data == null) {
                Toast.makeText(this@MainActivity, R.string.export_error, Toast.LENGTH_LONG).show()
                return@launch
            }
            // Las gráficas se dibujan con Views: se generan en el hilo principal.
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { output ->
                    XlsxExporter(this@MainActivity).export(data, output)
                } != null
            } catch (e: Exception) {
                false
            }
            Toast.makeText(
                this@MainActivity,
                if (ok) R.string.export_success else R.string.export_error,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun exportCsv(
        accountId: Long? = null,
        categories: Set<Categoria>? = null,
        fileName: String? = null,
        month: YearMonth? = null
    ) {
        pendingCsvAccountId = accountId
        pendingCsvCategories = categories
        pendingCsvMonth = month
        csvLauncher.launch(fileName ?: csvName(accountId, month))
    }

    private fun exportCsvTo(
        accountId: Long?,
        categories: Set<Categoria>?,
        month: YearMonth?,
        uri: Uri
    ) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        CsvExporter.export(repositorio, output, accountId, categories, month)
                    } != null
                } catch (_: Exception) {
                    false
                }
            }
            Toast.makeText(
                this@MainActivity,
                if (ok) R.string.export_success else R.string.export_error,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun csvName(accountId: Long?, month: YearMonth? = null): String {
        val name = if (accountId != null) {
            try {
                repositorio.obtenerCuenta(accountId)?.nombre ?: "Mogmo"
            } catch (_: Exception) {
                "Mogmo"
            }
        } else "Mogmo"
        val safe = name.replace(Regex("[^A-Za-z0-9áéíóúÁÉÍÓÚñÑ_-]"), "_")
        val suffix = month?.toString() ?: LocalDate.now().format(DateTimeFormatter.ISO_DATE)
        return "${safe}_$suffix.csv"
    }

    private fun suggestedFileName(nombre: String): String {
        val safe = nombre.replace(Regex("[^A-Za-z0-9áéíóúÁÉÍÓÚñÑ_-]"), "_")
        val date = LocalDate.now().format(DateTimeFormatter.ISO_DATE)
        return "${safe}_$date.xlsx"
    }

    // -------------------------------------------------------------- importar

    fun showImportDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_data)
            .setItems(
                arrayOf(
                    getString(R.string.select_file),
                    getString(R.string.download_template)
                )
            ) { _, which ->
                when (which) {
                    0 -> importLauncher.launch(arrayOf("*/*"))
                    1 -> templateLauncher.launch("plantilla_importacion.csv")
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun previewImport(uri: Uri) {
        lifecycleScope.launch {
            val preview = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openInputStream(uri)?.use { CsvImporter.parse(it, this@MainActivity) }
                } catch (e: Exception) {
                    null
                }
            }
            if (preview == null) {
                Toast.makeText(this@MainActivity, R.string.import_error, Toast.LENGTH_LONG).show()
                return@launch
            }
            if (preview.groups.isEmpty()) {
                val detalle = preview.errors.take(8).joinToString("\n")
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle(R.string.import_preview_title)
                    .setMessage(
                        if (detalle.isBlank()) getString(R.string.import_error)
                        else detalle
                    )
                    .setPositiveButton(R.string.cancel, null)
                    .show()
                return@launch
            }

            val resumen = buildString {
                appendLine("${getString(R.string.import_preview_accounts)}: ${preview.totalCuentas}")
                appendLine("${getString(R.string.import_preview_movements)}: ${preview.totalMovimientos}")
                if (preview.errors.isNotEmpty()) {
                    appendLine("${getString(R.string.import_preview_errors)}: ${preview.errors.size}")
                    appendLine()
                    preview.errors.take(6).forEach { appendLine("• $it") }
                    if (preview.errors.size > 6) {
                        appendLine(getString(R.string.import_errors_more, preview.errors.size - 6))
                    }
                }
            }

            MaterialAlertDialogBuilder(this@MainActivity)
                .setTitle(R.string.import_preview_title)
                .setMessage(resumen)
                .setPositiveButton(R.string.import_merge) { _, _ ->
                    doImport(preview, reemplazar = false)
                }
                .setNeutralButton(R.string.import_replace) { _, _ ->
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle(R.string.import_replace)
                        .setMessage(R.string.import_replace_warning)
                        .setPositiveButton(R.string.confirm) { _, _ ->
                            doImport(preview, reemplazar = true)
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun doImport(
        preview: com.swbasmx.mogmo.model.ImportPreview,
        reemplazar: Boolean
    ) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    repositorio.importar(preview.groups, reemplazar)
                } catch (e: Exception) {
                    null
                }
            }
            if (result == null) {
                Toast.makeText(this@MainActivity, R.string.import_error, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    "${getString(R.string.import_success)}: " +
                        getString(
                            R.string.import_success_detail,
                            result.movimientosInsertados,
                            result.cuentasCreadas
                        ),
                    Toast.LENGTH_LONG
                ).show()
                showHome()
                notifyDataChanged()
            }
        }
    }

    private fun writeTemplate(uri: Uri) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(CsvImporter.PLANTILLA)
                    } ?: return@withContext false
                    true
                } catch (e: Exception) {
                    false
                }
            }
            Toast.makeText(
                this@MainActivity,
                if (ok) R.string.template_saved else R.string.template_error,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACCOUNT = "widget_account"
        const val EXTRA_WIDGET_ACTION = "widget_action"
        const val WIDGET_ACTION_CONTRIBUTE = "contribute"

        private const val KEY_NAV = "selected_nav"
        private const val KEY_NAV_VISIBLE = "nav_visible"
        private const val XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
