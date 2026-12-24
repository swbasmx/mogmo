package com.swbasmx.mogmo.ui.dialog

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.net.Uri
import androidx.core.content.FileProvider
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.databinding.DialogAccountBinding
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Direccion
import com.swbasmx.mogmo.util.AccountAvatar
import com.swbasmx.mogmo.util.AccountImageStore
import com.swbasmx.mogmo.util.CurrencySettings
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Iconos
import com.swbasmx.mogmo.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale

class AccountDialog : BottomSheetDialogFragment() {

    private var _binding: DialogAccountBinding? = null
    private val binding get() = _binding!!
    private var selectedIcon: String = "wallet"
    private val iconViews = mutableMapOf<String, ImageView>()
    private var cuentaExistente: Cuenta? = null
    private var selectedImagePath: String? = null
    private var selectedGoalDate: Long? = null
    private var cameraUri: Uri? = null
    private var newImagePending: String? = null
    private var saved = false
    private var imageMode = false

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) copyImageFrom(uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { copyImageFrom(it) }
    }

    private fun copyImageFrom(uri: Uri) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                AccountImageStore.copyToInternal(appContext, uri)
            }
            if (_binding == null) {
                AccountImageStore.delete(path)
                return@launch
            }
            if (path == null) {
                binding.imageError.text = getString(R.string.image_error)
                binding.imageError.visibility = View.VISIBLE
                return@launch
            }
            cameraUri?.let { uri ->
                val file = File(uri.path.orEmpty())
                if (file.parentFile?.name == "camera") file.delete()
            }
            if (newImagePending != null && newImagePending != path) {
                AccountImageStore.delete(newImagePending)
            }
            newImagePending = path
            selectedImagePath = path
            imageMode = true
            binding.avatarModeGroup.check(R.id.btnModeImage)
            actualizarModoImagen()
        }
    }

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
        cuentaExistente = if (cuentaId > 0) main.repositorio.obtenerCuenta(cuentaId) else null

        val isGoal = tipo == CuentaTipo.AHORRO
        binding.title.text = when {
            cuentaExistente != null && isGoal -> getString(R.string.edit_savings_goal)
            cuentaExistente != null -> getString(R.string.edit_account)
            isGoal -> getString(R.string.new_savings_goal)
            tipo == CuentaTipo.DEUDA -> getString(R.string.new_debt)
            else -> getString(R.string.new_investment)
        }

        binding.goalAmountLayout.visibility = if (isGoal) View.VISIBLE else View.GONE
        binding.goalDateLayout.visibility = if (isGoal) View.VISIBLE else View.GONE
        binding.goalDateClear.visibility = View.GONE

        if (tipo == CuentaTipo.DEUDA) {
            binding.directionGroup.visibility = View.VISIBLE
            binding.useIncomes.visibility = View.GONE
            binding.useIncomesHint.visibility = View.GONE
        } else if (tipo == CuentaTipo.INVERSION) {
            binding.directionGroup.visibility = View.GONE
            binding.useIncomes.visibility = View.VISIBLE
            binding.useIncomesHint.visibility = View.VISIBLE
        } else {
            binding.directionGroup.visibility = View.GONE
            binding.useIncomes.visibility = View.GONE
            binding.useIncomesHint.visibility = View.GONE
        }

        selectedIcon = cuentaExistente?.icono
            ?: when (tipo) {
                CuentaTipo.DEUDA -> "debt"
                CuentaTipo.AHORRO -> "savings"
                else -> "money"
            }

        selectedImagePath = cuentaExistente?.imagen?.takeIf { java.io.File(it).exists() }
        imageMode = selectedImagePath != null

        binding.nameInput.setText(cuentaExistente?.nombre.orEmpty())
        selectedGoalDate = cuentaExistente?.fechaMeta
        binding.goalAmountLayout.prefixText = CurrencySettings.current.simbolo.trim() + " "
        binding.goalAmountInput.setText(
            cuentaExistente?.metaCentavos?.takeIf { it > 0 }?.let { formatoMonto(it) }.orEmpty()
        )
        actualizarFechaMeta()
        binding.useIncomes.isChecked = cuentaExistente?.usarIngresos ?: false
        if (cuentaExistente?.direccion == Direccion.ME_DEBEN) {
            binding.directionTheyOwe.isChecked = true
        } else {
            binding.directionOwe.isChecked = true
        }

        construirIconos()
        styleAvatarToggle()
        binding.avatarModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            imageMode = checkedId == R.id.btnModeImage
            actualizarModoImagen()
        }
        binding.avatarModeGroup.check(if (imageMode) R.id.btnModeImage else R.id.btnModeIcon)
        binding.pickImage.setOnClickListener { pickImage.launch("image/*") }
        binding.takePhoto.setOnClickListener { launchCamera() }
        binding.removeImage.setOnClickListener {
            AccountImageStore.delete(newImagePending)
            newImagePending = null
            selectedImagePath = null
            imageMode = false
            binding.avatarModeGroup.check(R.id.btnModeIcon)
            actualizarModoImagen()
        }
        actualizarModoImagen()

        binding.goalDateInput.setOnClickListener { abrirFechaMeta() }
        binding.goalDateLayout.setEndIconOnClickListener { abrirFechaMeta() }
        binding.goalDateClear.setOnClickListener {
            selectedGoalDate = null
            actualizarFechaMeta()
        }
        binding.goalAmountInput.doAfterTextChanged {
            binding.goalAmountLayout.error = null
        }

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
                    MaterialColors.getColor(view, MaterialR.attr.colorPrimary)
                )
                view.imageTintList = ColorStateList.valueOf(
                    MaterialColors.getColor(view, MaterialR.attr.colorOnPrimary)
                )
            } else {
                view.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_icon_circle)
                view.backgroundTintList = ColorStateList.valueOf(
                    MaterialColors.getColor(view, MaterialR.attr.colorPrimaryContainer)
                )
                view.imageTintList = ColorStateList.valueOf(
                    MaterialColors.getColor(view, MaterialR.attr.colorPrimary)
                )
            }
        }
    }

    private fun styleAvatarToggle() {
        val icon = binding.btnModeIcon
        val image = binding.btnModeImage
        val accent = MaterialColors.getColor(icon, MaterialR.attr.colorPrimary)
        val onAccent = MaterialColors.getColor(icon, MaterialR.attr.colorOnPrimary)
        val container = MaterialColors.getColor(icon, MaterialR.attr.colorPrimaryContainer)
        val onContainer = MaterialColors.getColor(icon, MaterialR.attr.colorOnPrimaryContainer)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val background = ColorStateList(states, intArrayOf(accent, container))
        val foreground = ColorStateList(states, intArrayOf(onAccent, onContainer))
        listOf(icon, image).forEach { button ->
            button.backgroundTintList = background
            button.setTextColor(foreground)
            button.strokeWidth = 0
        }
    }

    private fun actualizarModoImagen() {
        binding.iconSection.visibility = if (imageMode) View.GONE else View.VISIBLE
        binding.imageSection.visibility = if (imageMode) View.VISIBLE else View.GONE
        AccountAvatar.preview(binding.imagePreview, selectedImagePath)
        binding.imageError.visibility = View.GONE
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
            binding.nameLayout.error = getString(R.string.account_name_exists)
            return
        }

        val esMeta = tipo == CuentaTipo.AHORRO
        val metaCentavos = if (esMeta) {
            Money.parseInput(binding.goalAmountInput.text?.toString().orEmpty())
                ?.takeIf { it > 0 }
                ?: run {
                    binding.goalAmountLayout.error = getString(R.string.invalid_target)
                    return
                }
        } else 0L

        val imagen = if (imageMode) selectedImagePath else null
        if (imageMode && imagen == null) {
            binding.imageError.text = getString(R.string.image_required)
            binding.imageError.visibility = View.VISIBLE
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
                imagen = imagen,
                metaCentavos = metaCentavos,
                fechaMeta = if (esMeta) selectedGoalDate else null,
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
                imagen = imagen,
                metaCentavos = metaCentavos,
                fechaMeta = if (esMeta) selectedGoalDate else null,
                usarIngresos = tipo == CuentaTipo.INVERSION && binding.useIncomes.isChecked
            )
        }

        try {
            if (existente != null) {
                main.repositorio.actualizarCuenta(cuenta)
            } else {
                main.repositorio.crearCuenta(cuenta)
            }
            saved = true
            if (existente?.imagen != null && existente.imagen != imagen) {
                AccountImageStore.delete(existente.imagen)
            }
            if (newImagePending != null && newImagePending != imagen) {
                AccountImageStore.delete(newImagePending)
            }
            newImagePending = null
            main.notifyDataChanged()
            dismiss()
        } catch (e: Exception) {
            binding.nameLayout.error = getString(R.string.account_save_error)
        }
    }

    private fun launchCamera() {
        try {
            val dir = File(requireContext().cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "account_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                file
            )
            cameraUri = uri
            takePhoto.launch(uri)
        } catch (_: ActivityNotFoundException) {
            binding.imageError.text = getString(R.string.image_error)
            binding.imageError.visibility = View.VISIBLE
        }
    }

    private fun abrirFechaMeta() {
        val fecha = LocalDate.ofEpochDay(selectedGoalDate ?: Dates.today())
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                selectedGoalDate = LocalDate.of(year, month + 1, day).toEpochDay()
                actualizarFechaMeta()
            },
            fecha.year,
            fecha.monthValue - 1,
            fecha.dayOfMonth
        ).show()
    }

    private fun actualizarFechaMeta() {
        val fecha = selectedGoalDate
        binding.goalDateInput.setText(fecha?.let { Dates.format(it) }.orEmpty())
        binding.goalDateClear.visibility = if (fecha != null) View.VISIBLE else View.GONE
    }

    private fun formatoMonto(centavos: Long): String {
        val df = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        return df.format(centavos / 100.0)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (!saved) {
            AccountImageStore.delete(newImagePending)
        }
    }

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
