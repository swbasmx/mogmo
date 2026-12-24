@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.swbasmx.mogmo.ui.debt

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.Direccion
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.ui.chart.LineChartView
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.ui.theme.MogmoTheme
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DebtData(val account: Cuenta, val movements: List<Movimiento>, val summary: Resumen)

class ComposeDebtDetailFragment : Fragment() {
    private val accountId get() = requireArguments().getLong(ARG_ACCOUNT_ID)
    private var data by mutableStateOf<DebtData?>(null)
    private var loadFailed by mutableStateOf(false)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ComposeView(requireContext()).apply {
            consumeWindowInsets = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MogmoTheme {
                    DebtScreen(
                        data = data,
                        loadFailed = loadFailed,
                        onBack = { (requireActivity() as MainActivity).onBackPressedDispatcher.onBackPressed() },
                        onRetry = ::load,
                        onEditAccount = { account ->
                            AccountDialog.newInstance(account.tipo, account.id).show(parentFragmentManager, "cuenta_editar")
                        },
                        onExportExcel = { (requireActivity() as MainActivity).exportAccount(it) },
                        onExportCsv = { (requireActivity() as MainActivity).exportCsv(accountId) },
                        onDeleteAccount = ::deleteAccount,
                        onNewMovement = { category -> openMovement(category) },
                        onEditMovement = { movement -> openMovement(movement.categoria, movement.id) },
                        onDeleteMovement = ::deleteMovement,
                        onRestoreMovement = ::restoreMovement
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
        if (view == null) return
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    main.repositorio.obtenerCuenta(accountId)?.let { account ->
                        DebtData(account, main.repositorio.listarMovimientos(accountId), main.repositorio.resumen(accountId))
                    }
                }
            }
            if (result.isSuccess && result.getOrNull() == null) {
                parentFragmentManager.popBackStack()
                return@launch
            }
            result.onSuccess { data = it }
            loadFailed = result.isFailure
        }
    }

    private fun openMovement(category: Categoria, movementId: Long = 0L) {
        MovementDialog.newInstance(accountId, category, movementId)
            .show(parentFragmentManager, if (movementId == 0L) "movimiento_nuevo" else "movimiento_editar")
    }

    private fun deleteMovement(movement: Movimiento, onDone: (Boolean) -> Unit) {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { main.repositorio.eliminarMovimiento(movement.id) }
            }
            if (result.isSuccess) main.notifyDataChanged()
            onDone(result.isSuccess)
        }
    }

    private fun restoreMovement(movement: Movimiento) {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) { main.repositorio.restaurarMovimiento(movement.id) }
            main.notifyDataChanged()
        }
    }

    private fun deleteAccount() {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarCuenta(accountId) }
                    main.showHome()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val ARG_ACCOUNT_ID = "cuenta_id"
        fun newInstance(accountId: Long) = ComposeDebtDetailFragment().apply {
            arguments = Bundle().apply { putLong(ARG_ACCOUNT_ID, accountId) }
        }
    }
}

@Composable
private fun DebtScreen(
    data: DebtData?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEditAccount: (Cuenta) -> Unit,
    onExportExcel: (Cuenta) -> Unit,
    onExportCsv: () -> Unit,
    onDeleteAccount: () -> Unit,
    onNewMovement: (Categoria) -> Unit,
    onEditMovement: (Movimiento) -> Unit,
    onDeleteMovement: (Movimiento, (Boolean) -> Unit) -> Unit,
    onRestoreMovement: (Movimiento) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Movimiento?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val deleted = stringResource(R.string.movement_deleted)
    val undo = stringResource(R.string.undo)
    val failure = stringResource(R.string.movement_action_error)
    val theyOwe = data?.account?.direccion == Direccion.ME_DEBEN

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(data?.account?.nombre ?: stringResource(R.string.debt),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }, enabled = data != null) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val actions = listOf(
                                R.string.edit_account to { data?.account?.let(onEditAccount) },
                                R.string.export_excel to { data?.account?.let(onExportExcel) },
                                R.string.export_csv to onExportCsv,
                                R.string.delete_account to onDeleteAccount
                            )
                            actions.forEach { (label, action) ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                    menuOpen = false
                                    action()
                                })
                            }
                        }
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (data != null) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onNewMovement(Categoria.CARGO) }, modifier = Modifier.weight(1f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
                    Text(stringResource(if (theyOwe) R.string.lend_money else R.string.add_debt), maxLines = 1)
                }
                OutlinedButton(onClick = { onNewMovement(Categoria.ABONO) }, modifier = Modifier.weight(1f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
                    Text(stringResource(if (theyOwe) R.string.collect_money else R.string.register_payment), maxLines = 1)
                }
            }
        }
    ) { insets ->
        when {
            data == null && !loadFailed -> Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            loadFailed -> Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.account_load_error))
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
            }
            data != null -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { DebtSummary(data.summary, data.movements.size) }
                if (data.movements.isNotEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(stringResource(R.string.balance_evolution), style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.balance_evolution_sub), style = MaterialTheme.typography.bodyMedium)
                                val startLabel = stringResource(R.string.start)
                                val points = remember(data.movements, startLabel) {
                                    debtBalancePoints(data.movements, startLabel)
                                }
                                AndroidView(
                                    factory = { LineChartView(it) },
                                    update = { it.setData(points) },
                                    modifier = Modifier.fillMaxWidth().height(190.dp)
                                )
                        }
                    }
                }
                item { Text(stringResource(R.string.history), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                if (data.movements.isEmpty()) {
                    item { Text(stringResource(R.string.no_movements), style = MaterialTheme.typography.bodyLarge) }
                } else {
                    items(data.movements, key = { it.id }) { movement ->
                        DebtMovementRow(movement, onEditMovement) { pendingDelete = movement }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    pendingDelete?.let { movement ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_movement)) },
            text = { Text(stringResource(R.string.delete_movement_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDeleteMovement(movement) { success ->
                        scope.launch {
                            if (success) {
                                val action = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
                                if (action == SnackbarResult.ActionPerformed) onRestoreMovement(movement)
                            } else snackbar.showSnackbar(failure)
                        }
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun DebtSummary(summary: Resumen, count: Int) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.balance), style = MaterialTheme.typography.titleMedium)
            Text(Money.format(summary.saldoDeuda), style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.of_original, Money.format(summary.cargos)), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(
                progress = { (summary.porcentajePagado / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.charged), style = MaterialTheme.typography.bodySmall)
                    Text(Money.format(summary.cargos), style = MaterialTheme.typography.titleSmall)
                }
                Column {
                    Text(stringResource(R.string.paid), style = MaterialTheme.typography.bodySmall)
                    Text(Money.format(summary.abonos), style = MaterialTheme.typography.titleSmall)
                }
            }
            Text("${stringResource(R.string.paid_percent)}: ${Money.formatPercent(summary.porcentajePagado)} · " +
                "${stringResource(R.string.movements)}: $count", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DebtMovementRow(movement: Movimiento, onEdit: (Movimiento) -> Unit, onDelete: () -> Unit) {
    val label = Labels(LocalContext.current).categoriaCorta(movement.categoria)
    val sign = if (movement.categoria == Categoria.CARGO) "+" else "−"
    Surface(onClick = { onEdit(movement) }, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(movement.concepto, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${Dates.format(movement.fecha)} · $label", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("$sign ${Money.format(movement.montoCentavos)}", style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                var expanded by remember { mutableStateOf(false) }
                IconButton(onClick = { expanded = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = { expanded = false; onEdit(movement) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { expanded = false; onDelete() })
                }
            }
        }
    }
}
