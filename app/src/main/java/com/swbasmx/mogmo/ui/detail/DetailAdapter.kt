package com.swbasmx.mogmo.ui.detail

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.ItemChartBinding
import com.swbasmx.mogmo.databinding.ItemEmptyBinding
import com.swbasmx.mogmo.databinding.ItemMovementBinding
import com.swbasmx.mogmo.databinding.ItemSectionHeaderBinding
import com.swbasmx.mogmo.databinding.ItemSummaryCardBinding
import com.swbasmx.mogmo.databinding.ItemSummaryCellBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Money

sealed class DetailItem {
    data class Summary(
        val title: String,
        val cells: List<Pair<String, String>>,
        val heroLabel: String? = null,
        val heroValue: String? = null,
        val heroSub: String? = null,
        val heroPercent: Float? = null
    ) : DetailItem()

    data class Chart(
        val title: String,
        val subtitle: String,
        val chart: View
    ) : DetailItem()

    data class Section(
        val title: String,
        val total: Long?,
        val categoria: Categoria?,
        val showAdd: Boolean
    ) : DetailItem()

    data class MovementItem(val movimiento: Movimiento) : DetailItem()
    data class Empty(val text: String) : DetailItem()
}

class DetailAdapter(
    private val onMovementClick: (Movimiento) -> Unit,
    private val onMovementMenu: (Movimiento, View) -> Unit,
    private val onAdd: (Categoria) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<DetailItem>()

    fun submit(data: List<DetailItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    fun positionOfCategory(categoria: Categoria): Int =
        items.indexOfFirst { it is DetailItem.Section && it.categoria == categoria }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is DetailItem.Summary -> TYPE_SUMMARY
        is DetailItem.Chart -> TYPE_CHART
        is DetailItem.Section -> TYPE_SECTION
        is DetailItem.MovementItem -> TYPE_MOVEMENT
        is DetailItem.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SUMMARY -> SummaryVH(ItemSummaryCardBinding.inflate(inflater, parent, false))
            TYPE_CHART -> ChartVH(ItemChartBinding.inflate(inflater, parent, false))
            TYPE_SECTION -> SectionVH(ItemSectionHeaderBinding.inflate(inflater, parent, false))
            TYPE_MOVEMENT -> MovementVH(ItemMovementBinding.inflate(inflater, parent, false))
            else -> EmptyVH(ItemEmptyBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is DetailItem.Summary -> (holder as SummaryVH).bind(item)
            is DetailItem.Chart -> (holder as ChartVH).bind(item)
            is DetailItem.Section -> (holder as SectionVH).bind(item)
            is DetailItem.MovementItem -> (holder as MovementVH).bind(item.movimiento)
            is DetailItem.Empty -> (holder as EmptyVH).bind(item.text)
        }
    }

    override fun getItemCount(): Int = items.size

    private inner class SummaryVH(private val binding: ItemSummaryCardBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DetailItem.Summary) {
            binding.title.text = item.title
            val hasHero = item.heroLabel != null && item.heroValue != null
            binding.heroRow.visibility = if (hasHero) View.VISIBLE else View.GONE
            binding.heroDivider.visibility = if (hasHero) View.VISIBLE else View.GONE
            if (hasHero) {
                binding.heroLabel.text = item.heroLabel
                binding.heroValue.text = item.heroValue
                binding.heroSub.text = item.heroSub.orEmpty()
                binding.heroSub.visibility = if (item.heroSub.isNullOrBlank()) View.GONE else View.VISIBLE
                val percent = item.heroPercent
                binding.heroProgressBlock.visibility = if (percent != null) View.VISIBLE else View.GONE
                if (percent != null) {
                    val value = percent.coerceIn(0f, 100f).toInt()
                    binding.heroProgress.progress = value
                    binding.heroPercent.text = "$value%"
                }
            }
            binding.cells.removeAllViews()
            item.cells.chunked(2).forEach { pair ->
                val row = LinearLayout(itemView.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                pair.forEach { (label, value) ->
                    val cell = ItemSummaryCellBinding.inflate(
                        LayoutInflater.from(itemView.context),
                        row,
                        false
                    )
                    cell.cellLabel.text = label
                    cell.cellValue.text = value
                    row.addView(cell.root)
                }
                if (pair.size == 1) {
                    val spacer = View(itemView.context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    }
                    row.addView(spacer)
                }
                binding.cells.addView(row)
            }
        }
    }

    private inner class ChartVH(private val binding: ItemChartBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DetailItem.Chart) {
            binding.title.text = item.title
            binding.subtitle.text = item.subtitle
            binding.subtitle.visibility =
                if (item.subtitle.isBlank()) View.GONE else View.VISIBLE
            binding.chartContainer.removeAllViews()
            (item.chart.parent as? ViewGroup)?.removeView(item.chart)
            binding.chartContainer.addView(item.chart)
        }
    }

    private inner class SectionVH(private val binding: ItemSectionHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DetailItem.Section) {
            binding.title.text = item.title
            binding.total.text = item.total?.let { Money.format(it) } ?: ""
            binding.total.visibility = if (item.total == null) View.GONE else View.VISIBLE
            binding.addButton.visibility = if (item.showAdd) View.VISIBLE else View.GONE
            binding.addButton.setOnClickListener {
                item.categoria?.let(onAdd)
            }
        }
    }

    private inner class MovementVH(private val binding: ItemMovementBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(m: Movimiento) {
            binding.concept.text = m.concepto
            binding.date.text = Dates.format(m.fecha)
            binding.amount.text = importe(m)

            val esPositivo = m.categoria == Categoria.INGRESO ||
                m.categoria == Categoria.ABONO ||
                m.categoria == Categoria.APORTE
            binding.amount.setTextColor(
                ContextCompat.getColor(
                    itemView.context,
                    if (esPositivo) R.color.success else R.color.text_primary
                )
            )

            if (m.subcategoria.isNullOrBlank()) {
                binding.subcategory.visibility = View.GONE
            } else {
                binding.subcategory.visibility = View.VISIBLE
                binding.subcategory.text = m.subcategoria
            }

            if (m.nota.isNullOrBlank()) {
                binding.note.visibility = View.GONE
            } else {
                binding.note.visibility = View.VISIBLE
                binding.note.text = m.nota
            }

            binding.card.setOnClickListener { onMovementClick(m) }
            binding.menu.setOnClickListener { onMovementMenu(m, it) }
        }

        private fun importe(m: Movimiento): String = when (m.categoria) {
            Categoria.INGRESO, Categoria.CARGO, Categoria.APORTE ->
                "+ ${Money.format(m.montoCentavos)}"
            Categoria.ABONO, Categoria.RETIRO ->
                "− ${Money.format(m.montoCentavos)}"
            else -> "− ${Money.format(m.montoCentavos)}"
        }
    }

    private inner class EmptyVH(private val binding: ItemEmptyBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(text: String) {
            binding.text.text = text
            binding.root.gravity = Gravity.CENTER
        }
    }

    companion object {
        private const val TYPE_SUMMARY = 0
        private const val TYPE_CHART = 1
        private const val TYPE_SECTION = 2
        private const val TYPE_MOVEMENT = 3
        private const val TYPE_EMPTY = 4
    }
}
