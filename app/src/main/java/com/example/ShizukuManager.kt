package com.example

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_RUNNING,
    NOT_AUTHORIZED,
    READY,
}

sealed interface ShizukuCommandResult {
    data object Success : ShizukuCommandResult
    data class Error(val message: String) : ShizukuCommandResult
}

/**
 * Manages Shizuku binder lifecycle, permission requests, and persistent AIDL UserService execution.
 * Keeps ShellService connected for as long as the phone app or Android Auto session is active,
 * preconnecting eagerly and reconnecting only if the binder/service is lost.
 * Uses strictly the Shizuku API (never checks manager package names) for fork compatibility
 * (thedjchi, Shevery, ShizukuPlus).
 */
object ShizukuManager {

    const val REQUEST_CODE_SHIZUKU = 1
    private const val SERVICE_CONNECT_TIMEOUT_MS = 10_000L
    private const val SERVICE_PROCESS_SUFFIX = "shizuku_service"

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val serviceMutex = Mutex()
    private val clientLock = Any()
    private val activeClients = mutableSetOf<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    private var listenersRegistered = false

    @Volatile
    private var boundService: IShell? = null

    @Volatile
    private var activeConnection: ServiceConnection? = null

    @Volatile
    private var activeArgs: Shizuku.UserServiceArgs? = null

