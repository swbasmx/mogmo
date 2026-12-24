package com.swbasmx.mogmo.sync

import android.content.Context
import com.swbasmx.mogmo.data.Repositorio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject

object SyncManager {
    private const val PREFS = "mogmo_sync_meta"
    private const val LAST_REVISION = "last_revision"
    private const val LAST_AT = "last_at"
    private const val LAST_ERROR = "last_error"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var requestJob: Job? = null

    fun isLoggedIn(context: Context): Boolean = SecureTokenStore.token(context) != null

    fun email(context: Context): String? = SecureTokenStore.email(context)

    fun lastSyncAt(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST_AT, 0)

    fun lastError(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST_ERROR, null)

    fun revision(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST_REVISION, 0)

    fun saveSession(context: Context, token: String, email: String) {
        SecureTokenStore.save(context, token, email)
    }

    fun logout(context: Context) {
        val app = context.applicationContext
        val token = SecureTokenStore.token(app)
        SecureTokenStore.clear(app)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        if (token != null) {
            scope.launch(Dispatchers.IO) { SyncClient.logout(token) }
        }
    }

    fun request(context: Context) {
        val app = context.applicationContext
        requestJob?.cancel()
        requestJob = scope.launch {
            delay(600)
            mutex.withLock { syncNowBlocking(app) }
        }
    }

    fun syncNow(context: Context, done: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        scope.launch {
            val ok = mutex.withLock { syncNowBlocking(app) }
            withContext(Dispatchers.Main) { done(ok) }
        }
    }

    private fun syncNowBlocking(context: Context): Boolean {
        val token = SecureTokenStore.token(context) ?: return false
        val repo = Repositorio(context)
        val payload = try {
            repo.exportSnapshot()
        } catch (e: Exception) {
            return fail(context, e.message ?: "snapshot_error")
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var base = prefs.getLong(LAST_REVISION, 0)

        if (base == 0L) {
            try {
                val latest = SyncClient.fetchLatest(token)
                val serverRevision = latest.optLong("revision", 0)
                val serverPayload = latest.optJSONObject("payload")
                if (serverRevision > 0 && serverPayload != null && repo.isDataEmpty()) {
                    if (!repo.importSnapshot(serverPayload)) {
                        // Never upload an empty snapshot after a failed restore.
                        return fail(context, "restore_failed")
                    }
                    prefs.edit()
                        .putLong(LAST_REVISION, serverRevision)
                        .putLong(LAST_AT, System.currentTimeMillis())
                        .remove(LAST_ERROR)
                        .apply()
                    return true
                }
                base = serverRevision
            } catch (_: Exception) {
                // Offline: keep the local data and try the upload below.
            }
        }

        if (repo.isDataEmpty() && base > 0) {
            // The restore was not possible; do not replace a server backup with empty data.
            return fail(context, "restore_required")
        }

        val result = SyncClient.sync(token, base, payload)
        return when (result) {
            is SyncResult.Ok -> {
                prefs.edit()
                    .putLong(LAST_REVISION, result.revision)
                    .putLong(LAST_AT, System.currentTimeMillis())
                    .remove(LAST_ERROR)
                    .apply()
                true
            }
            is SyncResult.Failure -> {
                if (result.status == 401 || result.status == 403) {
                    SecureTokenStore.clear(context)
                    prefs.edit().clear().apply()
                    fail(context, "session_expired")
                } else {
                    fail(context, result.message)
                }
            }
            is SyncResult.Conflict -> {
                // Do not overwrite the other device's snapshot. Merge support is next.
                fail(context, "sync_conflict")
            }
        }
    }

    private fun fail(context: Context, message: String): Boolean {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(LAST_ERROR, message.take(240))
            .apply()
        return false
    }
}
