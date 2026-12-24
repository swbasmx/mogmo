package com.swbasmx.mogmo.ui.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.DialogMonthlyReportBinding
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.ui.chart.ChartBar
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.util.Locale

class MonthlyReportFragment : BottomSheetDialogFragment() {

    private var _binding: DialogMonthlyReportBinding? = null
    private val binding get() = _binding!!
    private val month = YearMonth.now()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogMonthlyReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.monthTitle.text = "${Dates.monthLabel(month.atDay(1).toEpochDay())} ${month.year}"
        binding.exportReport.setOnClickListener {
            (requireActivity() as MainActivity).exportCsv(month = month)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                (requireActivity() as MainActivity).repositorio.listarTodosMovimientos()
            }
            bind(data)
        }
    }

    private fun bind(data: List<MovimientoGlobal>) {
        val monthMovs = data.filter { Dates.yearMonth(it.movimiento.fecha) == month }
        val income = monthMovs.filter { it.movimiento.categoria == Categoria.INGRESO }
            .sumOf { it.movimiento.montoCentavos }
        val expenses = monthMovs.filter {
            it.movimiento.categoria == Categoria.GASTO ||
                it.movimiento.categoria == Categoria.GASTO_EXTRA
        }.sumOf { it.movimiento.montoCentavos }
        val savings = monthMovs.filter { it.movimiento.categoria == Categoria.APORTE }
            .sumOf { it.movimiento.montoCentavos } -
            monthMovs.filter { it.movimiento.categoria == Categoria.RETIRO }
                .sumOf { it.movimiento.montoCentavos }
        binding.reportIncome.text = Money.format(income)
        binding.reportExpenses.text = Money.format(expenses)
        binding.reportSavings.text = Money.format(savings)

        val bars = (5 downTo 0).map { offset ->
            val ym = month.minusMonths(offset.toLong())
            val value = data.filter {
                Dates.yearMonth(it.movimiento.fecha) == ym &&
                    (it.movimiento.categoria == Categoria.GASTO ||
                        it.movimiento.categoria == Categoria.GASTO_EXTRA)
            }.sumOf { it.movimiento.montoCentavos }
            ChartBar(
                Dates.monthLabel(ym.atDay(1).toEpochDay()).take(3),
                value
            )
        }
        binding.reportChart.setData(bars)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