    @Volatile
    private var pendingServiceDeferred: CompletableDeferred<Result<IShell>>? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        _lastError.value = null
        if (refreshStatus() == ShizukuStatus.READY) {
            prewarmIfActive()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        clearCachedService()
        _status.value = ShizukuStatus.NOT_RUNNING
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                _lastError.value = null
                refreshStatus()
                prewarmIfActive()
            } else {
                _lastError.value = "Autorisation Shizuku refusée."
                refreshStatus()
            }
        }
    }

    /**
     * Marks a UI client (e.g. phone activity or Android Auto session) as active,
     * registers Shizuku listeners, and preconnects ShellService immediately if ready.
     */
    fun retainClient(clientId: String, context: Context) {
        val ctx = context.applicationContext
        synchronized(clientLock) {
            appContext = ctx
            activeClients.add(clientId)
        }
        registerListeners()
        prewarm(ctx)
    }

    /**
     * Releases a UI client. Listeners and ShellService stay alive until the last active
     * client is released.
     */
    fun releaseClient(clientId: String) {
        val shouldTearDown = synchronized(clientLock) {
            activeClients.remove(clientId)
            activeClients.isEmpty()
        }
        if (shouldTearDown) {
            unregisterListeners()
            unbind()
        }
    }

    /**
     * Preconnects ShellService in the background if Shizuku is running, authorized,
     * and the cached binder is missing or dead.
     */
    fun prewarm(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (refreshStatus() != ShizukuStatus.READY) return
        val existing = boundService
        if (existing != null && isBinderAlive(existing)) return

        scope.launch {
            serviceMutex.withLock {
                if (refreshStatus() != ShizukuStatus.READY) return@withLock
                val current = boundService
                if (current != null && isBinderAlive(current)) return@withLock
                ensureServiceConnected(ctx)
            }
        }
    }

    private fun prewarmIfActive() {
        val ctx = synchronized(clientLock) {
            if (activeClients.isEmpty()) null else appContext
        } ?: return
        prewarm(ctx)
    }

    fun registerListeners() {
        if (listenersRegistered) {
            refreshStatus()
            return
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = true
        } catch (t: Throwable) {
            _lastError.value = formatThrowable(t)
        }
        refreshStatus()
    }

    fun unregisterListeners() {
        if (!listenersRegistered) return
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
        } catch (_: Throwable) {
        }
        try {
            Shizuku.removeBinderDeadListener(binderDeadListener)
        } catch (_: Throwable) {
        }
        try {
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
        }
        listenersRegistered = false
    }

    fun refreshStatus(): ShizukuStatus {
        val currentStatus = try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.NOT_AUTHORIZED
            }
        } catch (_: Throwable) {
            ShizukuStatus.NOT_RUNNING
        }
        _status.value = currentStatus
        return currentStatus
    }

    /**
     * Checks binder liveness before checkSelfPermission() and calls requestPermission(1) when needed.
     * Returns an exact error message on failure, or null if the prompt was launched or already granted.
     */
    fun requestPermission(): String? {
        return try {
            if (!Shizuku.pingBinder()) {
                _status.value = ShizukuStatus.NOT_RUNNING
                val msg = "Shizuku non démarré."
                _lastError.value = msg
                return msg
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                _status.value = ShizukuStatus.READY
                _lastError.value = null
                prewarmIfActive()
                return null
            }
            if (Shizuku.isPreV11()) {
                val msg = "Version Shizuku incompatible (pre-v11)."
                _lastError.value = msg
                return msg
            }
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            null
        } catch (t: Throwable) {
            val msg = formatThrowable(t)
            _lastError.value = msg
            refreshStatus()
            msg
        }
    }

    suspend fun setMobileDataEnabled(context: Context, enable: Boolean): ShizukuCommandResult {
        val command = if (enable) {
            ShellService.CMD_DATA_ENABLE
        } else {
            ShellService.CMD_DATA_DISABLE
        }
        return runAllowlistedCommand(context.applicationContext, command)
    }

    private suspend fun runAllowlistedCommand(
        appContext: Context,
        command: String,
    ): ShizukuCommandResult = serviceMutex.withLock {
        val currentStatus = refreshStatus()
        when (currentStatus) {
            ShizukuStatus.NOT_RUNNING -> {
                val msg = "Shizuku non démarré."
                _lastError.value = msg
                return@withLock ShizukuCommandResult.Error(msg)
            }
            ShizukuStatus.NOT_AUTHORIZED -> {
                val msg = "Shizuku non autorisé."
                _lastError.value = msg
                return@withLock ShizukuCommandResult.Error(msg)
            }
            ShizukuStatus.READY -> Unit
        }

        // Reuse the persistent connection; retry binding once only if IPC fails because the service died.
        for (attempt in 0..1) {
            val service = when (val connectResult = ensureServiceConnected(appContext)) {
                is ServiceBindResult.Connected -> connectResult.service
                is ServiceBindResult.Failed -> {
                    _lastError.value = connectResult.message
                    return@withLock ShizukuCommandResult.Error(connectResult.message)
                }
            }

            val rawOutput = try {
                withContext(Dispatchers.IO) {
                    service.run(command)
                }
            } catch (e: RemoteException) {
                unbindInternal()
                if (attempt == 0) {
                    continue
                }
                val msg = "Erreur IPC Shizuku: ${formatThrowable(e)}"
                _lastError.value = msg
                return@withLock ShizukuCommandResult.Error(msg)
            } catch (t: Throwable) {
                val msg = formatThrowable(t)
                _lastError.value = msg
                return@withLock ShizukuCommandResult.Error(msg)
            }

            return@withLock if (rawOutput == ShellService.OK_RESULT) {
                _lastError.value = null
                ShizukuCommandResult.Success
            } else {
                val errorMsg = parseServiceError(rawOutput)
                _lastError.value = errorMsg
                ShizukuCommandResult.Error(errorMsg)
            }
        }

        val msg = "Service Shizuku indisponible."
        _lastError.value = msg
        ShizukuCommandResult.Error(msg)
    }

    private sealed interface ServiceBindResult {
        data class Connected(val service: IShell) : ServiceBindResult
        data class Failed(val message: String) : ServiceBindResult
    }

    private suspend fun ensureServiceConnected(appContext: Context): ServiceBindResult {
        val existing = boundService
        if (existing != null && isBinderAlive(existing)) {
            return ServiceBindResult.Connected(existing)
        }
        clearCachedService()

        val args = Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix(SERVICE_PROCESS_SUFFIX)
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val deferred = CompletableDeferred<Result<IShell>>()
        pendingServiceDeferred = deferred

        lateinit var connection: ServiceConnection
        connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (activeConnection !== connection) return
                if (binder == null || !binder.pingBinder()) {
                    val err = IllegalStateException("Service Shizuku connecté avec un binder invalide.")
                    deferred.complete(Result.failure(err))
                    return
                }
                val svc = IShell.Stub.asInterface(binder)
                boundService = svc
                deferred.complete(Result.success(svc))
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (activeConnection === connection) {
                    clearCachedService()
                }
                if (!deferred.isCompleted) {
                    val err = IllegalStateException("Service Shizuku déconnecté.")
                    deferred.complete(Result.failure(err))
                }
            }
        }

        activeArgs = args
        activeConnection = connection

        try {
            Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) {
            clearCachedService()
            pendingServiceDeferred = null
            return ServiceBindResult.Failed("bindUserService a échoué: ${formatThrowable(t)}")
        }

        val waited = withTimeoutOrNull(SERVICE_CONNECT_TIMEOUT_MS) {
            deferred.await()
        }
        if (pendingServiceDeferred === deferred) {
            pendingServiceDeferred = null
        }

        return when {
            waited == null -> {
                unbindInternal()
                ServiceBindResult.Failed("Délai dépassé en attendant onServiceConnected du service Shizuku.")
            }
            waited.isSuccess -> {
                ServiceBindResult.Connected(waited.getOrThrow())
            }
            else -> {
                unbindInternal()
                ServiceBindResult.Failed(formatThrowable(waited.exceptionOrNull()))
            }
        }
    }

    fun unbind() {
        unbindInternal()
    }

    private fun unbindInternal() {
        val args = activeArgs
        val connection = activeConnection
        clearCachedService()
        if (args != null && connection != null) {
            try {
                Shizuku.unbindUserService(args, connection, true)
            } catch (_: Throwable) {
            }
        }
    }

    private fun clearCachedService() {
        boundService = null
        activeConnection = null
        activeArgs = null
    }

    private fun isBinderAlive(service: IShell): Boolean = try {
        val binder = service.asBinder()
        binder != null && binder.isBinderAlive && binder.pingBinder()
    } catch (_: Throwable) {
        false
    }

    private fun parseServiceError(rawOutput: String?): String {
        if (rawOutput.isNullOrBlank()) {
            return "Réponse vide du service Shizuku."
        }
        if (rawOutput.startsWith(ShellService.ERR_PREFIX)) {
            val payload = rawOutput.removePrefix(ShellService.ERR_PREFIX)
            val separatorIndex = payload.indexOf(':')
            return if (separatorIndex >= 0 && separatorIndex < payload.lastIndex) {
                val code = payload.substring(0, separatorIndex)
                val detail = payload.substring(separatorIndex + 1).trim()
                "svc data a échoué (code $code): $detail"
            } else {
                "svc data a échoué: $payload"
            }
        }
        return rawOutput
    }

    private fun formatThrowable(t: Throwable?): String {
        if (t == null) return "Erreur inconnue"
        return t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
    }
}
