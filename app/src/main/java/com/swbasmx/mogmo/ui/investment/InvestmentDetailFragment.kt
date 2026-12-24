package com.swbasmx.mogmo.ui.investment

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.google.android.material.R as MaterialR
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.FragmentInvestmentDetailBinding
import com.swbasmx.mogmo.databinding.ItemChartBinding
import com.swbasmx.mogmo.databinding.ItemDashboardStatBinding
import com.swbasmx.mogmo.databinding.ItemMovementBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.DuracionSubcategoria
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.ui.chart.BarChartView
import com.swbasmx.mogmo.ui.chart.ChartBar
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
import java.util.Locale

class InvestmentDetailFragment : Fragment() {

    private var _binding: FragmentInvestmentDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: DetailAdapter
    private var cuentaId: Long = 0
    private var cuenta: Cuenta? = null
    private var movimientos: List<Movimiento> = emptyList()
    private var resumen: Resumen = Resumen()
    private var duraciones: List<DuracionSubcategoria> = emptyList()
    private var tabsConfiguredFor: Boolean? = null
    private var tabCategorias: List<Categoria?> = emptyList()
    private var selectedSubcategory: String? = null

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

                R.id.action_export_csv -> {
                    main.exportCsv(cuentaId, currentCategories())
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

        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                renderTab(tab.position)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = renderTab(tab.position)
        })

        binding.dashboardSeeAll.setOnClickListener { showAllMovements() }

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
            movimientos = data.movimientos
            resumen = data.resumen
            duraciones = data.duraciones

            binding.toolbar.title = cuenta.nombre
            binding.toolbar.subtitle = getString(R.string.investment)
            val iconTint = ColorStateList.valueOf(
                MaterialColors.getColor(binding.toolbar, MaterialR.attr.colorOnSurfaceVariant)
            )
            binding.toolbar.menu.findItem(R.id.action_edit)?.iconTintList = iconTint
            binding.toolbar.menu.findItem(R.id.action_export)?.iconTintList = iconTint
            binding.toolbar.menu.findItem(R.id.action_toggle_incomes)?.title =
                getString(if (cuenta.usarIngresos) R.string.hide_incomes else R.string.show_incomes)

            configurarTabs(cuenta.usarIngresos)
            val position = binding.tabs.selectedTabPosition.coerceAtLeast(0)
            renderTab(position)
        }
    }

    private fun currentCategories(): Set<Categoria>? {
        return when (tabCategorias.getOrNull(binding.tabs.selectedTabPosition)) {
            null -> null
            Categoria.INVERSION -> setOf(
                Categoria.INVERSION,
                Categoria.GASTO,
                Categoria.GASTO_EXTRA
            )
            else -> setOf(tabCategorias[binding.tabs.selectedTabPosition]!!)
        }
    }

    private fun configurarTabs(usarIngresos: Boolean) {
        if (tabsConfiguredFor == usarIngresos) return
        tabsConfiguredFor = usarIngresos
        val categorias = mutableListOf<Categoria?>(
            null,
            Categoria.INVERSION
        )
        if (usarIngresos) categorias.add(Categoria.INGRESO)
        tabCategorias = categorias
        val titulos = intArrayOf(
            R.string.tab_summary,
            R.string.tab_investment,
            R.string.tab_incomes
        )
        binding.tabs.removeAllTabs()
        categorias.indices.forEach { index ->
            binding.tabs.addTab(binding.tabs.newTab().setText(titulos[index]))
        }
    }

    private fun renderTab(position: Int) {
        val categoria = tabCategorias.getOrNull(position)
        if (categoria == null) {
            binding.subcategoryScroll.visibility = View.GONE
            binding.dashboardScroll.visibility = View.VISIBLE
            binding.recycler.visibility = View.GONE
            bindDashboard()
            return
        }

        binding.dashboardScroll.visibility = View.GONE
        binding.recycler.visibility = View.VISIBLE
        val gastos = movimientos.filter {
            it.categoria == Categoria.GASTO || it.categoria == Categoria.GASTO_EXTRA
        }
        val gastosGroups = gastos
            .groupBy { it.subcategoria?.trim().orEmpty() }
            .toList()
            .sortedBy { it.first.lowercase() }

        if (categoria == Categoria.INVERSION) {
            if (gastosGroups.none { it.first == selectedSubcategory }) selectedSubcategory = null
            renderSubcategories(gastosGroups, gastos)
            val gastosVisibles = selectedSubcategory?.let { key ->
                gastos.filter { it.subcategoria?.trim().orEmpty() == key }
            } ?: gastos
            val inversiones = movimientos.filter { it.categoria == Categoria.INVERSION }
            val items = mutableListOf<DetailItem>()
            items.add(
                DetailItem.Section(
                    getString(R.string.investment),
                    resumen.inversionTotal,
                    Categoria.INVERSION,
                    showAdd = true
                )
            )
            if (inversiones.isEmpty()) {
                items.add(DetailItem.Empty(getString(R.string.no_movements)))
            } else {
                inversiones.sortedByDescending { it.fecha }
                    .forEach { items.add(DetailItem.MovementItem(it)) }
            }
            items.add(
                DetailItem.Section(
                    selectedSubcategory?.ifBlank { getString(R.string.no_subcategory) }
                        ?: getString(R.string.expenses),
                    gastosVisibles.sumOf { it.montoCentavos },
                    Categoria.GASTO,
                    showAdd = true
                )
            )
            if (gastosVisibles.isEmpty()) {
                items.add(DetailItem.Empty(getString(R.string.no_movements)))
            } else {
                gastosVisibles.sortedByDescending { it.fecha }
                    .forEach { items.add(DetailItem.MovementItem(it)) }
            }
            adapter.submit(items)
            return
        }

        binding.subcategoryScroll.visibility = View.GONE
        selectedSubcategory = null
        val items = mutableListOf<DetailItem>()
        val filtrados = movimientos.filter { it.categoria == categoria }
        items.add(
            DetailItem.Section(
                Labels(requireContext()).categoria(categoria),
                totalDe(categoria),
                categoria,
                showAdd = true
            )
        )
        if (filtrados.isEmpty()) {
            items.add(DetailItem.Empty(getString(R.string.no_movements)))
        } else {
            filtrados.forEach { items.add(DetailItem.MovementItem(it)) }
        }
        adapter.submit(items)
    }

    private fun renderSubcategories(
        groups: List<Pair<String, List<Movimiento>>>,
        all: List<Movimiento>
    ) {
        val context = requireContext()
        val accent = MaterialColors.getColor(binding.root, MaterialR.attr.colorPrimary)
        val onAccent = MaterialColors.getColor(binding.root, MaterialR.attr.colorOnPrimary)
        val surface = MaterialColors.getColor(binding.root, MaterialR.attr.colorSurface)
        val onSurface = MaterialColors.getColor(binding.root, MaterialR.attr.colorOnSurface)
        val outline = MaterialColors.getColor(binding.root, MaterialR.attr.colorOutline)
        binding.subcategoryCarousel.removeAllViews()
        binding.subcategoryScroll.visibility = View.VISIBLE

        fun addCard(name: String?, total: Long, selected: Boolean, isAction: Boolean = false) {
            val card = com.google.android.material.card.MaterialCardView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(132), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
                setRadius(dp(18).toFloat())
                setStrokeWidth(if (selected) 0 else dp(1))
                setStrokeColor(outline)
                setCardBackgroundColor(if (selected) accent else surface)
                cardElevation = 0f
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (isAction) {
                        crearSeccion()
                    } else {
                        selectedSubcategory = name
                        renderTab(binding.tabs.selectedTabPosition)
                    }
                }
                setOnLongClickListener { anchor ->
                    if (!isAction && !name.isNullOrBlank()) {
                        menuSeccion(name, anchor)
                        true
                    } else false
                }
            }
            val box = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            box.addView(TextView(context).apply {
                text = if (isAction) "+ ${getString(R.string.new_section)}"
                else name?.ifBlank { getString(R.string.no_subcategory) }
                    ?: getString(R.string.all)
                setTextColor(if (selected) onAccent else onSurface)
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            box.addView(TextView(context).apply {
                text = if (isAction) "" else Money.format(total)
                setTextColor(if (selected) onAccent else MaterialColors.getColor(binding.root, MaterialR.attr.colorOnSurfaceVariant))
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            card.addView(box)
            binding.subcategoryCarousel.addView(card)
        }

        addCard(null, all.sumOf { it.montoCentavos }, selectedSubcategory == null)
        groups.forEach { (name, list) ->
            addCard(name, list.sumOf { it.montoCentavos }, selectedSubcategory == name)
        }
        addCard(null, 0L, false, isAction = true)
    }

    private fun crearSeccion() {
        val input = android.widget.EditText(requireContext()).apply {
            hint = getString(R.string.section_name)
            setSingleLine(true)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.new_section)
            .setView(input)
            .setPositiveButton(R.string.continue_text) { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isNotBlank()) {
                    MovementDialog.newInstance(
                        cuentaId,
                        Categoria.GASTO,
                        subcategoria = name
                    ).show(parentFragmentManager, "movimiento_seccion")
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun menuSeccion(name: String, anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.edit_section))
        popup.menu.add(0, 2, 1, getString(R.string.delete_section))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    editarSeccion(name)
                    true
                }
                2 -> {
                    eliminarSeccion(name)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun editarSeccion(name: String) {
        val input = android.widget.EditText(requireContext()).apply {
            setText(name)
            setSingleLine(true)
            setSelection(name.length)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_section)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val nuevo = input.text?.toString()?.trim().orEmpty()
                if (nuevo.isNotBlank() && nuevo != name) {
                    val main = requireActivity() as MainActivity
                    viewLifecycleOwner.lifecycleScope.launch {
                        withContext(Dispatchers.IO) {
                            main.repositorio.renombrarSubcategoria(cuentaId, name, nuevo)
                        }
                        selectedSubcategory = nuevo
                        main.notifyDataChanged()
                        cargar()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun eliminarSeccion(name: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_section)
            .setMessage(R.string.section_delete_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                val main = requireActivity() as MainActivity
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        main.repositorio.quitarSubcategoria(cuentaId, name)
                    }
                    selectedSubcategory = null
                    main.notifyDataChanged()
                    cargar()
                    Snackbar.make(binding.root, R.string.section_deleted, Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun totalDe(categoria: Categoria): Long = when (categoria) {
        Categoria.INVERSION -> resumen.inversionTotal
        Categoria.GASTO -> resumen.gastos + resumen.gastosExtra
        Categoria.GASTO_EXTRA -> resumen.gastosExtra
        Categoria.INGRESO -> resumen.ingresos
        else -> 0L
    }

    private fun bindDashboard() {
        val cuenta = cuenta ?: return
        binding.dashboardAmount.text = Money.format(resumen.costoTotal)
        binding.dashboardSub.text = getString(R.string.cost_sub)

        val hayIngresos = cuenta.usarIngresos && resumen.ingresos > 0
        val positivo = hayIngresos && resumen.utilidad >= 0
        val statusText = when {
            !hayIngresos -> getString(R.string.pendiente)
            positivo -> getString(R.string.rentable)
            else -> getString(R.string.en_recuperacion)
        }
        binding.dashboardStatus.text = statusText
        val statusColor = when {
            !hayIngresos -> R.color.warning
            positivo -> R.color.money_income
            else -> R.color.warning
        }
        val statusBg = when {
            !hayIngresos -> R.color.warning_bg
            positivo -> R.color.success_bg
            else -> R.color.warning_bg
        }
        binding.dashboardStatus.setTextColor(ContextCompat.getColor(requireContext(), statusColor))
        binding.dashboardStatus.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(requireContext(), statusBg))

        val accent = MaterialColors.getColor(requireView(), MaterialR.attr.colorPrimary)
        val accent2 = MaterialColors.getColor(requireView(), MaterialR.attr.colorSecondary)
        val accent3 = MaterialColors.getColor(requireView(), MaterialR.attr.colorTertiary)
        binding.dashboardStack.setSegments(
            listOf(
                resumen.inversionTotal to accent,
                (resumen.gastos + resumen.gastosExtra) to accent2
            )
        )
        binding.dashboardLegend1.text = legend(
            "${getString(R.string.investment)} ${Money.format(resumen.inversionTotal)}",
            accent
        )
        binding.dashboardLegend2.text = legend(
            "${getString(R.string.expenses)} ${Money.format(resumen.gastos + resumen.gastosExtra)}",
            accent2
        )
        binding.dashboardLegend3.visibility = View.GONE

        buildStats(cuenta)

        binding.dashboardRecoveredCard.visibility = if (hayIngresos) View.VISIBLE else View.GONE
        binding.dashboardRecovered.text = Money.formatPercent(resumen.recuperado)
        binding.dashboardRecoveredChip.text = statusText
        binding.dashboardRecoveredChip.setTextColor(
            ContextCompat.getColor(requireContext(), statusColor)
        )
        binding.dashboardRecoveredChip.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(requireContext(), statusBg))
        binding.dashboardRecoveredBar.progress = resumen.recuperado.toInt().coerceIn(0, 100)

        buildRecent()
        buildDurations()
    }

    private fun buildDurations() {
        binding.dashboardDurations.removeAllViews()
        val withCycles = duraciones.filter { it.ciclos.isNotEmpty() }
        if (withCycles.isEmpty()) {
            binding.dashboardDurations.addView(TextView(requireContext()).apply {
                text = getString(R.string.duration_empty)
                setTextColor(MaterialColors.getColor(binding.root, MaterialR.attr.colorOnSurfaceVariant))
                textSize = 12f
                setPadding(0, dp(12), 0, dp(12))
            })
            return
        }
        val inflater = LayoutInflater.from(requireContext())
        binding.dashboardDurations.addView(TextView(requireContext()).apply {
            text = getString(R.string.duration_title)
            setTextColor(MaterialColors.getColor(binding.root, MaterialR.attr.colorOnSurface))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(14), 0, dp(8))
        })
        withCycles.forEach { duracion ->
            val data = construirDuracion(duracion)
            val card = ItemChartBinding.inflate(inflater, binding.dashboardDurations, false)
            card.title.text = data.title
            card.subtitle.text = data.subtitle
            (data.chart.parent as? ViewGroup)?.removeView(data.chart)
            card.chartContainer.removeAllViews()
            card.chartContainer.addView(data.chart)
            binding.dashboardDurations.addView(card.root)
        }
    }

    private fun buildStats(cuenta: Cuenta) {
        val stats = mutableListOf<Triple<Int, String, String>>()
        stats.add(Triple(R.drawable.ic_wallet, getString(R.string.total_investment), Money.format(resumen.inversionTotal)))
        stats.add(
            Triple(
                R.drawable.ic_food,
                getString(R.string.expenses),
                Money.format(resumen.gastos + resumen.gastosExtra)
            )
        )
        if (cuenta.usarIngresos) {
            stats.add(Triple(R.drawable.ic_money, getString(R.string.incomes), Money.format(resumen.ingresos)))
            stats.add(Triple(R.drawable.ic_trending_up, getString(R.string.profit), Money.formatSigned(resumen.utilidad)))
            stats.add(Triple(R.drawable.ic_sale, getString(R.string.roi), Money.formatPercent(resumen.roi)))
        }

        binding.dashboardStats.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        stats.chunked(2).forEach { pair ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            pair.forEach { (icon, label, value) ->
                val card = ItemDashboardStatBinding.inflate(inflater, row, false)
                card.statIcon.setImageResource(icon)
                card.statLabel.text = label
                card.statValue.text = value
                row.addView(card.root)
            }
            if (pair.size == 1) {
                row.addView(View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
            binding.dashboardStats.addView(row)
        }
    }

    private fun buildRecent() {
        binding.dashboardRecent.removeAllViews()
        val recientes = movimientos.sortedByDescending { it.fecha }.take(3)
        binding.dashboardSeeAll.visibility = if (movimientos.isEmpty()) View.GONE else View.VISIBLE
        if (recientes.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = getString(R.string.no_movements)
                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted))
                textSize = 13f
                setPadding(0, dp(12), 0, dp(12))
            }
            binding.dashboardRecent.addView(empty)
            return
        }
        val inflater = LayoutInflater.from(requireContext())
        recientes.forEach { m ->
            val row = ItemMovementBinding.inflate(inflater, binding.dashboardRecent, false)
            bindMovementRow(row, m)
            binding.dashboardRecent.addView(row.root)
        }
    }

    private fun bindMovementRow(bindingRow: ItemMovementBinding, m: Movimiento) {
        bindingRow.concept.text = m.concepto
        bindingRow.date.text = Dates.format(m.fecha)
        bindingRow.amount.text = importe(m)
        val positivo = m.categoria == Categoria.INGRESO ||
            m.categoria == Categoria.ABONO ||
            m.categoria == Categoria.APORTE
        bindingRow.amount.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                when {
                    m.categoria == Categoria.INGRESO || m.categoria == Categoria.ABONO -> R.color.money_income
                    m.categoria == Categoria.APORTE -> R.color.money_savings
                    else -> R.color.money_expense
                }
            )
        )
        if (m.subcategoria.isNullOrBlank()) {
            bindingRow.subcategory.visibility = View.GONE
        } else {
            bindingRow.subcategory.visibility = View.VISIBLE
            bindingRow.subcategory.text = m.subcategoria
        }
        if (m.nota.isNullOrBlank()) {
            bindingRow.note.visibility = View.GONE
        } else {
            bindingRow.note.visibility = View.VISIBLE
            bindingRow.note.text = m.nota
        }
        bindingRow.card.setOnClickListener { m2 ->
            MovementDialog.newInstance(cuentaId, m.categoria, m.id)
                .show(parentFragmentManager, "movimiento_editar")
        }
        bindingRow.menu.setOnClickListener { anchor -> menuMovimiento(m, anchor) }
    }

    private fun showAllMovements() {
        val dialog = BottomSheetDialog(requireContext())
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
        }
        val title = TextView(requireContext()).apply {
            text = getString(R.string.movements)
            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        container.addView(title)
        val recycler = RecyclerView(requireContext()).apply {
            layoutManager = LinearLayoutManager(requireContext())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(480)
            )
        }
        val sheetAdapter = DetailAdapter(
            onMovementClick = { m ->
                dialog.dismiss()
                MovementDialog.newInstance(cuentaId, m.categoria, m.id)
                    .show(parentFragmentManager, "movimiento_editar")
            },
            onMovementMenu = { m, anchor ->
                dialog.dismiss()
                menuMovimiento(m, anchor)
            },
            onAdd = { }
        )
        sheetAdapter.submit(movimientos.map { DetailItem.MovementItem(it) })
        recycler.adapter = sheetAdapter
        container.addView(recycler)
        dialog.setContentView(container)
        dialog.show()
    }

    private fun importe(m: Movimiento): String = when (m.categoria) {
        Categoria.INGRESO, Categoria.CARGO, Categoria.APORTE ->
            "+ ${Money.format(m.montoCentavos)}"
        Categoria.ABONO, Categoria.RETIRO ->
            "− ${Money.format(m.montoCentavos)}"
        else -> "− ${Money.format(m.montoCentavos)}"
    }

    private fun legend(text: String, color: Int): CharSequence {
        val value = SpannableString("● $text")
        value.setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return value
    }

    private fun construirDuracion(duracion: DuracionSubcategoria): DetailItem.Chart {
        val bars = duracion.ciclos.mapIndexed { index, ciclo ->
            ChartBar(
                "C${index + 1}",
                ciclo.dias,
                if (ciclo.enCurso) ContextCompat.getColor(requireContext(), R.color.warning)
                else MaterialColors.getColor(requireView(), MaterialR.attr.colorPrimary)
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
        val enCurso = duracion.enCurso?.dias?.toString() ?: "—"
        return DetailItem.Chart(
            duracion.subcategoria,
            getString(R.string.duration_summary, promedio, enCurso),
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
