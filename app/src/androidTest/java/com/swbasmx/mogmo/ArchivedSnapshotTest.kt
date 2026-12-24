package com.swbasmx.mogmo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swbasmx.mogmo.data.Repositorio
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ArchivedSnapshotTest {
    @Test
    fun archivedAccountsAreIncludedInBackup() {
        val repo = Repositorio(InstrumentationRegistry.getInstrumentation().targetContext)
        val account = Cuenta(
            tipo = CuentaTipo.AHORRO,
            nombre = "snapshot-test-${UUID.randomUUID()}",
            icono = "savings"
        )
        val id = repo.crearCuenta(account)
        try {
            repo.actualizarCuenta(account.copy(id = id, archivada = true))
            assertTrue(repo.listarCuentas().none { it.id == id })
            val accounts = repo.exportSnapshot().getJSONArray("accounts")
            val archived = (0 until accounts.length()).map { accounts.getJSONObject(it) }
                .single { it.getLong("id") == id }
            assertEquals(true, archived.getBoolean("archivada"))
        } finally {
            repo.eliminarCuenta(id)
            repo.close()
        }
    }
}
