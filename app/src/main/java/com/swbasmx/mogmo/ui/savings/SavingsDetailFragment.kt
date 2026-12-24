package com.swbasmx.mogmo.ui.savings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.google.android.material.R as MaterialR
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.FragmentSavingsDetailBinding
import com.swbasmx.mogmo.databinding.ItemMovementBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.ui.detail.DetailAdapter
import com.swbasmx.mogmo.ui.detail.DetailItem
import com.swbasmx.mogmo.ui.dialog.AccountDialog
import com.swbasmx.mogmo.ui.dialog.MovementDialog
import com.swbasmx.mogmo.util.AccountAvatar
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

class SavingsDetailFragment : Fragment() {

    private var _binding: FragmentSavingsDetailBinding? = null
    private val binding get() = _binding!!
    private var cuentaId = 0L
    private var cuenta: Cuenta? = null
    private var movimientos: List<Movimiento> = emptyList()
    private var resumen = Resumen()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSavingsDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cuentaId = requireArguments().getLong(ARG_CUENTA_ID)

        binding.toolbar.setNavigationOnClickListener { parentFragmentManager.popBackStack() }
        binding.toolbar.inflateMenu(R.menu.menu_savings_detail)
        binding.toolbar.menu.findItem(R.id.action_edit_goal)?.iconTintList =
            android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_edit_goal -> {
                    AccountDialog.newInstance(CuentaTipo.AHORRO, cuentaId)
                        .show(parentFragmentManager, "cuenta_ahorro_editar")
                    true
                }

                R.id.action_export_csv -> {
                    (requireActivity() as MainActivity).exportCsv(cuentaId, null)
                    true
                }

                R.id.action_delete_goal -> {
                    confirmarEliminar()
                    true
                }

