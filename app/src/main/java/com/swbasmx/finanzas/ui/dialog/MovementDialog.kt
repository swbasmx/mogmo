package com.swbasmx.finanzas.ui.dialog

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.finanzas.MainActivity
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.databinding.DialogMovementBinding
import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.Movimiento
import com.swbasmx.finanzas.util.Dates
import com.swbasmx.finanzas.util.Money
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
        (dialog as? BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED

        val main = requireActivity() as MainActivity
        movimientoExistente = if (movimientoId > 0) {
            main.repositorio.obtenerMovimiento(movimientoId)
        } else null

        binding.title.text = if (movimientoExistente != null) {
            getString(R.string.edit_movement)
        } else {
            "${getString(R.string.new_movement)} · ${com.swbasmx.finanzas.util.Labels.categoria(categoria)}"
        }

        movimientoExistente?.let { m ->
            binding.conceptInput.setText(m.concepto)
            binding.amountInput.setText(formatoMonto(m.montoCentavos))
            binding.subcategoryInput.setText(m.subcategoria.orEmpty())
            binding.quantityInput.setText(m.cantidad?.let { Money.formatQuantity(it) }.orEmpty())
            binding.unitInput.setText(m.unidad.orEmpty())
            binding.noteInput.setText(m.nota.orEmpty())
            selectedDate = m.fecha
        }
        actualizarFecha()

        binding.dateInput.setOnClickListener { abrirFecha() }
        binding.dateLayout.setEndIconOnClickListener { abrirFecha() }

        binding.cancelButton.setOnClickListener { dismiss() }
        binding.saveButton.setOnClickListener { guardar() }

        binding.amountInput.doAfterTextChanged {
            binding.amountLayout.error = null
        }
        binding.conceptInput.doAfterTextChanged {
            binding.conceptLayout.error = null
        }
    }

    private fun abrirFecha() {
        val fecha = LocalDate.ofEpochDay(selectedDate)
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                selectedDate = LocalDate.of(year, month + 1, day).toEpochDay()
                actualizarFecha()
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
        val concepto = binding.conceptInput.text?.toString()?.trim().orEmpty()
        if (concepto.isBlank()) {
            binding.conceptLayout.error = getString(R.string.required_field)
            return
        }
        val monto = Money.parseInput(binding.amountInput.text?.toString().orEmpty())
        if (monto == null || monto <= 0) {
            binding.amountLayout.error = getString(R.string.invalid_amount)
            return
        }

        val cantidad = binding.quantityInput.text?.toString()
            ?.trim()
            ?.replace(',', '.')
            ?.takeIf { it.isNotEmpty() }
            ?.toDoubleOrNull()
        val unidad = binding.unitInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val subcategoria = binding.subcategoryInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val nota = binding.noteInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        val existente = movimientoExistente
        val movimiento = if (existente != null) {
            existente.copy(
                categoria = categoria,
                concepto = concepto,
                fecha = selectedDate,
                montoCentavos = monto,
                cantidad = cantidad,
                unidad = unidad,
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
                cantidad = cantidad,
                unidad = unidad,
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
            binding.conceptLayout.error = "No se pudo guardar el movimiento"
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

        fun newInstance(
            cuentaId: Long,
            categoria: Categoria,
            movimientoId: Long = 0L
        ): MovementDialog {
            return MovementDialog().apply {
                arguments = Bundle().apply {
                    putLong(ARG_CUENTA_ID, cuentaId)
                    putString(ARG_CATEGORIA, categoria.name)
                    putLong(ARG_MOVIMIENTO_ID, movimientoId)
                }
            }
        }
    }
}
