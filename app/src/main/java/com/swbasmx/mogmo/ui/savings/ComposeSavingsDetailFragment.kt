@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.swbasmx.mogmo.ui.savings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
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
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.ui.theme.MogmoTheme
import com.swbasmx.mogmo.util.AccountAvatar
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

private data class SavingsData(val account: Cuenta, val movements: List<Movimiento>, val summary: Resumen)

class ComposeSavingsDetailFragment : Fragment() {
    private val accountId get() = requireArguments().getLong(ARG_ACCOUNT_ID)
    private var data by mutableStateOf<SavingsData?>(null)
    private var loadFailed by mutableStateOf(false)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ComposeView(requireContext()).apply {
            consumeWindowInsets = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MogmoTheme {
                    SavingsScreen(
                        data = data,
                        loadFailed = loadFailed,
                        onBack = { (requireActivity() as MainActivity).onBackPressedDispatcher.onBackPressed() },
                        onRetry = ::load,
                        onEditAccount = {
                            AccountDialog.newInstance(CuentaTipo.AHORRO, accountId)
                                .show(parentFragmentManager, "cuenta_ahorro_editar")
                        },
                        onExportCsv = { (requireActivity() as MainActivity).exportCsv(accountId, null) },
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
                        SavingsData(account, main.repositorio.listarMovimientos(accountId), main.repositorio.resumen(accountId))
                    }
                }
            }
            if (result.isSuccess && result.getOrNull() == null) {
                main.onBackPressedDispatcher.onBackPressed()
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
                    main.notifyDataChanged()
                    main.onBackPressedDispatcher.onBackPressed()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val ARG_ACCOUNT_ID = "cuenta_id"
        fun newInstance(accountId: Long) = ComposeSavingsDetailFragment().apply {
            arguments = Bundle().apply { putLong(ARG_ACCOUNT_ID, accountId) }
        }
    }
}

@Composable
private fun SavingsScreen(
    data: SavingsData?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEditAccount: () -> Unit,
    onExportCsv: () -> Unit,
    onDeleteAccount: () -> Unit,
    onNewMovement: (Categoria) -> Unit,
    onEditMovement: (Movimiento) -> Unit,
    onDeleteMovement: (Movimiento, (Boolean) -> Unit) -> Unit,
    onRestoreMovement: (Movimiento) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var actionsOpen by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Movimiento?>(null) }
    val deleted = stringResource(R.string.movement_deleted)
    val undo = stringResource(R.string.undo)
    val failure = stringResource(R.string.movement_action_error)
    val requestDelete: (Movimiento) -> Unit = { showAll = false; pendingDelete = it }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.savings_goal),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { actionsOpen = true }, enabled = data != null) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                        }
                        DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                            listOf(
                                R.string.edit_account to onEditAccount,
                                R.string.export_csv to onExportCsv,
                                R.string.delete_account to onDeleteAccount
                            ).forEach { (title, action) ->
                                DropdownMenuItem(text = { Text(stringResource(title)) }, onClick = {
                                    actionsOpen = false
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
                Button(onClick = { onNewMovement(Categoria.APORTE) }, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.add_contribution), maxLines = 1)
                }
                OutlinedButton(onClick = { onNewMovement(Categoria.RETIRO) }, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.add_withdrawal), maxLines = 1)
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!data.account.imagen.isNullOrBlank()) AndroidView(
                            factory = { ImageView(it) },
                            update = { AccountAvatar.load(it, data.account) },
                            modifier = Modifier.size(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.savings_goal), style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(data.account.nombre, style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.savings_saved), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(Money.format(data.summary.ahorrado), style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (data.account.metaCentavos > 0L) {
                                val percent = (data.summary.ahorrado.toDouble() / data.account.metaCentavos)
                                    .toFloat().coerceIn(0f, 1f)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stringResource(R.string.savings_target), style = MaterialTheme.typography.bodySmall)
                                    Text(Money.format(data.account.metaCentavos), style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold)
                                }
                                LinearProgressIndicator(progress = { percent }, modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stringResource(R.string.goal_progress_percent, (percent * 100).toInt()),
                                        style = MaterialTheme.typography.bodySmall)
                                    Text(stringResource(R.string.remaining_amount,
                                        Money.format((data.account.metaCentavos - data.summary.ahorrado).coerceAtLeast(0))),
                                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            } else Text(stringResource(R.string.goal_no_target), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.savings_contributions), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        SavingsMetric(stringResource(R.string.savings_contributions), Money.format(data.summary.aportes))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SavingsMetric(stringResource(R.string.savings_withdrawals), Money.format(data.summary.retiros))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(data.account.fechaMeta?.let { stringResource(R.string.goal_deadline_label, Dates.format(it)) }
                            ?: stringResource(R.string.goal_no_deadline),
                            style = MaterialTheme.typography.bodyMedium)
                        val projection = remember(data.movements, data.account, data.summary) {
                            savingsProjection(data.movements, data.account.metaCentavos, data.summary.ahorrado,
                                data.account.fechaMeta, YearMonth.now())
                        }
                        projection?.let {
                            val date = "${Dates.monthLabel(it.month.atDay(1).toEpochDay())} ${it.month.year}"
                            Text(stringResource(if (it.pastDeadline) R.string.goal_projection_late
                                else R.string.goal_projection_on_track, date), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.history), style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                        if (data.movements.size > 4) TextButton(onClick = { showAll = true }) {
                            Text(stringResource(R.string.see_all))
                        }
                    }
                }
                if (data.movements.isEmpty()) item { Text(stringResource(R.string.no_movements)) }
                items(data.movements.take(4), key = { it.id }) { movement ->
                    SavingsMovementRow(movement, onEditMovement) { requestDelete(movement) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    if (showAll && data != null) {
        ModalBottomSheet(onDismissRequest = { showAll = false }) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text(stringResource(R.string.history), style = MaterialTheme.typography.titleLarge) }
                items(data.movements, key = { it.id }) { movement ->
                    SavingsMovementRow(movement, onEdit = { showAll = false; onEditMovement(it) }) {
                        requestDelete(movement)
                    }
                }
            }
        }
    }
    pendingDelete?.let { movement ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_movement)) },
            text = { Text(stringResource(R.string.delete_movement_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDeleteMovement(movement) { success ->
                        scope.launch {
                            if (success) {
                                val result = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
                                if (result == SnackbarResult.ActionPerformed) onRestoreMovement(movement)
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
private fun SavingsMetric(title: String, amount: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SavingsMovementRow(movement: Movimiento, onEdit: (Movimiento) -> Unit, onDelete: () -> Unit) {
    val sign = if (movement.categoria == Categoria.APORTE) "+" else "−"
    Surface(onClick = { onEdit(movement) }, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(movement.concepto, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Dates.format(movement.fecha), style = MaterialTheme.typography.bodySmall)
                movement.subcategoria?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                movement.nota?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            Text("$sign ${Money.format(movement.montoCentavos)}", style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = {
                        menuOpen = false; onEdit(movement)
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                        menuOpen = false; onDelete()
                    })
                }
            }
        }
    }
}
