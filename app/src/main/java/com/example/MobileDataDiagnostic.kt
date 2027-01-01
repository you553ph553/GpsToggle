package com.example

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.provider.Settings
import android.telephony.TelephonyManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs a full step-by-step diagnostic of Shizuku + ShellService mobile data toggling.
 * Captures Shizuku state, bindUserService lifecycle, before/after settings (3s delay),
 * raw ShellService response, and full stack traces for any exception.
 */
object MobileDataDiagnostic {

    private const val GLOBAL_MOBILE_DATA_KEY = "mobile_data"
    private const val SERVICE_CONNECT_TIMEOUT_MS = 10_000L
    private const val POST_ACTION_WAIT_MS = 3_000L
    private const val DIAG_PROCESS_SUFFIX = "shizuku_diag"

    private data class DataSnapshot(
        val globalMobileData: String,
        val telephonyIsDataEnabled: String,
        val resolvedEnabled: Boolean?,
    )

    suspend fun run(
        context: Context,
        onProgress: (String) -> Unit,
    ): String {
        val appContext = context.applicationContext
        val sb = StringBuilder()
        val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

        fun log(line: String) {
            sb.appendLine("[${timeFmt.format(Date())}] $line")
            onProgress(sb.toString().trimEnd())
        }

        fun logError(label: String, t: Throwable) {
            log("$label : EXCEPTION ${t::class.java.name}: ${t.message}")
            sb.appendLine(t.stackTraceToString().trimEnd())
            onProgress(sb.toString().trimEnd())
        }

        log("=== Diagnostic données mobiles (v${BuildConfig.VERSION_NAME} / ${BuildConfig.VERSION_CODE}) ===")

        // 1. Shizuku status calls
        log("--- 1. État Shizuku ---")
        val pingOk = try {
            val v = Shizuku.pingBinder()
            log("Shizuku.pingBinder() = $v")
            v
        } catch (t: Throwable) {
            logError("Shizuku.pingBinder()", t)
            false
        }

        if (pingOk) {
            try {
                val perm = Shizuku.checkSelfPermission()
                val permLabel = if (perm == PackageManager.PERMISSION_GRANTED) "PERMISSION_GRANTED" else "DENIED"
                log("Shizuku.checkSelfPermission() = $perm ($permLabel)")
            } catch (t: Throwable) {
                logError("Shizuku.checkSelfPermission()", t)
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
        } else {
            log("pingBinder() = false : checkSelfPermission(), getUid(), getVersion() ignorés pour éviter un crash binder.")
        }

        // Read before snapshot
        log("--- 4a. État AVANT ---")
        val before = readSnapshot(appContext, ::log, ::logError)
        log("AVANT Settings.Global \"mobile_data\" = ${before.globalMobileData}")
        log("AVANT TelephonyManager.isDataEnabled = ${before.telephonyIsDataEnabled}")

        val currentEnabled = before.resolvedEnabled
        if (currentEnabled == null) {
            log("Impossible de déterminer l'état actuel des données mobiles (ni mobile_data ni isDataEnabled lisibles). Commande choisie par défaut : svc data enable")
        }
        val targetEnabled = !(currentEnabled ?: false)
        val command = if (targetEnabled) {
            ShellService.CMD_DATA_ENABLE
        } else {
            ShellService.CMD_DATA_DISABLE
        }

        log("--- 3a. Préparation commande ---")
        log("État lu avant (resolvedEnabled) = ${currentEnabled?.toString() ?: "inconnu"}")
        log("Commande à envoyer = \"$command\"")

        // 2. bindUserService
        log("--- 2. bindUserService ---")
        if (!pingOk) {
            log("bindUserService annulé : Shizuku.pingBinder() = false")
            return sb.toString().trimEnd()
        }

        val args = Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix(DIAG_PROCESS_SUFFIX)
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
            log("Appel de Shizuku.bindUserService(${ShellService::class.java.name}, suffix=$DIAG_PROCESS_SUFFIX, version=${BuildConfig.VERSION_CODE})...")
            Shizuku.bindUserService(args, connection)
            log("Shizuku.bindUserService appelé sans exception. Attente de onServiceConnected (${SERVICE_CONNECT_TIMEOUT_MS} ms max)...")
        } catch (t: Throwable) {
            logError("Shizuku.bindUserService", t)
            return sb.toString().trimEnd()
        }

        val bindResult = withTimeoutOrNull(SERVICE_CONNECT_TIMEOUT_MS) {
            deferred.await()
        }

        val shell = when {
            bindResult == null -> {
                log("bindUserService : DÉLAI DÉPASSÉ (${SERVICE_CONNECT_TIMEOUT_MS} ms sans onServiceConnected)")
                safeUnbind(args, connection, ::logError)
                return sb.toString().trimEnd()
            }
            bindResult.isSuccess -> bindResult.getOrThrow()
            else -> {
                bindResult.exceptionOrNull()?.let { logError("Attente onServiceConnected", it) }
                safeUnbind(args, connection, ::logError)
                return sb.toString().trimEnd()
            }
        }

        // 3. Execute command via ShellService
        log("--- 3b. Exécution ShellService ---")
        try {
            log("Appel de shell.run(\"$command\")...")
            val rawResponse = withContext(Dispatchers.IO) {
                shell.run(command)
            }
            log("Réponse brute ShellService = \"${rawResponse ?: "<null>"}\"")
            log("Analyse : ${describeShellResponse(rawResponse)}")
        } catch (t: Throwable) {
            logError("shell.run(\"$command\")", t)
        } finally {
            safeUnbind(args, connection, ::logError)
        }

        // 4. Wait 3 seconds and re-read
        log("--- 4b. Attente de 3 secondes puis relecture ---")
        delay(POST_ACTION_WAIT_MS)
        val after = readSnapshot(appContext, ::log, ::logError)
        log("APRÈS (3s) Settings.Global \"mobile_data\" = ${after.globalMobileData}")
        log("APRÈS (3s) TelephonyManager.isDataEnabled = ${after.telephonyIsDataEnabled}")
        log(
            "Résultat inversion : avant=${currentEnabled?.toString() ?: "inconnu"}, " +
                "cible=$targetEnabled, après=${after.resolvedEnabled?.toString() ?: "inconnu"}"
        )
        log("=== Fin du diagnostic ===")
        return sb.toString().trimEnd()
    }

