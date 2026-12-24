@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.swbasmx.mogmo.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.model.TotalesGlobales
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MonthlyReportFragment
import com.swbasmx.mogmo.ui.theme.MogmoTheme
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
    val monthlySpending: List<Pair<String, Long>>,
    val recentMovements: List<MovimientoGlobal>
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
                        openMovements = { (requireActivity() as MainActivity).showMovements() },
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
                        .map { (month, total) -> Dates.monthLabel(month.atDay(1).toEpochDay()) to total },
                    main.repositorio.listarTodosMovimientos().take(3)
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
    openMovements: () -> Unit,
    monthlyReport: () -> Unit
) {
    var addOpen by remember { mutableStateOf(false) }
    var actionsOpen by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 24.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_mogmo_mark_flat), contentDescription = null,
                    tint = Color.Unspecified, modifier = Modifier.size(32.dp))
                Text(stringResource(R.string.app_name), modifier = Modifier.padding(start = 10.dp).weight(1f),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Box {
                    IconButton(onClick = { actionsOpen = true }) {
                        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                    }
                    DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                        listOf(R.string.monthly_close to monthlyReport,
                            R.string.export_all_csv to exportAll,
                            R.string.import_data to importCsv).forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                actionsOpen = false
                                action()
                            })
                        }
                    }
                }
            }
        }
    ) { insets ->
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)
            ) {
                item { FinancialOverview(data.totals, data.accounts.size) }
                if (data.accounts.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.empty_home_title), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(R.string.empty_home_sub))
                            Button(onClick = { addOpen = true }) { Text(stringResource(R.string.empty_home_cta)) }
                        }
                    }
                }
                if (data.accounts.isNotEmpty()) {
                    item { SectionHeading(R.string.home_accounts, R.string.home_add_account) { addOpen = true } }
                    items(data.accounts, key = { "account_${it.first.id}" }) { (account, summary) ->
                        AccountRow(account, summary, openAccount, editAccount, deleteAccount, exportCsv, exportExcel)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (data.recentMovements.isNotEmpty()) {
                    item { SectionHeading(R.string.home_activity, R.string.home_see_movements, openMovements) }
                    items(data.recentMovements, key = { "recent_${it.movimiento.id}" }) { movement ->
                        RecentMovementRow(movement, openMovements)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (data.monthlySpending.isNotEmpty()) {
                    item { MonthlySpending(data.monthlySpending) }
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
                             shape = RoundedCornerShape(12.dp)
                        ) { Text(stringResource(label), Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium) }
                    }
            }
        }
    }
}

@Composable
private fun FinancialOverview(totals: TotalesGlobales, count: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.home_overview), modifier = Modifier.padding(top = 22.dp),
        style = MaterialTheme.typography.labelMedium, color = muted, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.home_your_money), modifier = Modifier.padding(top = 5.dp),
        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.home_net_worth), style = MaterialTheme.typography.bodyMedium, color = muted)
        Text(Money.format(totals.patrimonio), style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.home_account_total, count), style = MaterialTheme.typography.bodySmall,
            color = muted)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(vertical = 19.dp), verticalAlignment = Alignment.CenterVertically) {
        OverviewMetric(R.string.total_debt, totals.deuda, Modifier.weight(1f))
        Box(Modifier.size(width = 1.dp, height = 50.dp)
            .background(MaterialTheme.colorScheme.outlineVariant))
        OverviewMetric(R.string.preview_saved, totals.ahorrado,
            Modifier.weight(1f).padding(start = 18.dp))
    }
    if (totals.porCobrar != 0L || totals.invertido != 0L) {
        Text("${stringResource(R.string.receivable)} ${Money.format(totals.porCobrar)}  ·  " +
            "${stringResource(R.string.invested)} ${Money.format(totals.invertido)}",
            style = MaterialTheme.typography.bodySmall, color = muted,
            maxLines = 2, modifier = Modifier.padding(bottom = 12.dp))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun OverviewMetric(label: Int, value: Long, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Money.format(value), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SectionHeading(title: Int, action: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(stringResource(action), style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun RecentMovementRow(item: MovimientoGlobal, openMovements: () -> Unit) {
    val movement = item.movimiento
    val sign = if (movement.categoria in setOf(Categoria.INGRESO, Categoria.CARGO, Categoria.APORTE)) "+" else "−"
    Surface(onClick = openMovements, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                Icon(painterResource(R.drawable.ic_list), contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(movement.concepto, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.cuentaNombre, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Text("$sign${Money.format(movement.montoCentavos)}", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 122.dp))
        }
    }
}

@Composable
private fun MonthlySpending(bars: List<Pair<String, Long>>) {
    val max = bars.maxOf { it.second }.coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(stringResource(R.string.home_spending), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            bars.forEach { (month, total) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        Modifier.fillMaxWidth().height((12f + (total.toFloat() / max * 78f)).dp),
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (total == max) 1f else 0.55f)
                    ) {}
                    Text(month, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AccountRow(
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
    Surface(onClick = { open(account) }, modifier = Modifier.fillMaxWidth(), color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ImageView(it) },
                update = { AccountAvatar.load(it, account) },
                modifier = Modifier.size(40.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(account.nombre, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(Money.format(amount), modifier = Modifier.widthIn(max = 118.dp),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.menu_more))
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
    }
}
