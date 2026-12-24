package com.swbasmx.mogmo.ui.movements

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.ItemDateHeaderBinding
import com.swbasmx.mogmo.databinding.ItemMovementBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.Money

sealed class MovementListItem {
    data class DateHeader(val text: String) : MovementListItem()
    data class MovementItem(val item: MovimientoGlobal) : MovementListItem()
}

class MovementsAdapter(
    private val onMovementClick: (MovimientoGlobal) -> Unit,
    private val onMovementMenu: (MovimientoGlobal, View) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<MovementListItem>()

    fun itemAt(position: Int): MovementListItem? = items.getOrNull(position)

    fun headerForPosition(position: Int): String? {
        for (i in position.coerceAtMost(items.lastIndex) downTo 0) {
            val item = items.getOrNull(i)
            if (item is MovementListItem.DateHeader) return item.text
        }
        return null
    }

    fun submit(data: List<MovementListItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is MovementListItem.DateHeader -> TYPE_HEADER
        is MovementListItem.MovementItem -> TYPE_MOVEMENT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            DateVH(ItemDateHeaderBinding.inflate(inflater, parent, false))
        } else {
            MovementVH(ItemMovementBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is MovementListItem.DateHeader -> (holder as DateVH).bind(item.text)
            is MovementListItem.MovementItem -> (holder as MovementVH).bind(item.item)
        }
    }

    override fun getItemCount(): Int = items.size

    private inner class DateVH(private val binding: ItemDateHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(text: String) {
            binding.dateText.text = text
        }
    }

    private inner class MovementVH(private val binding: ItemMovementBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: MovimientoGlobal) {
            val m = item.movimiento
            val context = binding.root.context
            binding.concept.text = m.concepto
            binding.date.text = Dates.format(m.fecha)
            binding.amount.text = importe(m)
            val positivo = m.categoria == Categoria.INGRESO ||
                m.categoria == Categoria.ABONO ||
                m.categoria == Categoria.APORTE
            binding.amount.setTextColor(
                ContextCompat.getColor(
                    context,
                    when {
                        m.categoria == Categoria.INGRESO || m.categoria == Categoria.ABONO -> R.color.money_income
                        m.categoria == Categoria.APORTE -> R.color.money_savings
                        else -> R.color.money_expense
                    }
                )
            )
            binding.subcategory.visibility = View.VISIBLE
            binding.subcategory.text = item.cuentaNombre
            binding.note.visibility = View.VISIBLE
            binding.note.text = Labels(context).categoriaCorta(m.categoria)
            binding.card.setOnClickListener { onMovementClick(item) }
            binding.menu.setOnClickListener { onMovementMenu(item, it) }
        }

        private fun importe(m: com.swbasmx.mogmo.model.Movimiento): String = when (m.categoria) {
            Categoria.INGRESO, Categoria.CARGO, Categoria.APORTE ->
                "+ ${Money.format(m.montoCentavos)}"
            Categoria.ABONO, Categoria.RETIRO ->
                "− ${Money.format(m.montoCentavos)}"
            else -> "− ${Money.format(m.montoCentavos)}"
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_MOVEMENT = 1
    }
}
