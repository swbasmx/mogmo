package com.swbasmx.mogmo.ui.home

import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.ItemCarouselChartBinding
import com.swbasmx.mogmo.databinding.ItemCarouselSummaryBinding
import com.swbasmx.mogmo.util.CurrencySettings
import com.swbasmx.mogmo.util.Money
import androidx.core.content.ContextCompat
import java.util.Locale

class HomeCarouselAdapter(
    private val data: HomeDashboard
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    override fun getItemCount(): Int = 2

    override fun getItemViewType(position: Int): Int = position

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            SummaryVH(ItemCarouselSummaryBinding.inflate(inflater, parent, false))
        } else {
            ChartVH(ItemCarouselChartBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is SummaryVH) holder.bind(data) else (holder as ChartVH).bind(data)
    }

    private inner class SummaryVH(private val binding: ItemCarouselSummaryBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(dashboard: HomeDashboard) {
            val t = dashboard.totales
            val context = binding.root.context
            binding.heroValue.text = Money.format(t.patrimonio)
            val bars = dashboard.monthlyBars.map { it.value }
            binding.heroSparkline.setValues(bars)
            if (bars.size >= 2) {
                val previous = bars[bars.size - 2]
                val last = bars.last()
                val delta = if (previous > 0) {
                    ((last - previous) * 100.0 / previous).toInt()
                } else if (last > 0) 100 else 0
                binding.heroDelta.text = String.format(
                    Locale.getDefault(),
                    "%s%d%%",
                    if (delta >= 0) "↗ " else "↘ ",
                    kotlin.math.abs(delta)
                )
                binding.heroDelta.setTextColor(
                    ContextCompat.getColor(
                        binding.root.context,
                        if (delta >= 0) R.color.money_income else R.color.money_expense
                    )
                )
            } else {
                binding.heroDelta.visibility = android.view.View.GONE
            }
            binding.heroSub.text = context.getString(
                com.swbasmx.mogmo.R.string.hero_accounts,
                dashboard.count,
                CurrencySettings.current.codigo
            )
            binding.currencyChip.text = CurrencySettings.current.codigo
            binding.statProfit.text = Money.format(t.utilidad)
            binding.statReceivable.text = Money.format(t.porCobrar)
            binding.statDebt.text = Money.format(t.deuda)
            binding.statSavings.text = Money.format(t.ahorrado)

            val total = t.invertido + t.deuda + t.porCobrar
            val pInversion = if (total > 0) t.invertido * 100.0 / total else 0.0
            val pDeuda = if (total > 0) t.deuda * 100.0 / total else 0.0
            val pCobrar = if (total > 0) t.porCobrar * 100.0 / total else 0.0

            val accent = ContextCompat.getColor(binding.root.context, R.color.money_investment)
            val accent2 = ContextCompat.getColor(binding.root.context, R.color.money_debt)
            val accent3 = ContextCompat.getColor(binding.root.context, R.color.money_savings)
            binding.stack.setSegments(
                listOf(
                    t.invertido to accent,
                    t.deuda to accent2,
                    t.porCobrar to accent3
                )
            )
            val c = binding.root.context
            binding.legend1.text = legend("${c.getString(R.string.investment)} ${pct(pInversion)}", accent)
            binding.legend2.text = legend("${c.getString(R.string.debt)} ${pct(pDeuda)}", accent2)
            binding.legend3.text = legend("${c.getString(R.string.receivable)} ${pct(pCobrar)}", accent3)
        }

        private fun legend(text: String, color: Int): CharSequence {
            val value = SpannableString("● $text")
            value.setSpan(
                ForegroundColorSpan(color),
                0,
                1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            return value
        }
    }

    private inner class ChartVH(private val binding: ItemCarouselChartBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(dashboard: HomeDashboard) {
            val bars = dashboard.monthlyBars
            binding.chart.setData(bars)
            val values = bars.map { it.value }
            val avg = if (values.isEmpty()) 0L else values.average().toLong()
            val max = values.maxOrNull() ?: 0L
            val last = values.lastOrNull() ?: 0L
            binding.avgValue.text = Money.format(avg)
            binding.maxValue.text = Money.format(max)
            binding.lastValue.text = Money.format(last)
        }
    }

    private fun pct(value: Double): String =
        String.format(Locale.getDefault(), "%.0f%%", value)
}
