package com.swbasmx.mogmo.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.DialogAccountTypeBinding
import com.swbasmx.mogmo.databinding.FragmentHomeBinding
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.ui.chart.ChartBar
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MonthlyReportFragment
import com.swbasmx.mogmo.util.Money
import com.swbasmx.mogmo.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: HomeAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = requireActivity() as MainActivity

        adapter = HomeAdapter(
            onAccountClick = { main.openAccount(it) },
            onAccountMenu = { cuenta, anchor -> mostrarMenuCuenta(cuenta, anchor) },
            onAddAccount = { mostrarTipoCuenta() }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        binding.toolbar.inflateMenu(R.menu.menu_home)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_monthly_report -> {
                    MonthlyReportFragment().show(parentFragmentManager, "monthly_report")
                    true
                }

                R.id.action_export_all_csv -> {
                    main.exportCsv()
                    true
                }

                R.id.action_import -> {
                    main.showImportDialog()
                    true
                }

                else -> false
            }
        }

        binding.fab.setOnClickListener { mostrarTipoCuenta() }
        binding.recycler.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            private var extended = true
            override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                if (dy > 5 && extended) {
                    binding.fab.shrink()
                    extended = false
                } else if (dy < -5 && !extended) {
                    binding.fab.extend()
                    extended = true
                }
            }
        })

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
                val cuentas = main.repositorio.listarCuentas()
                val totales = main.repositorio.totalesGlobales()
                val resumenes = cuentas.map { it to main.repositorio.resumen(it.id) }
                val porMes = cuentas
                    .flatMap { main.repositorio.listarMovimientos(it.id) }
                    .filter {
                        it.categoria == Categoria.INVERSION ||
                            it.categoria == Categoria.GASTO ||
                            it.categoria == Categoria.GASTO_EXTRA
                    }
                    .groupBy { Dates.yearMonth(it.fecha) }
                    .mapValues { (_, lista) -> lista.sumOf { it.montoCentavos } }
                    .toList()
                    .sortedBy { it.first }
                    .takeLast(6)
                Triple(totales, resumenes, porMes)
            }
            val bars = data.third.map { (mes, total) ->
                ChartBar(Dates.monthLabel(mes.atDay(1).toEpochDay()), total)
            }
            val items = mutableListOf<HomeItem>()
            items.add(
                HomeItem.Carousel(
                    HomeDashboard(
                        totales = data.first,
                        count = data.second.size,
                        monthlyBars = bars
                    )
                )
            )
            if (data.second.isEmpty()) {
                items.add(HomeItem.Empty(getString(R.string.empty_home_sub)))
            } else {
                val groups = listOf(
                    CuentaTipo.DEUDA to R.string.debts,
                    CuentaTipo.AHORRO to R.string.savings_goals,
                    CuentaTipo.INVERSION to R.string.investments
                )
                groups.forEach { (tipo, titleRes) ->
                    val group = data.second.filter { it.first.tipo == tipo }
                    if (group.isEmpty()) return@forEach
                    val total = group.sumOf { (cuenta, resumen) ->
                        when (cuenta.tipo) {
                            CuentaTipo.DEUDA -> resumen.saldoDeuda
                            CuentaTipo.AHORRO -> resumen.ahorrado
                            CuentaTipo.INVERSION -> resumen.costoTotal
                        }
                    }
                    items.add(HomeItem.Section(getString(titleRes), Money.format(total)))
                    group.forEach { (cuenta, resumen) ->
                        items.add(HomeItem.Account(cuenta, resumen))
                    }
                }
            }
            adapter.submit(items)
        }
    }

    private fun mostrarTipoCuenta() {
        val dialog = BottomSheetDialog(requireContext())
        val sheet = DialogAccountTypeBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        sheet.debtOption.setOnClickListener {
            dialog.dismiss()
            AccountDialog.newInstance(CuentaTipo.DEUDA)
                .show(parentFragmentManager, "cuenta_deuda")
        }
        sheet.investmentOption.setOnClickListener {
            dialog.dismiss()
            AccountDialog.newInstance(CuentaTipo.INVERSION)
                .show(parentFragmentManager, "cuenta_inversion")
        }
        sheet.savingsOption.setOnClickListener {
            dialog.dismiss()
            AccountDialog.newInstance(CuentaTipo.AHORRO)
                .show(parentFragmentManager, "cuenta_ahorro")
        }
        dialog.show()
    }

    private fun mostrarMenuCuenta(cuenta: Cuenta, anchor: View) {
        val main = requireActivity() as MainActivity
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.edit_account))
        popup.menu.add(0, 2, 1, getString(R.string.export_csv))
        if (cuenta.tipo != CuentaTipo.AHORRO) {
            popup.menu.add(0, 4, 2, getString(R.string.export_excel))
        }
        popup.menu.add(0, 3, 3, getString(R.string.delete_account))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    AccountDialog.newInstance(cuenta.tipo, cuenta.id)
                        .show(parentFragmentManager, "cuenta_editar")
                    true
                }

                2 -> {
                    main.exportCsv(cuenta.id)
                    true
                }

                4 -> {
                    main.exportAccount(cuenta)
                    true
                }

                3 -> {
                    confirmarEliminar(cuenta)
                    true
                }

                else -> false
            }
        }
        popup.show()
    }

    private fun confirmarEliminar(cuenta: Cuenta) {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarCuenta(cuenta.id) }
                    Toast.makeText(requireContext(), R.string.account_deleted, Toast.LENGTH_SHORT).show()
                    cargar()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }



    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
