package com.swbasmx.finanzas.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.swbasmx.finanzas.MainActivity
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.databinding.DialogAccountTypeBinding
import com.swbasmx.finanzas.databinding.FragmentHomeBinding
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.ui.dialog.AccountDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: HomeAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = requireActivity() as MainActivity

        adapter = HomeAdapter(
            onAccountClick = { main.openAccount(it) },
            onAccountMenu = { cuenta, anchor -> mostrarMenuCuenta(cuenta, anchor) }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        binding.toolbar.inflateMenu(R.menu.menu_home)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_import -> {
                    main.showImportDialog()
                    true
                }

                R.id.action_about -> {
                    mostrarAcercaDe()
                    true
                }

                else -> false
            }
        }

        binding.fab.setOnClickListener { mostrarTipoCuenta() }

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
                val cuentas = main.repositorio.listarCuentas()
                val totales = main.repositorio.totalesGlobales()
                val resumenes = cuentas.map { it to main.repositorio.resumen(it.id) }
                totales to resumenes
            }
            val items = mutableListOf<HomeItem>()
            items.add(HomeItem.Header(data.first))
            if (data.second.isEmpty()) {
                items.add(HomeItem.Empty(getString(R.string.no_accounts)))
            } else {
                data.second.forEach { (cuenta, resumen) ->
                    items.add(HomeItem.Account(cuenta, resumen))
                }
            }
            adapter.submit(items)
        }
    }

    private fun mostrarTipoCuenta() {
        val dialog = BottomSheetDialog(requireContext())
        val sheet = DialogAccountTypeBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)
        sheet.debtOption.setOnClickListener {
            dialog.dismiss()
            AccountDialog.newInstance(CuentaTipo.DEUDA)
                .show(parentFragmentManager, "cuenta_deuda")
        }
        sheet.investmentOption.setOnClickListener {
            dialog.dismiss()
            AccountDialog.newInstance(CuentaTipo.INVERSION)
                .show(parentFragmentManager, "cuenta_inversion")
        }
        dialog.show()
    }

    private fun mostrarMenuCuenta(cuenta: Cuenta, anchor: View) {
        val main = requireActivity() as MainActivity
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.edit_account))
        popup.menu.add(0, 2, 1, getString(R.string.export_excel))
        popup.menu.add(0, 3, 2, getString(R.string.delete_account))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    AccountDialog.newInstance(cuenta.tipo, cuenta.id)
                        .show(parentFragmentManager, "cuenta_editar")
                    true
                }

                2 -> {
                    main.exportAccount(cuenta)
                    true
                }

                3 -> {
                    confirmarEliminar(cuenta)
                    true
                }

                else -> false
            }
        }
        popup.show()
    }

    private fun confirmarEliminar(cuenta: Cuenta) {
        val main = requireActivity() as MainActivity
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_account)
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { main.repositorio.eliminarCuenta(cuenta.id) }
                    Toast.makeText(requireContext(), R.string.account_deleted, Toast.LENGTH_SHORT).show()
                    cargar()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun mostrarAcercaDe() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.about)
            .setMessage(R.string.about_text)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
