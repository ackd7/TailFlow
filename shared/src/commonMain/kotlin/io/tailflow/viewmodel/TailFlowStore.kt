package io.tailflow.viewmodel

import io.tailflow.data.AppStateStorage
import io.tailflow.download.DownloadEngine
import io.tailflow.download.FileNameResolver
import io.tailflow.model.AppSettings
import io.tailflow.model.DownloadStatus
import io.tailflow.model.DownloadTask
import io.tailflow.model.PersistedAppState
import io.tailflow.model.ProxyMode
import io.tailflow.model.TailscaleStatus
import io.tailflow.model.UserAgentCategory
import io.tailflow.model.UserAgentProfile
import io.tailflow.platform.PlatformBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AppTab(val title: String, val shortTitle: String) {
    TAILSCALE("Tailscale", "组网"),
    DOWNLOADS("下载任务", "下载"),
    USER_AGENTS("User-Agent", "UA库"),
    SETTINGS("设置", "设置"),
}

enum class DownloadFilter(val label: String) {
    ALL("全部"),
    ACTIVE("下载中"),
    COMPLETED("已完成"),
    STOPPED("暂停/失败"),
}

data class TailFlowUiState(
    val selectedTab: AppTab = AppTab.TAILSCALE,
    val tailscaleStatus: TailscaleStatus = TailscaleStatus(),
    val isTailscaleBusy: Boolean = false,
    val tailscaleSocks5Reachable: Boolean = false,
    val tailscaleHttpReachable: Boolean = false,
    val peerSearchQuery: String = "",
    val pingingPeerIds: Set<String> = emptySet(),
    val tasks: List<DownloadTask> = emptyList(),
    val downloadFilter: DownloadFilter = DownloadFilter.ALL,
    val userAgents: List<UserAgentProfile> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val prefillUserAgentIdForNewDownload: String? = null,
    val toastMessage: String? = null,
) {
    val defaultUserAgent: UserAgentProfile
        get() = userAgents.firstOrNull { it.isDefault } ?: userAgents.first()

    val totalDownloadSpeed: Long
        get() = tasks.filter { it.status == DownloadStatus.DOWNLOADING }.sumOf { it.speedBytesPerSec }

    val activeDownloadCount: Int
        get() = tasks.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }

    val filteredTasks: List<DownloadTask>
        get() = when (downloadFilter) {
            DownloadFilter.ALL -> tasks
            DownloadFilter.ACTIVE -> tasks.filter {
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
            }
            DownloadFilter.COMPLETED -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.STOPPED -> tasks.filter {
                it.status == DownloadStatus.PAUSED ||
                    it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CANCELLED
            }
        }
}

