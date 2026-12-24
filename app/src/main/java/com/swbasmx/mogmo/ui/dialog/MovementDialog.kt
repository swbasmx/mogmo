package com.swbasmx.mogmo.ui.dialog

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.DialogMovementBinding
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.CurrencySettings
import com.swbasmx.mogmo.util.Labels
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale

class MovementDialog : BottomSheetDialogFragment() {

    private var _binding: DialogMovementBinding? = null
    private val binding get() = _binding!!
    private var selectedDate: Long = Dates.today()
    private var movimientoExistente: Movimiento? = null

    private val cuentaId: Long
        get() = requireArguments().getLong(ARG_CUENTA_ID)

    private val categoria: Categoria
        get() = Categoria.valueOf(requireArguments().getString(ARG_CATEGORIA)!!)

    private val movimientoId: Long
        get() = requireArguments().getLong(ARG_MOVIMIENTO_ID, 0L)

    private val esAhorro: Boolean
        get() = categoria == Categoria.APORTE || categoria == Categoria.RETIRO

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogMovementBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            v.updatePadding(bottom = ime)
            insets
        }
        (dialog as? BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        (dialog as? BottomSheetDialog)
            ?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)

        val main = requireActivity() as MainActivity
        movimientoExistente = if (movimientoId > 0) {
            main.repositorio.obtenerMovimiento(movimientoId)
        } else null

        binding.conceptLayout.visibility = if (esAhorro) View.GONE else View.VISIBLE
        binding.title.text = if (movimientoExistente != null) {
            getString(R.string.edit_movement)
        } else {
            "${getString(R.string.new_movement)} · ${Labels(requireContext()).categoria(categoria)}"
        }

        binding.amountLayout.prefixText = CurrencySettings.current.simbolo.trim() + " "

        if (movimientoId == 0L) {
            requireArguments().getString(ARG_SUBCATEGORIA)?.let {
                binding.subcategoryInput.setText(it)
            }
        }

        movimientoExistente?.let { m ->
            binding.conceptInput.setText(m.concepto)
            binding.amountInput.setText(formatoMonto(m.montoCentavos))
            binding.subcategoryInput.setText(m.subcategoria.orEmpty())
            binding.noteInput.setText(m.nota.orEmpty())
            selectedDate = m.fecha
        }
        actualizarFecha()

        binding.dateInput.setOnClickListener { abrirFecha() }
        binding.dateLayout.setEndIconOnClickListener { abrirFecha() }
        binding.chipToday.setOnClickListener {
            selectedDate = Dates.today()
            actualizarFecha()
            binding.dateChips.check(R.id.chipToday)
        }
        binding.chipYesterday.setOnClickListener {
            selectedDate = Dates.today() - 1
            actualizarFecha()
            binding.dateChips.check(R.id.chipYesterday)
        }
        binding.chipCustomDate.setOnClickListener {
            binding.dateChips.check(R.id.chipCustomDate)
            abrirFecha()
        }

        binding.cancelButton.setOnClickListener { dismiss() }
        binding.saveButton.setOnClickListener { guardar() }

        binding.amountInput.doAfterTextChanged {
            binding.amountLayout.error = null
            actualizarBotonGuardar()
        }
        binding.conceptInput.doAfterTextChanged {
            binding.conceptLayout.error = null
            actualizarBotonGuardar()
        }
        actualizarBotonGuardar()

        viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                Pair(
                    main.repositorio.sugerenciasConcepto(cuentaId, categoria),
                    main.repositorio.sugerenciasSubcategoria(cuentaId, categoria)
                )
            }
            configurarSugerencias(binding.conceptInput, data.first, R.drawable.ic_edit)
            configurarSugerencias(binding.subcategoryInput, data.second, R.drawable.ic_other)
        }
    }

    private fun configurarSugerencias(
        view: MaterialAutoCompleteTextView,
        items: List<String>,
        iconRes: Int
    ) {
        if (items.isEmpty()) return
        view.setAdapter(SuggestionAdapter(requireContext(), items, iconRes))
        view.threshold = 0
        view.setOnClickListener { view.showDropDown() }
        view.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) view.post { view.showDropDown() }
        }
    }

    private fun actualizarBotonGuardar() {
        val monto = Money.parseInput(binding.amountInput.text?.toString().orEmpty())
        val conceptoOk = esAhorro ||
            !binding.conceptInput.text?.toString().isNullOrBlank()
        binding.saveButton.isEnabled = monto != null && monto > 0 && conceptoOk
    }

    private fun abrirFecha() {
        val fecha = LocalDate.ofEpochDay(selectedDate)
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                selectedDate = LocalDate.of(year, month + 1, day).toEpochDay()
                actualizarFecha()
                binding.dateChips.check(R.id.chipCustomDate)
            },
            fecha.year,
            fecha.monthValue - 1,
            fecha.dayOfMonth
        ).show()
    }

    private fun actualizarFecha() {
        binding.dateInput.setText(Dates.format(selectedDate))
    }

    private fun guardar() {
        val concepto = if (esAhorro) {
            getString(
                if (categoria == Categoria.APORTE) R.string.savings_contribution
                else R.string.savings_withdrawal
            )
        } else {
            binding.conceptInput.text?.toString()?.trim().orEmpty()
        }
        if (concepto.isBlank() && !esAhorro) {
            binding.conceptLayout.error = getString(R.string.required_field)
            return
        }
        val monto = Money.parseInput(binding.amountInput.text?.toString().orEmpty())
        if (monto == null || monto <= 0) {
            binding.amountLayout.error = getString(R.string.invalid_amount)
            return
        }

        val subcategoria = binding.subcategoryInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val nota = binding.noteInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        val existente = movimientoExistente
        val movimiento = if (existente != null) {
            existente.copy(
                categoria = categoria,
                concepto = concepto,
                fecha = selectedDate,
                montoCentavos = monto,
                cantidad = existente.cantidad,
                unidad = existente.unidad,
                subcategoria = subcategoria,
                nota = nota
            )
        } else {
            Movimiento(
                cuentaId = cuentaId,
                categoria = categoria,
                concepto = concepto,
                fecha = selectedDate,
                montoCentavos = monto,
                cantidad = null,
                unidad = null,
                subcategoria = subcategoria,
                nota = nota
            )
        }

        val main = requireActivity() as MainActivity
        try {
            if (existente != null) {
                main.repositorio.actualizarMovimiento(movimiento)
            } else {
                main.repositorio.crearMovimiento(movimiento)
            }
            main.notifyDataChanged()
            dismiss()
        } catch (e: Exception) {
            binding.conceptLayout.error = getString(R.string.movement_save_error)
        }
    }

    private fun formatoMonto(centavos: Long): String {
        val df = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        return df.format(centavos / 100.0)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_CUENTA_ID = "cuenta_id"
        private const val ARG_CATEGORIA = "categoria"
        private const val ARG_MOVIMIENTO_ID = "movimiento_id"
        private const val ARG_SUBCATEGORIA = "subcategoria"

        fun newInstance(
            cuentaId: Long,
            categoria: Categoria,
            movimientoId: Long = 0L,
            subcategoria: String? = null
        ): MovementDialog {
            return MovementDialog().apply {
                arguments = Bundle().apply {
                    putLong(ARG_CUENTA_ID, cuentaId)
                    putString(ARG_CATEGORIA, categoria.name)
                    putLong(ARG_MOVIMIENTO_ID, movimientoId)
                    putString(ARG_SUBCATEGORIA, subcategoria)
                }
            }
        }
    }
}
