package com.example

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.telephony.TelephonyManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MobileDataActionOutcome(
    val isSuccess: Boolean,
    val isEnabledAfter: Boolean?,
    val errorMessage: String?,
    val log: String,
)

/**
 * Single shared implementation for toggling mobile data via Shizuku + ShellService.
 * Used identically by the phone toggle button, Android Auto button, tile refresh trigger,
 * and the "Tester les données" diagnostic card.
 *
 * Uses ONLY TelephonyManager.isDataEnabled as the real state (never reads or writes "mobile_data").
 */
object MobileDataDiagnostic {

    private const val SERVICE_CONNECT_TIMEOUT_MS = 10_000L
    const val POST_ACTION_WAIT_MS = 3_000L
    private const val SERVICE_PROCESS_SUFFIX = "shizuku_diag"

    private val actionMutex = Mutex()

    @SuppressLint("MissingPermission")
    fun readTelephonyDataEnabled(context: Context): Boolean? = try {
        context.applicationContext.getSystemService(TelephonyManager::class.java)?.isDataEnabled
    } catch (_: Throwable) {
        null
    }

    suspend fun run(
        context: Context,
        onProgress: ((String) -> Unit)? = null,
    ): String = toggleAndLog(context, onProgress).log

    suspend fun toggleAndLog(
        context: Context,
        onProgress: ((String) -> Unit)? = null,
    ): MobileDataActionOutcome = actionMutex.withLock {
        val appContext = context.applicationContext
        val sb = StringBuilder()
        val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

        fun emit() {
            onProgress?.invoke(sb.toString().trimEnd())
        }

        fun log(line: String) {
            sb.appendLine("[${timeFmt.format(Date())}] $line")
            emit()
        }

        fun logError(label: String, t: Throwable) {
            log("$label : EXCEPTION ${t::class.java.name}: ${t.message}")
            sb.appendLine(t.stackTraceToString().trimEnd())
            emit()
        }

        fun fail(message: String): MobileDataActionOutcome {
            log("ÉCHEC : $message")
            return MobileDataActionOutcome(
                isSuccess = false,
                isEnabledAfter = null,
                errorMessage = message,
                log = sb.toString().trimEnd(),
            )
        }

        log("=== Action données mobiles (v${BuildConfig.VERSION_NAME} / ${BuildConfig.VERSION_CODE}) ===")

        // 1. Shizuku status calls
        log("--- 1. État Shizuku ---")
        val pingOk = try {
            val v = Shizuku.pingBinder()
            log("Shizuku.pingBinder() = $v")
            v
        } catch (t: Throwable) {
            logError("Shizuku.pingBinder()", t)
            return@withLock fail("Shizuku.pingBinder() erreur: ${t.message ?: t::class.java.simpleName}")
        }

        if (!pingOk) {
            return@withLock fail("Shizuku non démarré.")
        }

        val hasPermission = try {
            val perm = Shizuku.checkSelfPermission()
            val granted = perm == PackageManager.PERMISSION_GRANTED
            log("Shizuku.checkSelfPermission() = $perm (${if (granted) "PERMISSION_GRANTED" else "DENIED"})")
            granted
        } catch (t: Throwable) {
            logError("Shizuku.checkSelfPermission()", t)
            return@withLock fail("Shizuku.checkSelfPermission() erreur: ${t.message ?: t::class.java.simpleName}")
        }

        try {
            log("Shizuku.getUid() = ${Shizuku.getUid()}")
        } catch (t: Throwable) {
            logError("Shizuku.getUid()", t)
        }

        try {
            log("Shizuku.getVersion() = ${Shizuku.getVersion()}")
        } catch (t: Throwable) {
            logError("Shizuku.getVersion()", t)
        }

        if (!hasPermission) {
            return@withLock fail("Shizuku non autorisé.")
        }

        // Read before snapshot strictly from TelephonyManager.isDataEnabled
        log("--- 4a. État AVANT ---")
        val beforeEnabled = readIsDataEnabledVerbose(appContext, ::log, ::logError)
        log("AVANT TelephonyManager.isDataEnabled = ${beforeEnabled?.toString() ?: "<illisible>"}")

        if (beforeEnabled == null) {
            return@withLock fail("Impossible de lire TelephonyManager.isDataEnabled avant l'action.")
        }

        val targetEnabled = !beforeEnabled
        val command = if (targetEnabled) {
            ShellService.CMD_DATA_ENABLE
        } else {
            ShellService.CMD_DATA_DISABLE
        }

        log("--- 3a. Préparation commande ---")
        log("État lu avant (isDataEnabled) = $beforeEnabled")
        log("Commande à envoyer = \"$command\"")

        // 2. bindUserService
        log("--- 2. bindUserService ---")
        val args = Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix(SERVICE_PROCESS_SUFFIX)
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val deferred = CompletableDeferred<Result<IShell>>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val binderAlive = try {
                    binder?.isBinderAlive
                } catch (t: Throwable) {
                    logError("binder.isBinderAlive", t)
                    null
                }
                val binderPing = try {
                    binder?.pingBinder()
                } catch (t: Throwable) {
                    logError("binder.pingBinder()", t)
                    null
                }
                log("onServiceConnected reçu : component=$name, binderNull=${binder == null}, isBinderAlive=$binderAlive, pingBinder=$binderPing")
                if (binder == null || binderPing != true) {
                    deferred.complete(
                        Result.failure(
                            IllegalStateException("Binder invalide dans onServiceConnected (null=${binder == null}, ping=$binderPing)")
                        )
                    )
                    return
                }
                try {
                    val shell = IShell.Stub.asInterface(binder)
                    deferred.complete(Result.success(shell))
                } catch (t: Throwable) {
                    logError("IShell.Stub.asInterface", t)
                    deferred.complete(Result.failure(t))
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                log("onServiceDisconnected reçu : component=$name")
                if (!deferred.isCompleted) {
                    deferred.complete(
                        Result.failure(IllegalStateException("Service déconnecté avant exécution ($name)"))
                    )
                }
            }
        }