                else -> false
            }
        }

        binding.addButton.setOnClickListener {
            binding.addButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            MovementDialog.newInstance(cuentaId, Categoria.APORTE)
                .show(parentFragmentManager, "aporte_nuevo")
        }
        binding.withdrawButton.setOnClickListener {
            binding.withdrawButton.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            MovementDialog.newInstance(cuentaId, Categoria.RETIRO)
                .show(parentFragmentManager, "retiro_nuevo")
        }
        binding.seeAll.setOnClickListener { mostrarTodos() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                (requireActivity() as MainActivity).dataChanged.collect { cargar() }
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
                Triple(
                    main.repositorio.obtenerCuenta(cuentaId),
                    main.repositorio.listarMovimientos(cuentaId),
                    main.repositorio.resumen(cuentaId)
                )
            }
            val cuenta = data.first ?: run {
                parentFragmentManager.popBackStack()
                return@launch
            }
            this@SavingsDetailFragment.cuenta = cuenta
            movimientos = data.second
            resumen = data.third
            bind(cuenta)
        }
    }

    private fun bind(cuenta: Cuenta) {
        binding.goalName.text = cuenta.nombre
        AccountAvatar.loadCover(binding.cover, cuenta)
        AccountAvatar.loadCoverBackdrop(binding.backdrop, cuenta)

        val objetivo = cuenta.metaCentavos
        val ahorrado = resumen.ahorrado
        val progreso = if (objetivo > 0) {
            ((ahorrado * 100) / objetivo).coerceIn(0, 100).toInt()
        } else 0

        binding.goalAmount.text = Money.format(ahorrado)
        binding.goalTarget.text = getString(R.string.goal_due, Money.format(objetivo))
        binding.goalRing.setColors(
            MaterialColors.getColor(binding.goalRing, MaterialR.attr.colorPrimary),
            MaterialColors.getColor(binding.goalRing, MaterialR.attr.colorOutline),
            MaterialColors.getColor(binding.goalRing, MaterialR.attr.colorOnSurface),
            MaterialColors.getColor(binding.goalRing, MaterialR.attr.colorOnSurfaceVariant)
        )
        binding.goalRing.animateTo(
            progreso.toFloat(),
            getString(R.string.goal_complete_short)
        )
        binding.goalStatus.text = if (objetivo > 0 && ahorrado >= objetivo) {
            getString(R.string.goal_completed)
        } else {
            getString(R.string.goal_in_progress)
        }
        binding.goalDeadline.text = cuenta.fechaMeta?.let {
            getString(R.string.goal_deadline_label, Dates.format(it))
        } ?: getString(R.string.goal_no_deadline)
        val aportes = movimientos.filter { it.categoria == Categoria.APORTE }
        val meses = aportes.map { YearMonth.from(java.time.LocalDate.ofEpochDay(it.fecha)) }
            .distinct()
        if (aportes.isNotEmpty() && objetivo > ahorrado) {
            val promedio = aportes.sumOf { it.montoCentavos } / meses.size.coerceAtLeast(1)
            if (promedio > 0) {
                val faltanMeses = ((objetivo - ahorrado + promedio - 1) / promedio)
                    .coerceAtLeast(1)
                val fecha = YearMonth.now().plusMonths(faltanMeses)
                val projection = "${Dates.monthLabel(fecha.atDay(1).toEpochDay())} ${fecha.year}"
                val late = cuenta.fechaMeta?.let {
                    val deadline = YearMonth.from(java.time.LocalDate.ofEpochDay(it))
                    fecha.isAfter(deadline)
                } ?: false
                binding.goalProjection.text = getString(
                    if (late) R.string.goal_projection_late else R.string.goal_projection_on_track,
                    projection
                )
                binding.goalProjection.visibility = View.VISIBLE
            }
        } else {
            binding.goalProjection.visibility = View.GONE
        }
        binding.contributionsValue.text = Money.format(resumen.aportes)
        binding.withdrawalsValue.text = Money.format(resumen.retiros)
        binding.remainingValue.text = getString(
            R.string.remaining_amount,
            Money.format((objetivo - ahorrado).coerceAtLeast(0))
        )

        renderRecent()
    }

    private fun renderRecent() {
        binding.recentContainer.removeAllViews()
        val recientes = movimientos.sortedByDescending { it.fecha }.take(4)
        binding.seeAll.visibility = if (movimientos.size > 4) View.VISIBLE else View.GONE
        if (recientes.isEmpty()) {
            binding.recentContainer.addView(TextView(requireContext()).apply {
                text = getString(R.string.no_movements)
                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted))
                textSize = 13f
                setPadding(0, dp(12), 0, dp(12))
            })
            return
        }
        val inflater = LayoutInflater.from(requireContext())
        recientes.forEach { movimiento ->
            val row = ItemMovementBinding.inflate(inflater, binding.recentContainer, false)
            bindMovement(row, movimiento)
            binding.recentContainer.addView(row.root)
        }
    }

    private fun bindMovement(row: ItemMovementBinding, movimiento: Movimiento) {
        row.concept.text = movimiento.concepto
        row.date.text = Dates.format(movimiento.fecha)
        row.amount.text = importe(movimiento)
        row.amount.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (movimiento.categoria == Categoria.APORTE) R.color.money_savings else R.color.money_expense
            )
        )
        row.subcategory.visibility = if (movimiento.subcategoria.isNullOrBlank()) View.GONE else View.VISIBLE
        row.subcategory.text = movimiento.subcategoria
        row.note.visibility = if (movimiento.nota.isNullOrBlank()) View.GONE else View.VISIBLE
        row.note.text = movimiento.nota
        row.card.setOnClickListener {
            MovementDialog.newInstance(cuentaId, movimiento.categoria, movimiento.id)
                .show(parentFragmentManager, "movimiento_editar")
        }
        row.menu.setOnClickListener { anchor -> menuMovimiento(movimiento, anchor) }
    }

    private fun importe(movimiento: Movimiento): String = when (movimiento.categoria) {
        Categoria.APORTE -> "+ ${Money.format(movimiento.montoCentavos)}"
        else -> "− ${Money.format(movimiento.montoCentavos)}"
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
                    withContext(Dispatchers.IO) {
                        main.repositorio.eliminarMovimiento(movimiento.id)
                    }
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

    private fun mostrarTodos() {
        val dialog = BottomSheetDialog(requireContext())
        val recycler = RecyclerView(requireContext()).apply {
            layoutManager = LinearLayoutManager(requireContext())
            setPadding(dp(16), dp(16), dp(16), dp(24))
            clipToPadding = false
        }
        val adapter = DetailAdapter(
            onMovementClick = { movimiento ->
                dialog.dismiss()
                MovementDialog.newInstance(cuentaId, movimiento.categoria, movimiento.id)
                    .show(parentFragmentManager, "movimiento_editar")
            },
            onMovementMenu = { movimiento, anchor ->
                dialog.dismiss()
                menuMovimiento(movimiento, anchor)
            },
            onAdd = { }
        )
        adapter.submit(movimientos.map { DetailItem.MovementItem(it) })
        recycler.adapter = adapter
        dialog.setContentView(recycler)
        dialog.show()
    }

    private fun confirmarEliminar() {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarCuenta(cuentaId) }
                    main.notifyDataChanged()
                    parentFragmentManager.popBackStack()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_CUENTA_ID = "cuenta_id"

        fun newInstance(cuentaId: Long): SavingsDetailFragment =
            SavingsDetailFragment().apply {
                arguments = Bundle().apply { putLong(ARG_CUENTA_ID, cuentaId) }
            }
    }
}
