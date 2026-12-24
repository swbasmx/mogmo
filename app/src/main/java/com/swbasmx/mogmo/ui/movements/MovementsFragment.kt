package com.swbasmx.mogmo.ui.movements

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.ItemTouchHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.FragmentMovementsBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MovementsFragment : Fragment() {

    private var _binding: FragmentMovementsBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: MovementsAdapter
    private var todos: List<MovimientoGlobal> = emptyList()
    private var filtro = FILTER_ALL
    private var query = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMovementsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = requireActivity() as MainActivity

        adapter = MovementsAdapter(
            onMovementClick = { item ->
                MovementDialog.newInstance(
                    item.movimiento.cuentaId,
                    item.movimiento.categoria,
                    item.movimiento.id
                ).show(parentFragmentManager, "movimiento_editar")
            },
            onMovementMenu = { item, anchor -> menu(item, anchor) }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        binding.searchInput.doAfterTextChanged {
            query = it?.toString()?.trim().orEmpty()
            render()
        }
        binding.filterGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            filtro = when (checkedIds.firstOrNull()) {
                R.id.chipExpenses -> FILTER_EXPENSES
                R.id.chipIncomes -> FILTER_INCOMES
                R.id.chipDebts -> FILTER_DEBTS
                else -> FILTER_ALL
            }
            render()
        }
        binding.fab.setOnClickListener { elegirCuenta() }
        binding.recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 6) binding.fab.hide() else if (dy < -6) binding.fab.show()
                updateStickyDate()
            }
        })
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            0,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val item = adapter.itemAt(viewHolder.bindingAdapterPosition)
                return if (item is MovementListItem.MovementItem) {
                    makeMovementFlags(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT)
                } else {
                    makeMovementFlags(0, 0)
                }
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                val item = adapter.itemAt(position)
                if (item is MovementListItem.MovementItem) {
                    eliminar(item.item, main)
                }
                adapter.notifyItemChanged(position)
            }
        }).attachToRecyclerView(binding.recycler)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                main.dataChanged.collect { cargar() }
            }
        }
        cargar()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) cargar()
    }

    private fun cargar() {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                main.repositorio.listarTodosMovimientos()
            }
            todos = data
            render()
        }
    }

    private fun updateStickyDate() {
        val position = (binding.recycler.layoutManager as? LinearLayoutManager)
            ?.findFirstCompletelyVisibleItemPosition()
            ?.takeIf { it >= 0 }
            ?: (binding.recycler.layoutManager as? LinearLayoutManager)
                ?.findFirstVisibleItemPosition()
            ?: return
        val header = adapter.headerForPosition(position)
        binding.stickyDate.text = header.orEmpty()
        binding.stickyDate.visibility = if (header == null) View.GONE else View.VISIBLE
    }

    private fun render() {
        val filtrados = todos.filter { item ->
            val cat = item.movimiento.categoria
            val porFiltro = when (filtro) {
                FILTER_EXPENSES -> cat == Categoria.GASTO || cat == Categoria.GASTO_EXTRA
                FILTER_INCOMES -> cat == Categoria.INGRESO
                FILTER_DEBTS -> cat == Categoria.CARGO || cat == Categoria.ABONO
                else -> true
            }
            val porTexto = query.isBlank() ||
                item.movimiento.concepto.contains(query, ignoreCase = true) ||
                item.cuentaNombre.contains(query, ignoreCase = true) ||
                item.movimiento.subcategoria?.contains(query, ignoreCase = true) == true ||
                item.movimiento.nota?.contains(query, ignoreCase = true) == true
            porFiltro && porTexto
        }

        val items = mutableListOf<MovementListItem>()
        var ultimaFecha: String? = null
        for (item in filtrados.sortedByDescending { it.movimiento.fecha }) {
            val fecha = Dates.format(item.movimiento.fecha)
            if (fecha != ultimaFecha) {
                items.add(MovementListItem.DateHeader(fecha))
                ultimaFecha = fecha
            }
            items.add(MovementListItem.MovementItem(item))
        }
        adapter.submit(items)
        binding.recycler.post { updateStickyDate() }
    }

    private fun menu(item: MovimientoGlobal, anchor: View) {
        val main = requireActivity() as MainActivity
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.edit))
        popup.menu.add(0, 2, 1, getString(R.string.delete))
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                1 -> {
                    MovementDialog.newInstance(
                        item.movimiento.cuentaId,
                        item.movimiento.categoria,
                        item.movimiento.id
                    ).show(parentFragmentManager, "movimiento_editar")
                    true
                }

                2 -> {
                    eliminar(item, main)
                    true
                }

                else -> false
            }
        }
        popup.show()
    }

    private fun eliminar(item: MovimientoGlobal, main: MainActivity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_movement)
            .setMessage(R.string.delete_movement_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        main.repositorio.eliminarMovimiento(item.movimiento.id)
                    }
                    main.notifyDataChanged()
                    Snackbar.make(binding.root, R.string.movement_deleted, Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo) {
                            viewLifecycleOwner.lifecycleScope.launch {
                                withContext(Dispatchers.IO) {
                                    main.repositorio.restaurarMovimiento(item.movimiento.id)
                                }
                                main.notifyDataChanged()
                            }
                        }
                        .show()
                    cargar()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun elegirCategoriaAhorro(cuentaId: Long) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.movement_type)
            .setItems(
                arrayOf(
                    getString(R.string.savings_contribution),
                    getString(R.string.savings_withdrawal)
                )
            ) { _, which ->
                MovementDialog.newInstance(
                    cuentaId,
                    if (which == 0) Categoria.APORTE else Categoria.RETIRO
                ).show(parentFragmentManager, "movimiento_ahorro")
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun elegirCuenta() {
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            val cuentas = withContext(Dispatchers.IO) { main.repositorio.listarCuentas() }
            if (cuentas.isEmpty()) {
                Snackbar.make(binding.root, R.string.no_accounts, Snackbar.LENGTH_LONG).show()
                return@launch
            }
            val nombres = cuentas.map { it.nombre }.toTypedArray()
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_account)
                .setItems(nombres) { _, which ->
                    val cuenta = cuentas[which]
                    if (cuenta.tipo == CuentaTipo.AHORRO) {
                        elegirCategoriaAhorro(cuenta.id)
                    } else {
                        val categoria = if (cuenta.tipo == CuentaTipo.INVERSION) {
                            Categoria.GASTO
                        } else {
                            Categoria.CARGO
                        }
                        MovementDialog.newInstance(cuenta.id, categoria)
                            .show(parentFragmentManager, "movimiento_nuevo")
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val FILTER_ALL = "all"
        private const val FILTER_EXPENSES = "expenses"
        private const val FILTER_INCOMES = "incomes"
        private const val FILTER_DEBTS = "debts"
    }
}
