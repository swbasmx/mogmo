@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.swbasmx.mogmo.ui.home

import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.model.Accent
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.model.TotalesGlobales
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MonthlyReportFragment
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.AccountAvatar
import com.swbasmx.mogmo.util.Money
import com.swbasmx.mogmo.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HomeData(
    val totals: TotalesGlobales,
    val accounts: List<Pair<Cuenta, Resumen>>,
    val monthlySpending: List<Pair<String, Long>>
)

class ComposeHomeFragment : Fragment() {
    private var data by mutableStateOf<HomeData?>(null)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ComposeView(requireContext()).apply {
            consumeWindowInsets = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MogmoTheme {
                    HomeScreen(
                        data = data,
                        openAccount = { (requireActivity() as MainActivity).openAccount(it) },
                        createAccount = { type ->
                            AccountDialog.newInstance(type).show(parentFragmentManager, "create_account")
                        },
                        editAccount = { account ->
                            AccountDialog.newInstance(account.tipo, account.id)
                                .show(parentFragmentManager, "edit_account")
                        },
                        deleteAccount = ::confirmDelete,
                        exportCsv = { (requireActivity() as MainActivity).exportCsv(it.id) },
                        exportExcel = { (requireActivity() as MainActivity).exportAccount(it) },
                        exportAll = { (requireActivity() as MainActivity).exportCsv() },
                        importCsv = { (requireActivity() as MainActivity).showImportDialog() },
                        monthlyReport = { MonthlyReportFragment().show(parentFragmentManager, "monthly_report") }
                    )
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                main.dataChanged.collect { load() }
            }
        }
        load()
    }

    override fun onResume() {
        super.onResume()
        if (view != null) load()
    }

    private fun load() {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val accounts = main.repositorio.listarCuentas()
                HomeData(
                    main.repositorio.totalesGlobales(),
                    accounts.map { it to main.repositorio.resumen(it.id) },
                    accounts.flatMap { main.repositorio.listarMovimientos(it.id) }
                        .filter { it.categoria in setOf(Categoria.INVERSION, Categoria.GASTO, Categoria.GASTO_EXTRA) }
                        .groupBy { Dates.yearMonth(it.fecha) }
                        .mapValues { (_, movements) -> movements.sumOf { it.montoCentavos } }
                        .toList().sortedBy { it.first }.takeLast(6)
                        .map { (month, total) -> Dates.monthLabel(month.atDay(1).toEpochDay()) to total }
                )
            }
            data = loaded
        }
    }

    private fun confirmDelete(account: Cuenta) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        (requireActivity() as MainActivity).repositorio.eliminarCuenta(account.id)
                    }
                    Toast.makeText(requireContext(), R.string.account_deleted, Toast.LENGTH_SHORT).show()
                    (requireActivity() as MainActivity).notifyDataChanged()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

@Composable
private fun MogmoTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val accent = Color(Accent.fromKey(AppSettings.prefs.accent).previewColor)
    val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val dark = when (AppSettings.prefs.tema) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val scheme = if (dark) darkColorScheme(
        primary = lerp(accent, Color.White, 0.48f), onPrimary = Color(0xFF101712),
        surface = Color(0xFF151D19), onSurface = Color(0xFFF0F3EE),
        surfaceContainer = Color(0xFF25332A),
        primaryContainer = lerp(accent, Color.Black, 0.57f), onPrimaryContainer = Color.White
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White,
        surface = Color(0xFFFAF9F6), onSurface = Color(0xFF1D2520),
        surfaceContainer = Color(0xFFECEFE8),
        primaryContainer = Color(0xFFDDF3E8), onPrimaryContainer = Color(0xFF103D2B)
    )
    val manrope = remember { FontFamily(Font(R.font.manrope)) }
    val defaults = remember { Typography() }
    val typography = remember(manrope) {
        Typography(
            headlineLarge = defaults.headlineLarge.copy(fontFamily = manrope),
            headlineSmall = defaults.headlineSmall.copy(fontFamily = manrope),
            titleLarge = defaults.titleLarge.copy(fontFamily = manrope),
            titleMedium = defaults.titleMedium.copy(fontFamily = manrope),
            bodyMedium = defaults.bodyMedium.copy(fontFamily = manrope),
            bodySmall = defaults.bodySmall.copy(fontFamily = manrope),
            labelLarge = defaults.labelLarge.copy(fontFamily = manrope),
            labelMedium = defaults.labelMedium.copy(fontFamily = manrope)
        )
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        shapes = Shapes(large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp)),
        typography = typography,
        content = content
    )
}