        try {
            log("Appel de Shizuku.bindUserService(${ShellService::class.java.name}, suffix=$SERVICE_PROCESS_SUFFIX, version=${BuildConfig.VERSION_CODE})...")
            Shizuku.bindUserService(args, connection)
            log("Shizuku.bindUserService appelé sans exception. Attente de onServiceConnected (${SERVICE_CONNECT_TIMEOUT_MS} ms max)...")
        } catch (t: Throwable) {
            logError("Shizuku.bindUserService", t)
            return@withLock fail("bindUserService a échoué: ${t.message ?: t::class.java.simpleName}")
        }

        val bindResult = withTimeoutOrNull(SERVICE_CONNECT_TIMEOUT_MS) {
            deferred.await()
        }

        val shell = when {
            bindResult == null -> {
                safeUnbind(args, connection, ::logError)
                return@withLock fail("Délai dépassé (${SERVICE_CONNECT_TIMEOUT_MS} ms sans onServiceConnected).")
            }
            bindResult.isSuccess -> bindResult.getOrThrow()
            else -> {
                val err = bindResult.exceptionOrNull()
                if (err != null) logError("Attente onServiceConnected", err)
                safeUnbind(args, connection, ::logError)
                return@withLock fail(err?.message ?: "Échec de connexion au service Shizuku.")
            }
        }

        // 3. Execute command via ShellService
        log("--- 3b. Exécution ShellService ---")
        val commandError: String? = try {
            log("Appel de shell.run(\"$command\")...")
            val rawResponse = withContext(Dispatchers.IO) {
                shell.run(command)
            }
            log("Réponse brute ShellService = \"${rawResponse ?: "<null>"}\"")
            log("Analyse : ${describeShellResponse(rawResponse)}")
            if (rawResponse == ShellService.OK_RESULT) {
                null
            } else {
                describeShellResponse(rawResponse)
            }
        } catch (t: Throwable) {
            logError("shell.run(\"$command\")", t)
            t.message ?: t::class.java.simpleName
        } finally {
            safeUnbind(args, connection, ::logError)
        }

        if (commandError != null) {
            return@withLock fail(commandError)
        }

        // 4. Wait 3 seconds and re-read ONLY TelephonyManager.isDataEnabled
        log("--- 4b. Attente de 3 secondes puis relecture ---")
        delay(POST_ACTION_WAIT_MS)
        val afterEnabled = readIsDataEnabledVerbose(appContext, ::log, ::logError)
        log("APRÈS (3s) TelephonyManager.isDataEnabled = ${afterEnabled?.toString() ?: "<illisible>"}")
        log("Résultat inversion : avant=$beforeEnabled, cible=$targetEnabled, après=${afterEnabled?.toString() ?: "inconnu"}")

        // Refresh phone, Android Auto, and Quick Settings tile
        ConnectivityController.notifyMobileDataRefresh()
        LocationController.requestTileUpdate(appContext)
        log("=== Fin ===")

        return@withLock if (afterEnabled != null) {
            MobileDataActionOutcome(
                isSuccess = true,
                isEnabledAfter = afterEnabled,
                errorMessage = null,
                log = sb.toString().trimEnd(),
            )
        } else {
            MobileDataActionOutcome(
                isSuccess = false,
                isEnabledAfter = null,
                errorMessage = "Impossible de relire TelephonyManager.isDataEnabled après 3 s.",
                log = sb.toString().trimEnd(),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun readIsDataEnabledVerbose(
        context: Context,
        log: (String) -> Unit,
        logError: (String, Throwable) -> Unit,
    ): Boolean? = try {
        val tm = context.getSystemService(TelephonyManager::class.java)
        if (tm == null) {
            log("TelephonyManager est null")
            null
        } else {
            tm.isDataEnabled
        }
    } catch (t: Throwable) {
        logError("TelephonyManager.isDataEnabled", t)
        null
    }

    private fun safeUnbind(
        args: Shizuku.UserServiceArgs,
        connection: ServiceConnection,
        logError: (String, Throwable) -> Unit,
    ) {
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (t: Throwable) {
            logError("Shizuku.unbindUserService", t)
        }
    }

    internal fun describeShellResponse(rawResponse: String?): String {
        if (rawResponse == null) return "code de sortie inconnu, réponse null"
        if (rawResponse == ShellService.OK_RESULT) {
            return "code de sortie = 0, sortie texte = (vide)"
        }
        if (rawResponse.startsWith(ShellService.ERR_PREFIX)) {
            val payload = rawResponse.removePrefix(ShellService.ERR_PREFIX)
            val sep = payload.indexOf(':')
            return if (sep >= 0) {
                val code = payload.substring(0, sep)
                val text = payload.substring(sep + 1)
                "code de sortie = $code, sortie texte = \"$text\""
            } else {
                "erreur brute = \"$payload\""
            }
        }
        return "réponse non formatée = \"$rawResponse\""
    }
}
