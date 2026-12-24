package com.swbasmx.mogmo.ui.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.databinding.DialogSyncBinding
import com.swbasmx.mogmo.sync.SyncClient
import com.swbasmx.mogmo.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SyncDialogFragment : BottomSheetDialogFragment() {

    private var _binding: DialogSyncBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSyncBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        binding.emailInput.setText(SyncManager.email(context).orEmpty())
        binding.requestButton.setOnClickListener { requestCode() }
        binding.verifyButton.setOnClickListener { verifyCode() }
        binding.syncButton.setOnClickListener { syncNow() }
        binding.logoutButton.setOnClickListener {
            SyncManager.logout(context)
            renderLoggedOut()
        }
        render()
    }

    private fun render() {
        val b = _binding ?: return
        val context = requireContext()
        val email = SyncManager.email(context)
        val logged = email != null && SyncManager.isLoggedIn(context)
        b.emailLayout.visibility = if (logged) View.GONE else View.VISIBLE
        b.requestButton.visibility = if (logged) View.GONE else View.VISIBLE
        b.codeLayout.visibility = View.GONE
        b.verifyButton.visibility = View.GONE
        b.syncButton.visibility = if (logged) View.VISIBLE else View.GONE
        b.logoutButton.visibility = if (logged) View.VISIBLE else View.GONE
        b.statusText.visibility = if (logged) View.VISIBLE else View.GONE
        if (logged) {
            val last = SyncManager.lastSyncAt(context)
            val text = if (last > 0) {
                getString(
                    com.swbasmx.mogmo.R.string.sync_last,
                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(last))
                )
            } else {
                getString(com.swbasmx.mogmo.R.string.sync_never)
            }
            b.statusText.text = text
        }
    }

    private fun renderLoggedOut() {
        binding.emailLayout.visibility = View.VISIBLE
        binding.requestButton.visibility = View.VISIBLE
        binding.codeLayout.visibility = View.GONE
        binding.verifyButton.visibility = View.GONE
        binding.syncButton.visibility = View.GONE
        binding.logoutButton.visibility = View.GONE
        binding.statusText.visibility = View.GONE
        binding.codeInput.setText("")
        binding.emailInput.requestFocus()
    }

    private fun requestCode() {
        val email = binding.emailInput.text?.toString()?.trim().orEmpty()
        if (!email.contains("@") || !email.contains(".")) {
            binding.emailLayout.error = getString(com.swbasmx.mogmo.R.string.sync_invalid_email)
            return
        }
        binding.emailLayout.error = null
        binding.requestButton.isEnabled = false
        binding.statusText.visibility = View.VISIBLE
        binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_working)
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SyncClient.requestCode(email) }
            }
            binding.requestButton.isEnabled = true
            result.onSuccess { json ->
                binding.codeLayout.visibility = View.VISIBLE
                binding.verifyButton.visibility = View.VISIBLE
                binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_code_sent)
                val dev = json.optString("devCode").ifBlank { null }
                if (dev != null) {
                    binding.codeInput.setText(dev)
                    binding.statusText.text = getString(
                        com.swbasmx.mogmo.R.string.sync_dev_code,
                        dev
                    )
                }
            }.onFailure {
                binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_error)
            }
        }
    }

    private fun verifyCode() {
        val email = binding.emailInput.text?.toString()?.trim().orEmpty()
        val code = binding.codeInput.text?.toString()?.trim().orEmpty()
        if (code.length != 6) {
            binding.codeLayout.error = getString(com.swbasmx.mogmo.R.string.sync_invalid_code)
            return
        }
        binding.codeLayout.error = null
        binding.verifyButton.isEnabled = false
        binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_working)
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SyncClient.verify(email, code) }
            }
            binding.verifyButton.isEnabled = true
            result.onSuccess { json ->
                val token = json.optString("token")
                if (token.isBlank()) {
                    binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_error)
                    return@onSuccess
                }
                SyncManager.saveSession(requireContext(), token, email)
                binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_saved)
                SyncManager.syncNow(requireContext()) { ok ->
                    if (!isAdded || _binding == null) return@syncNow
                    binding.statusText.text = getString(
                        if (ok) com.swbasmx.mogmo.R.string.sync_success
                        else com.swbasmx.mogmo.R.string.sync_error
                    )
                    if (ok) {
                        (activity as? MainActivity)?.dataChanged?.tryEmit(Unit)
                    } else if (!SyncManager.isLoggedIn(requireContext())) {
                        renderLoggedOut()
                    }
                }
                render()
            }.onFailure {
                binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_error)
            }
        }
    }

    private fun syncNow() {
        binding.syncButton.isEnabled = false
        binding.statusText.text = getString(com.swbasmx.mogmo.R.string.sync_working)
        SyncManager.syncNow(requireContext()) { ok ->
            if (!isAdded || _binding == null) return@syncNow
            binding.syncButton.isEnabled = true
            binding.statusText.text = getString(
                if (ok) com.swbasmx.mogmo.R.string.sync_success
                else com.swbasmx.mogmo.R.string.sync_error
            )
        }
    }

    override fun onDismiss(dialog: android.content.DialogInterface) {
        parentFragmentManager.setFragmentResult("sync_changed", Bundle())
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