@Composable
private fun HomeScreen(
    data: HomeData?,
    openAccount: (Cuenta) -> Unit,
    createAccount: (CuentaTipo) -> Unit,
    editAccount: (Cuenta) -> Unit,
    deleteAccount: (Cuenta) -> Unit,
    exportCsv: (Cuenta) -> Unit,
    exportExcel: (Cuenta) -> Unit,
    exportAll: () -> Unit,
    importCsv: () -> Unit,
    monthlyReport: () -> Unit
) {
    var addOpen by remember { mutableStateOf(false) }
    var actionsOpen by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                subtitle = { Text(stringResource(R.string.onboarding_note)) },
                actions = {
                    Box {
                        TextButton(onClick = { actionsOpen = true }) { Text(stringResource(R.string.menu_more)) }
                        DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                            listOf(
                                R.string.monthly_close to monthlyReport,
                                R.string.export_all_csv to exportAll,
                                R.string.import_data to importCsv
                            ).forEach { (label, action) ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                    actionsOpen = false
                                    action()
                                })
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addOpen = true },
                text = { Text(stringResource(R.string.add), fontWeight = FontWeight.Bold) },
                icon = { Text("+", fontSize = 26.sp) }
            )
        }
    ) { insets ->
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { FinancialHero(data.totals, data.accounts.size) }
                if (data.monthlySpending.isNotEmpty()) {
                    item { MonthlySpending(data.monthlySpending) }
                }
                if (data.accounts.isEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(stringResource(R.string.empty_home_title), style = MaterialTheme.typography.headlineSmall)
                                Text(stringResource(R.string.empty_home_sub))
                                Button(onClick = { addOpen = true }) { Text(stringResource(R.string.empty_home_cta)) }
                            }
                        }
                    }
                }
                listOf(
                    CuentaTipo.DEUDA to R.string.debts,
                    CuentaTipo.AHORRO to R.string.savings_goals,
                    CuentaTipo.INVERSION to R.string.investments
                ).forEach { (type, title) ->
                    val group = data.accounts.filter { it.first.tipo == type }
                    if (group.isNotEmpty()) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${group.size}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        items(group, key = { it.first.id }) { (account, summary) ->
                            AccountCard(account, summary, openAccount, editAccount, deleteAccount, exportCsv, exportExcel)
                        }
                    }
                }
            }
        }
    }
    if (addOpen) {
        ModalBottomSheet(onDismissRequest = { addOpen = false }) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.add), style = MaterialTheme.typography.headlineSmall)
                listOf(CuentaTipo.DEUDA to R.string.debt, CuentaTipo.AHORRO to R.string.savings_goal, CuentaTipo.INVERSION to R.string.investment)
                    .forEach { (type, label) ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                addOpen = false
                                createAccount(type)
                            },
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(22.dp)
                        ) { Text(stringResource(label), Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium) }
                    }
            }
        }
    }
}

@Composable
private fun FinancialHero(totals: TotalesGlobales, count: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(36.dp)
    ) {
        Column(Modifier.padding(26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.home_hero_label), style = MaterialTheme.typography.labelLarge)
            Text(Money.format(totals.patrimonio), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.home_hero_accounts, count), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroMetric(stringResource(R.string.total_debt), Money.format(totals.deuda), Modifier.weight(1f))
                HeroMetric(stringResource(R.string.preview_saved), Money.format(totals.ahorrado), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroMetric(stringResource(R.string.receivable), Money.format(totals.porCobrar), Modifier.weight(1f))
                HeroMetric(stringResource(R.string.invested), Money.format(totals.invertido), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MonthlySpending(bars: List<Pair<String, Long>>) {
    val max = bars.maxOf { it.second }.coerceAtLeast(1L)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.report_last_six), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                bars.forEach { (month, total) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            Modifier.fillMaxWidth().height((12f + (total.toFloat() / max * 78f)).dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = if (total == max) 1f else 0.55f)
                        ) {}
                        Text(month, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountCard(
    account: Cuenta,
    summary: Resumen,
    open: (Cuenta) -> Unit,
    edit: (Cuenta) -> Unit,
    delete: (Cuenta) -> Unit,
    csv: (Cuenta) -> Unit,
    excel: (Cuenta) -> Unit
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val amount = when (account.tipo) {
        CuentaTipo.DEUDA -> summary.saldoDeuda
        CuentaTipo.AHORRO -> summary.ahorrado
        CuentaTipo.INVERSION -> summary.costoTotal
    }
    val description = when (account.tipo) {
        CuentaTipo.DEUDA -> context.getString(R.string.account_type_debt, Labels(context).direccion(account.direccion))
        CuentaTipo.AHORRO -> context.getString(R.string.goal_due, Money.format(account.metaCentavos))
        CuentaTipo.INVERSION -> if (account.usarIngresos && summary.ingresos > 0) context.getString(
            R.string.account_roi_summary, Money.formatPercent(summary.roi), Money.formatSigned(summary.utilidad)
        ) else context.getString(R.string.investment)
    }
    Card(onClick = { open(account) }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ImageView(it) },
                    update = { AccountAvatar.load(it, account) },
                    modifier = Modifier.size(48.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(account.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        val actions = listOfNotNull(
                            R.string.edit_account to edit,
                            R.string.export_csv to csv,
                            if (account.tipo != CuentaTipo.AHORRO) R.string.export_excel to excel else null,
                            R.string.delete_account to delete
                        )
                        actions.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                menuOpen = false
                                action(account)
                            })
                        }
                    }
                }
            }
            Text(Money.format(amount), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            if (account.tipo == CuentaTipo.AHORRO && account.metaCentavos > 0L) {
                LinearProgressIndicator(
                    progress = { (summary.ahorrado.toFloat() / account.metaCentavos).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
            }
        }
    }
}
