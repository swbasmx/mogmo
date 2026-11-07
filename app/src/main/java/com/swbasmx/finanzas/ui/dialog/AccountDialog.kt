package com.swbasmx.finanzas.ui.dialog

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.finanzas.MainActivity
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.databinding.DialogAccountBinding
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.model.Direccion
import com.swbasmx.finanzas.util.Iconos

class AccountDialog : BottomSheetDialogFragment() {

    private var _binding: DialogAccountBinding? = null
    private val binding get() = _binding!!
    private var selectedIcon: String = "wallet"
    private val iconViews = mutableMapOf<String, ImageView>()
    private var cuentaExistente: Cuenta? = null

    private val tipo: CuentaTipo
        get() = CuentaTipo.valueOf(requireArguments().getString(ARG_TIPO) ?: CuentaTipo.INVERSION.name)

    private val cuentaId: Long
        get() = requireArguments().getLong(ARG_CUENTA_ID, 0L)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (dialog as? BottomSheetDialog)?.behavior?.state =
            com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED

        val main = requireActivity() as MainActivity
        cuentaExistente = if (cuentaId > 0) main.repositorio.obtenerCuenta(cuentaId) else null

        binding.title.text = when {
            cuentaExistente != null -> getString(R.string.edit_account)
            tipo == CuentaTipo.DEUDA -> getString(R.string.new_debt)
            else -> getString(R.string.new_investment)
        }

        if (tipo == CuentaTipo.DEUDA) {
            binding.directionGroup.visibility = View.VISIBLE
            binding.useIncomes.visibility = View.GONE
            binding.useIncomesHint.visibility = View.GONE
        } else {
            binding.directionGroup.visibility = View.GONE
            binding.useIncomes.visibility = View.VISIBLE
            binding.useIncomesHint.visibility = View.VISIBLE
        }

        selectedIcon = cuentaExistente?.icono
            ?: if (tipo == CuentaTipo.DEUDA) "debt" else "money"

        binding.nameInput.setText(cuentaExistente?.nombre.orEmpty())
        binding.useIncomes.isChecked = cuentaExistente?.usarIngresos ?: false
        if (cuentaExistente?.direccion == Direccion.ME_DEBEN) {
            binding.directionTheyOwe.isChecked = true
        } else {
            binding.directionOwe.isChecked = true
        }

        construirIconos()

        binding.cancelButton.setOnClickListener { dismiss() }
        binding.saveButton.setOnClickListener { guardar() }
    }

    private fun construirIconos() {
        binding.iconContainer.removeAllViews()
        iconViews.clear()
        val size = dp(48)
        for (item in Iconos.todos) {
            val image = ImageView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = dp(8)
                }
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setImageResource(item.res)
                contentDescription = item.label
                tag = item.key
                setOnClickListener {
                    selectedIcon = item.key
                    actualizarIconos()
                }
            }
            iconViews[item.key] = image
            binding.iconContainer.addView(image)
        }
        actualizarIconos()
    }

    private fun actualizarIconos() {
        iconViews.forEach { (key, view) ->
            if (key == selectedIcon) {
                view.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_icon_circle)
                view.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.green_700)
                )
                view.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.white)
                )
            } else {
                view.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_icon_circle)
                view.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.green_100)
                )
                view.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.green_700)
                )
            }
        }
    }

    private fun guardar() {
        val nombre = binding.nameInput.text?.toString()?.trim().orEmpty()
        if (nombre.isBlank()) {
            binding.nameLayout.error = getString(R.string.required_field)
            return
        }
        binding.nameLayout.error = null

        val main = requireActivity() as MainActivity
        if (main.repositorio.existeNombre(nombre, cuentaId)) {
            binding.nameLayout.error = "Ya existe una cuenta con ese nombre"
            return
        }

        val existente = cuentaExistente
        val cuenta = if (existente != null) {
            existente.copy(
                nombre = nombre,
                icono = selectedIcon,
                direccion = if (tipo == CuentaTipo.DEUDA) {
                    if (binding.directionTheyOwe.isChecked) Direccion.ME_DEBEN else Direccion.DEBO
                } else null,
                usarIngresos = tipo == CuentaTipo.INVERSION && binding.useIncomes.isChecked
            )
        } else {
            Cuenta(
                tipo = tipo,
                nombre = nombre,
                icono = selectedIcon,
                direccion = if (tipo == CuentaTipo.DEUDA) {
                    if (binding.directionTheyOwe.isChecked) Direccion.ME_DEBEN else Direccion.DEBO
                } else null,
                usarIngresos = tipo == CuentaTipo.INVERSION && binding.useIncomes.isChecked
            )
        }

        try {
            if (existente != null) {
                main.repositorio.actualizarCuenta(cuenta)
            } else {
                main.repositorio.crearCuenta(cuenta)
            }
            main.notifyDataChanged()
            dismiss()
        } catch (e: Exception) {
            binding.nameLayout.error = "No se pudo guardar la cuenta"
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TIPO = "tipo"
        private const val ARG_CUENTA_ID = "cuenta_id"

        fun newInstance(tipo: CuentaTipo, cuentaId: Long = 0L): AccountDialog {
            return AccountDialog().apply {
                arguments = Bundle().apply {
                    putString(ARG_TIPO, tipo.name)
                    putLong(ARG_CUENTA_ID, cuentaId)
                }
            }
        }
    }
}
