package com.swbasmx.finanzas.ui.investment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.swbasmx.finanzas.MainActivity
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.databinding.FragmentInvestmentDetailBinding
import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.DuracionSubcategoria
import com.swbasmx.finanzas.model.Movimiento
import com.swbasmx.finanzas.model.Resumen
import com.swbasmx.finanzas.ui.chart.BarChartView
import com.swbasmx.finanzas.ui.chart.ChartBar
import com.swbasmx.finanzas.ui.chart.ChartSlice
import com.swbasmx.finanzas.ui.chart.DonutChartView
import com.swbasmx.finanzas.ui.detail.DetailAdapter
import com.swbasmx.finanzas.ui.detail.DetailItem
import com.swbasmx.finanzas.ui.dialog.AccountDialog
import com.swbasmx.finanzas.ui.dialog.MovementDialog
import com.swbasmx.finanzas.util.Dates
import com.swbasmx.finanzas.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class InvestmentDetailFragment : Fragment() {

    private var _binding: FragmentInvestmentDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: DetailAdapter
    private var cuentaId: Long = 0
    private var cuenta: Cuenta? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInvestmentDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cuentaId = requireArguments().getLong(ARG_CUENTA_ID)
        val main = requireActivity() as MainActivity

        binding.toolbar.setNavigationOnClickListener { parentFragmentManager.popBackStack() }
        binding.toolbar.inflateMenu(R.menu.menu_detail)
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

                R.id.action_toggle_incomes -> {
                    alternarIngresos()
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
            onAdd = { categoria ->
                MovementDialog.newInstance(cuentaId, categoria)
                    .show(parentFragmentManager, "movimiento_nuevo")
            }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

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
                val duraciones = main.repositorio.duraciones(cuentaId)
                Cuatro(cuenta, movimientos, resumen, duraciones)
            }
            val cuenta = data.cuenta ?: run {
                parentFragmentManager.popBackStack()
                return@launch
            }
            this@InvestmentDetailFragment.cuenta = cuenta

            binding.toolbar.title = cuenta.nombre
            binding.toolbar.subtitle = if (cuenta.usarIngresos && data.resumen.ingresos > 0) {
                "Inversión · ROI ${Money.formatPercent(data.resumen.roi)}"
            } else {
                "Inversión · Rentabilidad pendiente"
            }
            binding.toolbar.menu.findItem(R.id.action_toggle_incomes)?.title =
                if (cuenta.usarIngresos) "Ocultar ingresos" else "Activar ingresos"

            val resumen = data.resumen
            val items = mutableListOf<DetailItem>()

            val celdas = mutableListOf<Pair<String, String>>(
                "Inversión total" to Money.format(resumen.inversionTotal),
                "Gastos" to Money.format(resumen.gastos),
                "Gastos extra" to Money.format(resumen.gastosExtra),
                "Costo total" to Money.format(resumen.costoTotal)
            )
            if (cuenta.usarIngresos) {
                celdas.add("Ingresos" to Money.format(resumen.ingresos))
                celdas.add("Utilidad" to Money.formatSigned(resumen.utilidad))
                celdas.add("ROI" to Money.formatPercent(resumen.roi))
                celdas.add("Recuperado" to Money.formatPercent(resumen.recuperado))
            } else {
                celdas.add("Rentabilidad" to "Sin ingresos")
                celdas.add("Estado" to "Pendiente")
            }
            items.add(DetailItem.Summary("Resumen", celdas))

            if (resumen.costoTotal > 0) {
                items.add(construirDona(resumen))
            }
            val barras = construirBarrasMensuales(data.movimientos)
            if (barras.isNotEmpty()) {
                val chart = BarChartView(requireContext()).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        dp(190)
                    )
                    setData(barras)
                }
                items.add(DetailItem.Chart("Gastos por mes", "Inversión, gastos y extras", chart))
            }

            data.duraciones.forEach { duracion ->
                if (duracion.ciclos.isNotEmpty()) {
                    items.add(construirDuracion(duracion))
                }
            }

            val categorias = buildList {
                add(Categoria.INVERSION)
                add(Categoria.GASTO)
                add(Categoria.GASTO_EXTRA)
                if (cuenta.usarIngresos) add(Categoria.INGRESO)
            }
            val porCategoria = data.movimientos.groupBy { it.categoria }
            for (categoria in categorias) {
                val total = when (categoria) {
                    Categoria.INVERSION -> resumen.inversionTotal
                    Categoria.GASTO -> resumen.gastos
                    Categoria.GASTO_EXTRA -> resumen.gastosExtra
                    Categoria.INGRESO -> resumen.ingresos
                    else -> 0L
                }
                items.add(
                    DetailItem.Section(
                        com.swbasmx.finanzas.util.Labels.categoria(categoria),
                        total,
                        categoria,
                        showAdd = true
                    )
                )
                porCategoria[categoria]?.forEach { items.add(DetailItem.MovementItem(it)) }
            }

            if (data.movimientos.isEmpty()) {
                items.add(DetailItem.Empty("Aún no hay movimientos en esta inversión."))
            }

            adapter.submit(items)
        }
    }

    private fun construirDona(resumen: Resumen): DetailItem.Chart {
        val slices = mutableListOf<ChartSlice>()
        if (resumen.inversionTotal > 0) {
            slices.add(
                ChartSlice(
                    "Inversión",
                    resumen.inversionTotal,
                    ContextCompat.getColor(requireContext(), R.color.chart_1)
                )
            )
        }
        if (resumen.gastos > 0) {
            slices.add(
                ChartSlice(
                    "Gastos",
                    resumen.gastos,
                    ContextCompat.getColor(requireContext(), R.color.chart_2)
                )
            )
        }
        if (resumen.gastosExtra > 0) {
            slices.add(
                ChartSlice(
                    "Extras",
                    resumen.gastosExtra,
                    ContextCompat.getColor(requireContext(), R.color.chart_3)
                )
            )
        }
        val chart = DonutChartView(requireContext()).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(190)
            )
            setData(slices)
        }
        return DetailItem.Chart("Distribución del costo", "Cómo se reparte tu inversión", chart)
    }

    private fun construirBarrasMensuales(movimientos: List<Movimiento>): List<ChartBar> {
        val costos = movimientos.filter {
            it.categoria == Categoria.INVERSION ||
                it.categoria == Categoria.GASTO ||
                it.categoria == Categoria.GASTO_EXTRA
        }
        if (costos.isEmpty()) return emptyList()
        val porMes = costos.groupBy { Dates.yearMonth(it.fecha) }
            .mapValues { (_, lista) -> lista.sumOf { it.montoCentavos } }
            .toList()
            .sortedBy { it.first }
            .takeLast(6)
        return porMes.map { (mes, total) ->
            ChartBar(Dates.monthLabel(mes.atDay(1).toEpochDay()), total)
        }
    }

    private fun construirDuracion(duracion: DuracionSubcategoria): DetailItem.Chart {
        val bars = duracion.ciclos.mapIndexed { index, ciclo ->
            ChartBar(
                "C${index + 1}",
                ciclo.dias,
                if (ciclo.enCurso) ContextCompat.getColor(requireContext(), R.color.warning)
                else ContextCompat.getColor(requireContext(), R.color.green_700)
            )
        }
        val chart = BarChartView(requireContext()).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(170)
            )
            valueFormatter = { "$it d" }
            setData(bars)
        }
        val promedio = String.format(Locale.US, "%.1f", duracion.promedioCerrados)
        val enCurso = duracion.enCurso?.let { " · En curso: ${it.dias} d" } ?: ""
        return DetailItem.Chart(
            "Duración entre compras · ${duracion.subcategoria}",
            "Promedio cerrados: $promedio d$enCurso",
            chart
        )
    }

    private fun alternarIngresos() {
        val actual = cuenta ?: return
        val main = requireActivity() as MainActivity
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                main.repositorio.actualizarCuenta(actual.copy(usarIngresos = !actual.usarIngresos))
            }
            main.notifyDataChanged()
            cargar()
        }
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

    private data class Cuatro(
        val cuenta: Cuenta?,
        val movimientos: List<Movimiento>,
        val resumen: Resumen,
        val duraciones: List<DuracionSubcategoria>
    )

    companion object {
        private const val ARG_CUENTA_ID = "cuenta_id"

        fun newInstance(cuentaId: Long): InvestmentDetailFragment {
            return InvestmentDetailFragment().apply {
                arguments = Bundle().apply { putLong(ARG_CUENTA_ID, cuentaId) }
            }
        }
    }
}
