package io.tailflow.data

import io.tailflow.model.BuiltInUserAgents
import io.tailflow.model.DownloadStatus
import io.tailflow.model.PersistedAppState
import io.tailflow.platform.PlatformBridge
import kotlinx.serialization.json.Json
import java.io.File

class AppStateStorage(
    private val dataDir: File = File(PlatformBridge.appDataDir),
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateFile: File
        get() = File(dataDir, "tailflow_state.json")

    @Synchronized
    fun load(): PersistedAppState {
        if (!dataDir.exists()) {
            dataDir.mkdirs()
        }
        val file = stateFile
        if (!file.exists()) {
            return defaultState()
        }
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val decoded = json.decodeFromString(PersistedAppState.serializer(), raw)
            // Any task that was DOWNLOADING or QUEUED when the app exited becomes PAUSED
            val recoveredTasks = decoded.tasks.map { task ->
                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                    task.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
                } else {
                    task
                }
            }
            val uas = decoded.userAgents.ifEmpty { BuiltInUserAgents.defaults() }
            val ensuredUas = if (uas.none { it.isDefault }) {
                uas.mapIndexed { idx, ua -> ua.copy(isDefault = idx == 0) }
            } else {
                uas
            }
            val settings = if (decoded.settings.defaultDownloadDir.isBlank()) {
                decoded.settings.copy(defaultDownloadDir = PlatformBridge.defaultDownloadDir)
            } else {
                decoded.settings
            }
            decoded.copy(
                userAgents = ensuredUas,
                tasks = recoveredTasks,
                settings = settings,
            )
        }.getOrElse {
            defaultState()
        }
    }

    @Synchronized
    fun save(state: PersistedAppState) {
        runCatching {
            if (!dataDir.exists()) {
                dataDir.mkdirs()
            }
            val encoded = json.encodeToString(PersistedAppState.serializer(), state)
            val tmp = File(dataDir, "tailflow_state.json.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            val target = stateFile
            if (target.exists()) {
                target.delete()
            }
            if (!tmp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun defaultState(): PersistedAppState {
        val base = PersistedAppState()
        return base.copy(
            settings = base.settings.copy(
                defaultDownloadDir = PlatformBridge.defaultDownloadDir,
            ),
        )
    }
}
