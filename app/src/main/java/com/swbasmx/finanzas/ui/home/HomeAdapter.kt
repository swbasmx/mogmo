package com.swbasmx.finanzas.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.databinding.ItemAccountBinding
import com.swbasmx.finanzas.databinding.ItemEmptyBinding
import com.swbasmx.finanzas.databinding.ItemHomeHeaderBinding
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.model.Direccion
import com.swbasmx.finanzas.model.Resumen
import com.swbasmx.finanzas.model.TotalesGlobales
import com.swbasmx.finanzas.util.Iconos
import com.swbasmx.finanzas.util.Money

sealed class HomeItem {
    data class Header(val totales: TotalesGlobales) : HomeItem()
    data class Account(val cuenta: Cuenta, val resumen: Resumen) : HomeItem()
    data class Empty(val text: String) : HomeItem()
}

class HomeAdapter(
    private val onAccountClick: (Cuenta) -> Unit,
    private val onAccountMenu: (Cuenta, View) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<HomeItem>()

    fun submit(data: List<HomeItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is HomeItem.Header -> TYPE_HEADER
        is HomeItem.Account -> TYPE_ACCOUNT
        is HomeItem.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVH(ItemHomeHeaderBinding.inflate(inflater, parent, false))
            TYPE_ACCOUNT -> AccountVH(ItemAccountBinding.inflate(inflater, parent, false))
            else -> EmptyVH(ItemEmptyBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is HomeItem.Header -> (holder as HeaderVH).bind(item.totales)
            is HomeItem.Account -> (holder as AccountVH).bind(item.cuenta, item.resumen)
            is HomeItem.Empty -> (holder as EmptyVH).bind(item.text)
        }
    }

    override fun getItemCount(): Int = items.size

    private inner class HeaderVH(private val binding: ItemHomeHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(t: TotalesGlobales) {
            binding.valueDebt.text = Money.format(t.deuda)
            binding.valueReceivable.text = Money.format(t.porCobrar)
            binding.valueInvested.text = Money.format(t.invertido)
            binding.valueProfit.text = Money.formatSigned(t.utilidad)
        }
    }

    private inner class AccountVH(private val binding: ItemAccountBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(cuenta: Cuenta, resumen: Resumen) {
            binding.name.text = cuenta.nombre
            binding.icon.setImageResource(Iconos.resFor(cuenta.icono))

            if (cuenta.tipo == CuentaTipo.DEUDA) {
                val direccion = if (cuenta.direccion == Direccion.ME_DEBEN) "Me deben" else "Debo"
                binding.type.text = "Deuda · $direccion"
                binding.amount.text = Money.format(resumen.saldoDeuda)
                binding.secondary.text =
                    "${Money.formatPercent(resumen.porcentajePagado)} pagado · " +
                        "${Money.format(resumen.cargos)} cargado"
            } else {
                binding.type.text = "Inversión"
                binding.amount.text = Money.format(resumen.costoTotal)
                binding.secondary.text = if (cuenta.usarIngresos && resumen.ingresos > 0) {
                    "ROI ${Money.formatPercent(resumen.roi)} · Utilidad ${Money.formatSigned(resumen.utilidad)}"
                } else {
                    "Rentabilidad pendiente · ${Money.format(resumen.inversionTotal)} invertido"
                }
            }

            binding.card.setOnClickListener { onAccountClick(cuenta) }
            binding.menu.setOnClickListener { onAccountMenu(cuenta, it) }
        }
    }

    private inner class EmptyVH(private val binding: ItemEmptyBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(text: String) {
            binding.text.text = text
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ACCOUNT = 1
        private const val TYPE_EMPTY = 2
    }
}
