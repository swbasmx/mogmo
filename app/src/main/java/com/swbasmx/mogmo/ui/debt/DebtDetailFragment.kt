package com.swbasmx.mogmo.ui.debt

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.R as MaterialR
import com.google.android.material.snackbar.Snackbar
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.FragmentDebtDetailBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.ui.chart.ChartPoint
import com.swbasmx.mogmo.ui.chart.LineChartView
import com.swbasmx.mogmo.ui.detail.DetailAdapter
import com.swbasmx.mogmo.ui.detail.DetailItem
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DebtDetailFragment : Fragment() {

    private var _binding: FragmentDebtDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: DetailAdapter
    private var cuentaId: Long = 0
    private var cuenta: Cuenta? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDebtDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cuentaId = requireArguments().getLong(ARG_CUENTA_ID)
        val main = requireActivity() as MainActivity

        binding.toolbar.setNavigationOnClickListener { parentFragmentManager.popBackStack() }
        binding.toolbar.inflateMenu(R.menu.menu_detail)
        val iconTint = ColorStateList.valueOf(
            MaterialColors.getColor(binding.toolbar, MaterialR.attr.colorOnSurfaceVariant)
        )
        binding.toolbar.menu.findItem(R.id.action_edit)?.iconTintList = iconTint
        binding.toolbar.menu.findItem(R.id.action_export)?.iconTintList = iconTint
        binding.toolbar.menu.findItem(R.id.action_toggle_incomes)?.isVisible = false
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_edit -> {
                    cuenta?.let {
                        AccountDialog.newInstance(it.tipo, it.id)
                            .show(parentFragmentManager, "cuenta_editar")
                    }
                    true
                }

                R.id.action_export -> {
                    cuenta?.let { main.exportAccount(it) }
                    true
                }

                R.id.action_export_csv -> {
                    main.exportCsv(cuentaId)
                    true
                }

                R.id.action_delete -> {
                    confirmarEliminarCuenta()
                    true
                }

                else -> false
            }
        }

        adapter = DetailAdapter(
            onMovementClick = { m ->
                MovementDialog.newInstance(cuentaId, m.categoria, m.id)
                    .show(parentFragmentManager, "movimiento_editar")
            },
            onMovementMenu = { m, anchor -> menuMovimiento(m, anchor) },
            onAdd = { }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        binding.addChargeButton.setOnClickListener {
            MovementDialog.newInstance(cuentaId, Categoria.CARGO)
                .show(parentFragmentManager, "movimiento_cargo")
        }
        binding.addPaymentButton.setOnClickListener {
            MovementDialog.newInstance(cuentaId, Categoria.ABONO)
                .show(parentFragmentManager, "movimiento_abono")
        }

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
                val cuenta = main.repositorio.obtenerCuenta(cuentaId)
                val movimientos = main.repositorio.listarMovimientos(cuentaId)
                val resumen = main.repositorio.resumen(cuentaId)
                Triple(cuenta, movimientos, resumen)
            }
            val cuenta = data.first ?: run {
                parentFragmentManager.popBackStack()
                return@launch
            }
            this@DebtDetailFragment.cuenta = cuenta
            binding.toolbar.title = cuenta.nombre
            binding.toolbar.subtitle = "${getString(R.string.debt)} · ${Labels(requireContext()).direccion(cuenta.direccion)}"
            val meDeben = cuenta.direccion == com.swbasmx.mogmo.model.Direccion.ME_DEBEN
            binding.addChargeButton.text = getString(
                if (meDeben) R.string.lend_money else R.string.add_debt
            )
            binding.addPaymentButton.text = getString(
                if (meDeben) R.string.collect_money else R.string.register_payment
            )

            val resumen = data.third
            val movimientos = data.second
            val items = mutableListOf<DetailItem>()

            items.add(
                DetailItem.Summary(
                    getString(R.string.summary),
                    listOf(
                        getString(R.string.charged) to Money.format(resumen.cargos),
                        getString(R.string.paid) to Money.format(resumen.abonos),
                        getString(R.string.paid_percent) to Money.formatPercent(resumen.porcentajePagado),
                        getString(R.string.movements) to movimientos.size.toString()
                    ),
                    heroLabel = getString(R.string.balance),
                    heroValue = Money.format(resumen.saldoDeuda),
                    heroSub = getString(R.string.of_original, Money.format(resumen.cargos)),
                    heroPercent = resumen.porcentajePagado.toFloat()
                )
            )
            if (movimientos.isNotEmpty()) {
                val puntos = construirPuntos(movimientos)
                val chart = LineChartView(requireContext()).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        dp(190)
                    )
                    setData(puntos)
                }
                items.add(
                    DetailItem.Chart(
                        getString(R.string.balance_evolution),
                        getString(R.string.balance_evolution_sub),
                        chart
                    )
                )
            }

            items.add(
                DetailItem.Section(
                    getString(R.string.history),
                    null,
                    null,
                    showAdd = false
                )
            )
            if (movimientos.isEmpty()) {
                items.add(DetailItem.Empty(getString(R.string.no_movements)))
            } else {
                movimientos.forEach { items.add(DetailItem.MovementItem(it)) }
            }
            adapter.submit(items)
        }
    }

    private fun construirPuntos(movimientos: List<Movimiento>): List<ChartPoint> {
        val puntos = mutableListOf<ChartPoint>()
        var saldo = 0L
        puntos.add(ChartPoint("Inicio", 0))
        movimientos.sortedBy { it.fecha }.forEach { m ->
            saldo += if (m.categoria == Categoria.CARGO) m.montoCentavos else -m.montoCentavos
            puntos.add(ChartPoint(Dates.formatShort(m.fecha), saldo))
        }
        return puntos
    }

    private fun menuMovimiento(movimiento: Movimiento, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.edit))
        popup.menu.add(0, 2, 1, getString(R.string.delete))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    MovementDialog.newInstance(cuentaId, movimiento.categoria, movimiento.id)
                        .show(parentFragmentManager, "movimiento_editar")
                    true
                }

                2 -> {
                    eliminarMovimiento(movimiento)
                    true
                }

                else -> false
            }
        }
        popup.show()
    }

    private fun eliminarMovimiento(movimiento: Movimiento) {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_movement)
            .setMessage(R.string.delete_movement_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarMovimiento(movimiento.id) }
                    main.notifyDataChanged()
                    Snackbar.make(binding.root, R.string.movement_deleted, Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo) {
                            viewLifecycleOwner.lifecycleScope.launch {
                                withContext(Dispatchers.IO) {
                                    main.repositorio.restaurarMovimiento(movimiento.id)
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

    private fun confirmarEliminarCuenta() {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarCuenta(cuentaId) }
                    main.showHome()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_CUENTA_ID = "cuenta_id"

        fun newInstance(cuentaId: Long): DebtDetailFragment {
            return DebtDetailFragment().apply {
                arguments = Bundle().apply { putLong(ARG_CUENTA_ID, cuentaId) }
            }
        }
    }
}