class TailFlowStore(
    private val storage: AppStateStorage = AppStateStorage(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tailscaleController = PlatformBridge.createTailscaleController()
    private val initial = storage.load()

    private val _uiState = MutableStateFlow(
        TailFlowUiState(
            tasks = initial.tasks,
            userAgents = initial.userAgents,
            settings = initial.settings,
        ),
    )
    val uiState: StateFlow<TailFlowUiState> = _uiState.asStateFlow()

    private val downloadEngine = DownloadEngine(
        scope = scope,
        onTaskUpdated = { updatedTask ->
            _uiState.update { state ->
                val exists = state.tasks.any { it.id == updatedTask.id }
                val newTasks = if (exists) {
                    state.tasks.map { if (it.id == updatedTask.id) updatedTask else it }
                } else {
                    listOf(updatedTask) + state.tasks
                }
                state.copy(tasks = newTasks)
            }
            if (updatedTask.status != DownloadStatus.DOWNLOADING) {
                persistCurrentState()
            }
        },
    )

    init {
        downloadEngine.updateConcurrency(initial.settings.maxConcurrentDownloads)
        refreshTailscaleStatus()
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setDownloadFilter(filter: DownloadFilter) {
        _uiState.update { it.copy(downloadFilter = filter) }
    }

    fun setPeerSearchQuery(query: String) {
        _uiState.update { it.copy(peerSearchQuery = query) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun clearPrefillUserAgent() {
        _uiState.update { it.copy(prefillUserAgentIdForNewDownload = null) }
    }

    fun openNewDownloadWithUserAgent(uaId: String) {
        _uiState.update {
            it.copy(
                selectedTab = AppTab.DOWNLOADS,
                prefillUserAgentIdForNewDownload = uaId,
            )
        }
    }

    // ---- Tailscale Actions ----

    fun refreshTailscaleStatus() {
        scope.launch {
            _uiState.update { it.copy(isTailscaleBusy = true) }
            val settings = _uiState.value.settings
            val status = tailscaleController.refreshStatus(settings)
            val socksOk = tailscaleController.probeLocalProxy("127.0.0.1", settings.tailscaleSocks5Port)
            val httpOk = tailscaleController.probeLocalProxy("127.0.0.1", settings.tailscaleHttpPort)
            _uiState.update {
                it.copy(
                    tailscaleStatus = status,
                    isTailscaleBusy = false,
                    tailscaleSocks5Reachable = socksOk,
                    tailscaleHttpReachable = httpOk,
                )
            }
        }
    }

    fun connectTailscale() {
        scope.launch {
            _uiState.update { it.copy(isTailscaleBusy = true) }
            val result = tailscaleController.connect(_uiState.value.settings)
            result.onSuccess { msg -> showToast(msg) }
                .onFailure { err -> showToast("连接失败: ${err.message}") }
            refreshTailscaleStatus()
        }
    }

    fun disconnectTailscale() {
        scope.launch {
            _uiState.update { it.copy(isTailscaleBusy = true) }
            val result = tailscaleController.disconnect(_uiState.value.settings)
            result.onSuccess { msg -> showToast(msg) }
                .onFailure { err -> showToast("断开失败: ${err.message}") }
            refreshTailscaleStatus()
        }
    }

    fun setExitNode(nodeIpOrId: String?) {
        scope.launch {
            _uiState.update { it.copy(isTailscaleBusy = true) }
            val result = tailscaleController.setExitNode(nodeIpOrId, _uiState.value.settings)
            result.onSuccess { msg -> showToast(msg) }
                .onFailure { err -> showToast("Exit Node 设置失败: ${err.message}") }
            refreshTailscaleStatus()
        }
    }

    fun pingPeer(peerId: String, ip: String) {
        if (ip.isBlank()) return
        scope.launch {
            _uiState.update { it.copy(pingingPeerIds = it.pingingPeerIds + peerId) }
            val result = tailscaleController.pingPeer(ip, _uiState.value.settings)
            _uiState.update { state ->
                val latency = result.getOrNull()
                val updatedPeers = state.tailscaleStatus.peers.map { peer ->
                    if (peer.id == peerId) peer.copy(latencyMs = latency) else peer
                }
                state.copy(
                    pingingPeerIds = state.pingingPeerIds - peerId,
                    tailscaleStatus = state.tailscaleStatus.copy(peers = updatedPeers),
                    toastMessage = result.fold(
                        onSuccess = { "$ip 延迟 ${it}ms" },
                        onFailure = { "Ping $ip 失败: ${it.message}" },
                    ),
                )
            }
        }
    }

    fun openTailscaleApp() {
        scope.launch {
            val res = tailscaleController.openTailscaleApp()
            res.onSuccess { showToast(it) }.onFailure { showToast(it.message ?: "无法打开 Tailscale") }
        }
    }

    // ---- Download Actions ----

    fun startNewDownload(
        url: String,
        customFileName: String?,
        saveDir: String?,
        userAgentId: String,
        userAgentName: String,
        userAgentValue: String,
        proxyMode: ProxyMode,
        customHeadersRaw: String = "",
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            showToast("请输入有效的 http:// 或 https:// 下载链接")
            return
        }
        val settings = _uiState.value.settings
        val resolvedDir = saveDir?.trim().takeIf { !it.isNullOrBlank() } ?: settings.defaultDownloadDir
        val resolvedName = customFileName?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { FileNameResolver.sanitize(it) }
            ?.ifBlank { null }
            ?: FileNameResolver.resolveFromUrl(cleanUrl)
        val headers = parseCustomHeaders(customHeadersRaw)
        val now = System.currentTimeMillis()
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = cleanUrl,
            fileName = resolvedName,
            saveDir = resolvedDir,
            userAgentId = userAgentId,
            userAgentName = userAgentName.ifBlank { "自定义 UA" },
            userAgentValue = userAgentValue.ifBlank { _uiState.value.defaultUserAgent.value },
            customHeaders = headers,
            proxyMode = proxyMode,
            status = DownloadStatus.QUEUED,
            createdAtMs = now,
            updatedAtMs = now,
        )
        _uiState.update { it.copy(tasks = listOf(task) + it.tasks) }
        persistCurrentState()
        downloadEngine.enqueue(task, settings)
        showToast("已开始下载: $resolvedName (${task.userAgentName})")
    }

    fun pauseDownload(taskId: String) {
        downloadEngine.pause(taskId)
    }

    fun resumeDownload(taskId: String) {
        val task = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
        downloadEngine.enqueue(task, _uiState.value.settings)
    }

    fun retryDownloadWithUserAgent(taskId: String, ua: UserAgentProfile) {
        val task = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
        val updated = task.copy(
            userAgentId = ua.id,
            userAgentName = ua.name,
            userAgentValue = ua.value,
            errorMessage = null,
            updatedAtMs = System.currentTimeMillis(),
        )
        _uiState.update { state ->
            state.copy(tasks = state.tasks.map { if (it.id == taskId) updated else it })
        }
        persistCurrentState()
        downloadEngine.enqueue(updated, _uiState.value.settings)
        showToast("已切换 UA 为「${ua.name}」并重新下载")
    }

    fun deleteDownload(taskId: String, deleteLocalFile: Boolean = false) {
        val task = _uiState.value.tasks.firstOrNull { it.id == taskId }
        downloadEngine.cancel(taskId)
        if (task != null) {
            runCatching {
                File(task.saveDir, "${task.id}.part").delete()
                File(task.saveDir, "${task.fileName}.part").delete()
                if (deleteLocalFile) {
                    File(task.fullPath).delete()
                }
            }
        }
        _uiState.update { state ->
            state.copy(tasks = state.tasks.filterNot { it.id == taskId })
        }
        persistCurrentState()
    }

    // ---- User-Agent Actions ----

    fun addUserAgent(name: String, value: String, category: UserAgentCategory, description: String) {
        val cleanName = name.trim()
        val cleanValue = value.trim()
        if (cleanName.isBlank() || cleanValue.isBlank()) {
            showToast("名称和 User-Agent 值不能为空")
            return
        }
        val profile = UserAgentProfile(
            id = "ua-custom-${UUID.randomUUID()}",
            name = cleanName,
            value = cleanValue,
            category = category,
            description = description.trim(),
            isDefault = false,
            isBuiltIn = false,
        )
        _uiState.update { it.copy(userAgents = it.userAgents + profile) }
        persistCurrentState()
        showToast("已添加 User-Agent: $cleanName")
    }

    fun updateUserAgent(id: String, name: String, value: String, category: UserAgentCategory, description: String) {
        val cleanName = name.trim()
        val cleanValue = value.trim()
        if (cleanName.isBlank() || cleanValue.isBlank()) {
            showToast("名称和 User-Agent 值不能为空")
            return
        }
        _uiState.update { state ->
            state.copy(
                userAgents = state.userAgents.map { ua ->
                    if (ua.id == id) {
                        ua.copy(
                            name = cleanName,
                            value = cleanValue,
                            category = category,
                            description = description.trim(),
                        )
                    } else {
                        ua
                    }
                },
            )
        }
        persistCurrentState()
        showToast("已更新 User-Agent: $cleanName")
    }

    fun setDefaultUserAgent(id: String) {
        _uiState.update { state ->
            state.copy(
                userAgents = state.userAgents.map { ua ->
                    ua.copy(isDefault = ua.id == id)
                },
            )
        }
        persistCurrentState()
        val selected = _uiState.value.userAgents.firstOrNull { it.id == id }
        if (selected != null) {
            showToast("已设为默认 UA: ${selected.name}")
        }
    }

    fun deleteUserAgent(id: String) {
        val target = _uiState.value.userAgents.firstOrNull { it.id == id } ?: return
        if (_uiState.value.userAgents.size <= 1) {
            showToast("至少保留一个 User-Agent")
            return
        }
        _uiState.update { state ->
            val remaining = state.userAgents.filterNot { it.id == id }
            val ensured = if (remaining.none { it.isDefault }) {
                remaining.mapIndexed { idx, ua -> ua.copy(isDefault = idx == 0) }
            } else {
                remaining
            }
            state.copy(userAgents = ensured)
        }
        persistCurrentState()
        showToast("已删除 User-Agent: ${target.name}")
    }

    // ---- Settings Actions ----

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            downloadEngine.updateConcurrency(updated.maxConcurrentDownloads)
            state.copy(settings = updated)
        }
        persistCurrentState()
    }

    fun copyText(text: String, label: String = "内容") {
        val ok = PlatformBridge.copyToClipboard(text)
        showToast(if (ok) "已复制$label" else "复制失败")
    }

    fun openTaskFile(task: DownloadTask) {
        if (!PlatformBridge.openFile(task.fullPath)) {
            showToast("无法打开文件: ${task.fileName}")
        }
    }

    fun openTaskFolder(task: DownloadTask) {
        if (!PlatformBridge.openFolder(task.saveDir)) {
            showToast("无法打开目录: ${task.saveDir}")
        }
    }

    fun dispose() {
        downloadEngine.cancelAll()
        persistCurrentState()
        scope.cancel()
    }

    private fun persistCurrentState() {
        val state = _uiState.value
        storage.save(
            PersistedAppState(
                userAgents = state.userAgents,
                tasks = state.tasks,
                settings = state.settings,
            ),
        )
    }

    companion object {
        fun parseCustomHeaders(raw: String): Map<String, String> {
            if (raw.isBlank()) return emptyMap()
            val result = linkedMapOf<String, String>()
            raw.lineSequence().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (key.isNotBlank() && value.isNotBlank()) {
                        result[key] = value
                    }
                }
            }
            return result
        }
    }
}
