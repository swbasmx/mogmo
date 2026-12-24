@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.swbasmx.mogmo.ui.movements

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.ui.theme.MogmoTheme
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ComposeMovementsFragment : Fragment() {
    private var movements by mutableStateOf<List<MovimientoGlobal>>(emptyList())
    private var loaded by mutableStateOf(false)
    private var loadFailed by mutableStateOf(false)
    private var query by mutableStateOf("")
    private var filter by mutableStateOf(MovementFilter.ALL)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ComposeView(requireContext()).apply {
            consumeWindowInsets = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MogmoTheme {
                    MovementsScreen(
                        movements = movements,
                        loaded = loaded,
                        loadFailed = loadFailed,
                        query = query,
                        filter = filter,
                        onQueryChange = { query = it },
                        onFilterChange = { filter = it },
                        onRetry = ::load,
                        onEdit = ::edit,
                        onDelete = ::delete,
                        onRestore = ::restore,
                        onAdd = ::chooseAccount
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
                runCatching { main.repositorio.listarTodosMovimientos() }
            }
            result.onSuccess { movements = it }
            loadFailed = result.isFailure
            loaded = true
        }
    }

    private fun edit(item: MovimientoGlobal) {
        MovementDialog.newInstance(
            item.movimiento.cuentaId, item.movimiento.categoria, item.movimiento.id
        ).show(parentFragmentManager, "movimiento_editar")
    }

    private fun delete(item: MovimientoGlobal, onDone: (Boolean) -> Unit) {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { main.repositorio.eliminarMovimiento(item.movimiento.id) }
            }
            if (result.isSuccess) main.notifyDataChanged()
            onDone(result.isSuccess)
        }
    }

    private fun restore(item: MovimientoGlobal) {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                main.repositorio.restaurarMovimiento(item.movimiento.id)
            }
            main.notifyDataChanged()
        }
    }

    private fun chooseAccount(onEmpty: () -> Unit) {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val accounts = withContext(Dispatchers.IO) { main.repositorio.listarCuentas() }
            if (accounts.isEmpty()) {
                onEmpty()
                return@launch
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_account)
                .setItems(accounts.map { it.nombre }.toTypedArray()) { _, index ->
                    val account = accounts[index]
                    if (account.tipo == CuentaTipo.AHORRO) {
                        MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.movement_type)
                            .setItems(arrayOf(getString(R.string.savings_contribution), getString(R.string.savings_withdrawal))) { _, choice ->
                                MovementDialog.newInstance(
                                    account.id, if (choice == 0) Categoria.APORTE else Categoria.RETIRO
                                ).show(parentFragmentManager, "movimiento_ahorro")
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    } else {
                        val category = if (account.tipo == CuentaTipo.INVERSION) Categoria.GASTO else Categoria.CARGO
                        MovementDialog.newInstance(account.id, category)
                            .show(parentFragmentManager, "movimiento_nuevo")
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }
}

@Composable
private fun MovementsScreen(
    movements: List<MovimientoGlobal>,
    loaded: Boolean,
    loadFailed: Boolean,
    query: String,
    filter: MovementFilter,
    onQueryChange: (String) -> Unit,
    onFilterChange: (MovementFilter) -> Unit,
    onRetry: () -> Unit,
    onEdit: (MovimientoGlobal) -> Unit,
    onDelete: (MovimientoGlobal, (Boolean) -> Unit) -> Unit,
    onRestore: (MovimientoGlobal) -> Unit,
    onAdd: (() -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<MovimientoGlobal?>(null) }
    val noAccounts = stringResource(R.string.no_accounts)
    val deleted = stringResource(R.string.movement_deleted)
    val undo = stringResource(R.string.undo)
    val actionFailed = stringResource(R.string.movement_action_error)
    val results = remember(movements, query, filter) { filterMovements(movements, filter, query) }
    val byDay = remember(results) { results.groupBy { it.movimiento.fecha } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.movements), fontWeight = FontWeight.Bold) },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd { scope.launch { snackbar.showSnackbar(noAccounts) } } },
                text = { Text(stringResource(R.string.add_movement)) },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) }
            )
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text(stringResource(R.string.search_movements)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    MovementFilter.ALL to R.string.filter_all,
                    MovementFilter.EXPENSES to R.string.expenses,
                    MovementFilter.INCOMES to R.string.incomes,
                    MovementFilter.DEBTS to R.string.filter_debts
                )
                items(options) { (value, label) ->
                    FilterChip(selected = filter == value, onClick = { onFilterChange(value) },
                        label = { Text(stringResource(label)) })
                }
            }
            if (loaded && !loadFailed && results.isNotEmpty()) {
                Text(
                    if (results.size == 1) stringResource(R.string.movement_count_one)
                    else stringResource(R.string.movement_count, results.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp)
                )
            }
            when {
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                loadFailed -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.movement_load_error))
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                    }
                }
                results.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Surface(shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(painterResource(R.drawable.ic_list), contentDescription = null,
                                modifier = Modifier.padding(22.dp).size(36.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Text(stringResource(if (movements.isEmpty()) R.string.no_movements else R.string.no_matching_movements),
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    byDay.forEach { (day, daily) ->
                        stickyHeader(key = "day_$day") {
                            Text(
                                Dates.format(day),
                                modifier = Modifier.fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(top = 18.dp, bottom = 10.dp, start = 4.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(daily, key = { it.movimiento.id }) { item ->
                            MovementCard(item, onEdit, onDeleteRequest = { pendingDelete = item })
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_movement)) },
            text = { Text(stringResource(R.string.delete_movement_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDelete(item) { success ->
                        scope.launch {
                            if (success) {
                                val action = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
                                if (action == SnackbarResult.ActionPerformed) onRestore(item)
                            } else snackbar.showSnackbar(actionFailed)
                        }
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun MovementCard(
    item: MovimientoGlobal,
    onEdit: (MovimientoGlobal) -> Unit,
    onDeleteRequest: () -> Unit
) {
    val movement = item.movimiento
    val label = Labels(LocalContext.current).categoriaCorta(movement.categoria)
    val positive = movement.categoria == Categoria.INGRESO || movement.categoria == Categoria.ABONO ||
        movement.categoria == Categoria.APORTE
    val sign = if (movement.categoria in setOf(Categoria.INGRESO, Categoria.CARGO, Categoria.APORTE)) "+" else "−"
    val amount = "$sign ${Money.format(movement.montoCentavos)}"
    val icon = when (movement.categoria) {
        Categoria.INGRESO -> R.drawable.ic_trending_up
        Categoria.APORTE, Categoria.RETIRO -> R.drawable.ic_savings
        Categoria.CARGO, Categoria.ABONO -> R.drawable.ic_debt
        else -> R.drawable.ic_trending_down
    }
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value != SwipeToDismissBoxValue.Settled) onDeleteRequest()
        false
    })
    SwipeToDismissBox(
        state = swipe,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(24.dp))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart)
                    Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    ) {
        Card(
            onClick = { onEdit(item) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(shape = RoundedCornerShape(16.dp),
                    color = if (positive) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Icon(painterResource(icon), contentDescription = null,
                        modifier = Modifier.padding(12.dp).size(20.dp),
                        tint = if (positive) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(movement.concepto, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.cuentaNombre, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.widthIn(max = 122.dp), horizontalAlignment = Alignment.End) {
                    Text(amount, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Text(label, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    IconButton(onClick = { expanded = true }) {
                        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = {
                            expanded = false
                            onEdit(item)
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                            expanded = false
                            onDeleteRequest()
                        })
                    }
                }
            }
        }
    }
}
