package io.tailflow.tailscale

import io.tailflow.model.TailscaleDataSource
import io.tailflow.model.TailscalePeer
import io.tailflow.model.TailscaleStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

object TailscaleJsonParser {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Parses the output of `tailscale status --json`.
     */
    fun parseCliStatusJson(rawJson: String, nowMs: Long = System.currentTimeMillis()): TailscaleStatus {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val backendState = root["BackendState"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
        val version = root["Version"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val magicDnsSuffix = root["MagicDNSSuffix"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val tailnetName = root["CurrentTailnet"]?.jsonObject?.get("Name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val exitNodeId = root["ExitNodeStatus"]?.jsonObject?.get("ID")?.jsonPrimitive?.contentOrNull

        val selfNode = root["Self"]?.jsonObject?.let { parseCliNode(it) }
        val peersObj = root["Peer"]?.jsonObject
        val peers = peersObj?.values?.mapNotNull { el ->
            runCatching { parseCliNode(el.jsonObject) }.getOrNull()
        }?.sortedWith(compareByDescending<TailscalePeer> { it.online }.thenBy { it.hostName.lowercase() })
            ?: emptyList()

        return TailscaleStatus(
            backendState = backendState,
            selfNode = selfNode,
            peers = peers,
            tailnetName = tailnetName,
            magicDnsSuffix = magicDnsSuffix,
            version = version,
            currentExitNodeId = exitNodeId,
            isVpnActive = backendState.equals("Running", ignoreCase = true),
            dataSource = TailscaleDataSource.CLI,
            lastUpdatedMs = nowMs,
            errorMessage = null,
        )
    }

    private fun parseCliNode(obj: JsonObject): TailscalePeer {
        val id = obj["ID"]?.jsonPrimitive?.contentOrNull
            ?: obj["PublicKey"]?.jsonPrimitive?.contentOrNull
            ?: "unknown"
        val hostName = obj["HostName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            .ifBlank { obj["DNSName"]?.jsonPrimitive?.contentOrNull?.substringBefore(".").orEmpty() }
            .ifBlank { "Unnamed Node" }
        val dnsName = obj["DNSName"]?.jsonPrimitive?.contentOrNull.orEmpty().trimEnd('.')
        val os = obj["OS"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val ips = obj["TailscaleIPs"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val online = obj["Online"]?.jsonPrimitive?.booleanOrNull ?: false
        val exitNode = obj["ExitNode"]?.jsonPrimitive?.booleanOrNull ?: false
        val exitNodeOption = obj["ExitNodeOption"]?.jsonPrimitive?.booleanOrNull ?: false
        val active = obj["Active"]?.jsonPrimitive?.booleanOrNull ?: false
        val rxBytes = obj["RxBytes"]?.jsonPrimitive?.longOrNull ?: 0L
        val txBytes = obj["TxBytes"]?.jsonPrimitive?.longOrNull ?: 0L
        val relay = obj["Relay"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val tags = obj["Tags"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

        return TailscalePeer(
            id = id,
            hostName = hostName,
            dnsName = dnsName,
            os = os,
            tailscaleIps = ips,
            online = online,
            exitNode = exitNode,
            exitNodeOption = exitNodeOption,
            active = active,
            rxBytes = rxBytes,
            txBytes = txBytes,
            relay = relay,
            tags = tags,
        )
    }

    /**
     * Parses Tailscale Control API v2 `/api/v2/tailnet/{tailnet}/devices` response.
     */
    fun parseControlApiDevicesJson(
        rawJson: String,
        tailnetName: String,
        localIps: Set<String> = emptySet(),
        isVpnActive: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): TailscaleStatus {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val devices: JsonArray = root["devices"]?.jsonArray ?: JsonArray(emptyList())

        val allNodes = devices.mapNotNull { element ->
            runCatching {
                val obj = element.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: obj["nodeId"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val name = obj["hostname"]?.jsonPrimitive?.contentOrNull
                    ?: obj["name"]?.jsonPrimitive?.contentOrNull?.substringBefore(".")
                    ?: "Device"
                val dnsName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trimEnd('.')
                val os = obj["os"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val addresses = obj["addresses"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val tags = obj["tags"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val connectedToControl = obj["connectedToControl"]?.jsonPrimitive?.booleanOrNull
                val online = connectedToControl ?: run {
                    // Fallback: treat device as online if lastSeen is present and not blank
                    !obj["lastSeen"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                }
                val advertisedRoutes = obj["advertisedRoutes"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val canBeExitNode = advertisedRoutes.any { it == "0.0.0.0/0" || it == "::/0" }

                TailscalePeer(
                    id = id,
                    hostName = name,
                    dnsName = dnsName,
                    os = os,
                    tailscaleIps = addresses,
                    online = online,
                    exitNodeOption = canBeExitNode,
                    tags = tags,
                )
            }.getOrNull()
        }

        val selfNode = allNodes.firstOrNull { peer ->
            peer.tailscaleIps.any { it in localIps }
        }
        val peers = allNodes
            .filter { it.id != selfNode?.id }
            .sortedWith(compareByDescending<TailscalePeer> { it.online }.thenBy { it.hostName.lowercase() })

        return TailscaleStatus(
            backendState = if (isVpnActive || selfNode != null) "Running" else "CloudSynced",
            selfNode = selfNode,
            peers = peers,
            tailnetName = tailnetName,
            magicDnsSuffix = selfNode?.dnsName?.substringAfter(".", "").orEmpty(),
            isVpnActive = isVpnActive,
            dataSource = TailscaleDataSource.CLOUD_API,
            lastUpdatedMs = nowMs,
            errorMessage = null,
        )
    }
}

object TailscaleControlApiClient {
    suspend fun fetchDevices(
        apiKey: String,
        tailnet: String,
        localIps: Set<String> = emptySet(),
        isVpnActive: Boolean = false,
    ): Result<TailscaleStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "未配置 Tailscale API Key" }
            val encodedTailnet = URLEncoder.encode(tailnet.trim().ifBlank { "-" }, "UTF-8")
            val url = URI("https://api.tailscale.com/api/v2/tailnet/$encodedTailnet/devices?fields=all").toURL()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $cleanKey")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "TailFlow/1.0")
            }
            try {
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Tailscale API 返回 HTTP $code: ${err.take(200)}")
                }
                TailscaleJsonParser.parseControlApiDevicesJson(
                    rawJson = body,
                    tailnetName = tailnet.ifBlank { "-" },
                    localIps = localIps,
                    isVpnActive = isVpnActive,
                )
            } finally {
                conn.disconnect()
            }
        }
    }
}
