package com.swbasmx.finanzas

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.finanzas.data.Repositorio
import com.swbasmx.finanzas.databinding.ActivityMainBinding
import com.swbasmx.finanzas.export.AccountExportData
import com.swbasmx.finanzas.export.XlsxExporter
import com.swbasmx.finanzas.importcsv.CsvImporter
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.ui.debt.DebtDetailFragment
import com.swbasmx.finanzas.ui.home.HomeFragment
import com.swbasmx.finanzas.ui.investment.InvestmentDetailFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    val repositorio by lazy { Repositorio(this) }
    val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    private var pendingExportAccountId: Long? = null

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
            val accountId = pendingExportAccountId
            pendingExportAccountId = null
            if (uri != null && accountId != null) exportAccountTo(accountId, uri)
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
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showHome()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                } else {
                    finish()
                }
            }
        })
    }

    fun showHome() {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, HomeFragment())
            .commit()
    }

    fun openFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    fun openAccount(cuenta: Cuenta) {
        val fragment = when (cuenta.tipo) {
            CuentaTipo.DEUDA -> DebtDetailFragment.newInstance(cuenta.id)
            CuentaTipo.INVERSION -> InvestmentDetailFragment.newInstance(cuenta.id)
        }
        openFragment(fragment)
    }

    fun notifyDataChanged() {
        dataChanged.tryEmit(Unit)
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
                    contentResolver.openInputStream(uri)?.use { CsvImporter.parse(it) }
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
        preview: com.swbasmx.finanzas.model.ImportPreview,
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
                    "${getString(R.string.import_success)}: ${result.movimientosInsertados} " +
                        "movimientos, ${result.cuentasCreadas} cuentas",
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
        private const val XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