    @SuppressLint("MissingPermission")
    private fun readSnapshot(
        context: Context,
        log: (String) -> Unit,
        logError: (String, Throwable) -> Unit,
    ): DataSnapshot {
        val globalInt: Int? = try {
            Settings.Global.getInt(context.contentResolver, GLOBAL_MOBILE_DATA_KEY)
        } catch (t: Throwable) {
            logError("Settings.Global.getInt(\"$GLOBAL_MOBILE_DATA_KEY\")", t)
            null
        }
        val globalStr = globalInt?.toString() ?: "<erreur/absent>"

        var telephonyBool: Boolean? = null
        val telephonyStr = try {
            val tm = context.getSystemService(TelephonyManager::class.java)
            if (tm == null) {
                "<TelephonyManager null>"
            } else {
                val enabled = tm.isDataEnabled
                telephonyBool = enabled
                enabled.toString()
            }
        } catch (t: Throwable) {
            logError("TelephonyManager.isDataEnabled", t)
            "<exception: ${t::class.java.simpleName}>"
        }

        val resolved = telephonyBool ?: when (globalInt) {
            1 -> true
            0 -> false
            else -> null
        }
        if (globalInt != null && telephonyBool != null && (globalInt == 1) != telephonyBool) {
            log("Note : divergence entre mobile_data ($globalInt) et isDataEnabled ($telephonyBool)")
        }

        return DataSnapshot(
            globalMobileData = globalStr,
            telephonyIsDataEnabled = telephonyStr,
            resolvedEnabled = resolved,
        )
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
