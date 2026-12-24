package com.swbasmx.mogmo.ui.home

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.ItemAccountBinding
import com.swbasmx.mogmo.databinding.ItemHomeEmptyBinding
import com.swbasmx.mogmo.databinding.ItemHomeHeaderBinding
import com.swbasmx.mogmo.databinding.ItemHomeSectionBinding
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.util.Money
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.AccountAvatar

sealed class HomeItem {
    data class Carousel(val dashboard: HomeDashboard) : HomeItem()
    data class Account(val cuenta: Cuenta, val resumen: Resumen) : HomeItem()
    data class Section(val title: String, val total: String) : HomeItem()
    data class Empty(val text: String) : HomeItem()
}

class HomeAdapter(
    private val onAccountClick: (Cuenta) -> Unit,
    private val onAccountMenu: (Cuenta, View) -> Unit,
    private val onAddAccount: () -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<HomeItem>()
    private var carouselPage = 0

    fun submit(data: List<HomeItem>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is HomeItem.Carousel -> TYPE_CAROUSEL
        is HomeItem.Account -> TYPE_ACCOUNT
        is HomeItem.Section -> TYPE_SECTION
        is HomeItem.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_CAROUSEL -> CarouselVH(ItemHomeHeaderBinding.inflate(inflater, parent, false))
            TYPE_ACCOUNT -> AccountVH(ItemAccountBinding.inflate(inflater, parent, false))
            TYPE_SECTION -> SectionVH(ItemHomeSectionBinding.inflate(inflater, parent, false))
            else -> EmptyVH(ItemHomeEmptyBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is HomeItem.Carousel -> (holder as CarouselVH).bind(item.dashboard)
            is HomeItem.Account -> (holder as AccountVH).bind(item.cuenta, item.resumen)
            is HomeItem.Section -> (holder as SectionVH).bind(item)
            is HomeItem.Empty -> (holder as EmptyVH).bind(item.text)
        }
    }

    override fun getItemCount(): Int = items.size

    private inner class CarouselVH(private val binding: ItemHomeHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private var callback: ViewPager2.OnPageChangeCallback? = null

        fun bind(dashboard: HomeDashboard) {
            binding.carousel.adapter = HomeCarouselAdapter(dashboard)
            binding.carousel.offscreenPageLimit = 1
            binding.carousel.setPageTransformer { page, position ->
                val scale = 1f - (kotlin.math.abs(position) * 0.05f).coerceAtMost(0.05f)
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = 1f - (kotlin.math.abs(position) * 0.18f).coerceAtMost(0.18f)
            }
            binding.carousel.setCurrentItem(carouselPage.coerceIn(0, 1), false)
            callback?.let { binding.carousel.unregisterOnPageChangeCallback(it) }
            callback = object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    carouselPage = position
                    updateDots(position)
                }
            }.also { binding.carousel.registerOnPageChangeCallback(it) }
            updateDots(binding.carousel.currentItem)
        }

        private fun updateDots(position: Int) {
            val context = binding.root.context
            val accent = MaterialColors.getColor(binding.root, MaterialR.attr.colorPrimary)
            val outline = MaterialColors.getColor(binding.root, MaterialR.attr.colorOutline)
            styleDot(binding.dot0, position == 0, accent, outline)
            styleDot(binding.dot1, position == 1, accent, outline)
        }

        private fun styleDot(view: View, selected: Boolean, accent: Int, outline: Int) {
            val width = dp(if (selected) 18 else 6)
            val height = dp(6)
            view.layoutParams = LinearLayout.LayoutParams(width, height).apply {
                marginEnd = dp(6)
            }
            view.background = GradientDrawable().apply {
                cornerRadius = height / 2f
                setColor(if (selected) accent else outline)
            }
        }

        private fun dp(value: Int): Int =
            (value * binding.root.resources.displayMetrics.density).toInt()
    }

    private inner class AccountVH(private val binding: ItemAccountBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(cuenta: Cuenta, resumen: Resumen) {
            binding.name.text = cuenta.nombre
            AccountAvatar.load(binding.icon, cuenta)

            val context = binding.root.context
            binding.goalProgress.visibility = View.GONE
            when (cuenta.tipo) {
                CuentaTipo.DEUDA -> {
                    val direccion = Labels(context).direccion(cuenta.direccion)
                    binding.type.text = context.getString(R.string.account_type_debt, direccion)
                    binding.amount.text = Money.format(resumen.saldoDeuda)
                    binding.amount.setTextColor(
                        androidx.core.content.ContextCompat.getColor(context, R.color.money_debt)
                    )
                    binding.secondary.text = context.getString(
                        R.string.paid_summary_short,
                        Money.formatPercent(resumen.porcentajePagado)
                    )
                }

                CuentaTipo.AHORRO -> {
                    val objetivo = cuenta.metaCentavos
                    val ahorrado = resumen.ahorrado
                    binding.type.text = context.getString(R.string.savings_goal)
                    binding.amount.text = Money.format(ahorrado)
                    binding.amount.setTextColor(
                        androidx.core.content.ContextCompat.getColor(context, R.color.money_savings)
                    )
                    binding.secondary.text = context.getString(
                        R.string.goal_due,
                        Money.format(objetivo)
                    )
                    if (objetivo > 0) {
                        binding.goalProgress.visibility = View.VISIBLE
                        binding.goalProgress.progress = ((ahorrado * 100) / objetivo)
                            .coerceIn(0, 100)
                            .toInt()
                    }
                }

                CuentaTipo.INVERSION -> {
                    binding.type.text = context.getString(R.string.investment)
                    binding.amount.text = Money.format(resumen.costoTotal)
                    binding.amount.setTextColor(
                        androidx.core.content.ContextCompat.getColor(context, R.color.money_investment)
                    )
                    binding.secondary.text = if (cuenta.usarIngresos && resumen.ingresos > 0) {
                        context.getString(
                            R.string.account_roi_summary,
                            Money.formatPercent(resumen.roi),
                            Money.formatSigned(resumen.utilidad)
                        )
                    } else {
                        context.getString(R.string.pendiente)
                    }
                }
            }

            binding.card.setOnClickListener { onAccountClick(cuenta) }
            binding.menu.setOnClickListener { onAccountMenu(cuenta, it) }
        }
    }

    private inner class SectionVH(private val binding: ItemHomeSectionBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: HomeItem.Section) {
            binding.title.text = item.title
            binding.total.text = item.total
        }
    }

    private inner class EmptyVH(private val binding: ItemHomeEmptyBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(text: String) {
            binding.text.text = text
            binding.emptyAction.setOnClickListener { onAddAccount() }
        }
    }

    companion object {
        private const val TYPE_CAROUSEL = 0
        private const val TYPE_ACCOUNT = 1
        private const val TYPE_SECTION = 2
        private const val TYPE_EMPTY = 3
    }
}
