package com.example

import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService executing allowlisted mobile data commands via svc.
 * Uses only a public no-arg constructor for broad compatibility with Shizuku and its forks.
 */
@Keep
class ShizukuShellService() : IShizukuShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun run(command: String?): String {
        val allowedCommand = when (command?.trim()) {
            CMD_DATA_ENABLE -> CMD_DATA_ENABLE
            CMD_DATA_DISABLE -> CMD_DATA_DISABLE
            else -> return "$ERR_PREFIX-1:Commande non autorisée: ${command.orEmpty()}"
        }

        return try {
            val process = ProcessBuilder("/system/bin/sh", "-c", allowedCommand)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText().trim() }
            val exitCode = process.waitFor()
            if (exitCode == 0) {
                OK_RESULT
            } else {
                val detail = output.ifBlank { "Code de sortie $exitCode" }
                "$ERR_PREFIX$exitCode:$detail"
            }
        } catch (t: Throwable) {
            val detail = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            "$ERR_PREFIX-1:$detail"
        }
    }

    companion object {
        const val CMD_DATA_ENABLE = "svc data enable"
        const val CMD_DATA_DISABLE = "svc data disable"
        const val OK_RESULT = "OK:0"
        const val ERR_PREFIX = "ERR:"
    }
}
