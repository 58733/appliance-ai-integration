package com.appliance.integration.mcp

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicInteger

/**
 * MCP 客户端。实现 initialize → initialized → tools/list → tools/call 生命周期。
 *
 * 设计要点：
 *  - [callTool] 的幂等由调用方传入的 [idempotencyKey] 与本地去重表保证：同一业务意图
 *    重试返回首次结果，不重复下发到虚拟屏。注意 MCP 协议本身的 id 只是帧序号，
 *    不是业务幂等键；两者不可混同（见 CONTRACTS.md §3）。
 *  - [initialize] 只执行一次，并发调用通过 [initMutex] 合并。
 *  - 协议层错误（JsonRpcResponse.error）抛出 [McpProtocolException]，
 *    工具层错误（ToolsCallResult.isError）原样返回，由上层决定是否提示用户。
 */
class McpClient(
    private val transport: McpTransport,
    private val json: Json = McpJson.json,
    private val protocolVersion: String = "2025-06-18",
) : AutoCloseable {

    private val nextId = AtomicInteger(1)
    private val initMutex = Mutex()
    private val dedupeMutex = Mutex()
    private val dedupe = LinkedHashMap<String, ToolsCallResult>()
    private var initialized = false
    private var serverInfo: ServerInfo = ServerInfo()

    sealed class McpProtocolException(message: String) : RuntimeException(message) {
        class HandshakeFailed(message: String) : McpProtocolException(message)
        class RpcError(val code: Int, message: String, val data: String?) : McpProtocolException("MCP error $code: $message")
        class MalformedResponse(message: String) : McpProtocolException(message)
    }

    /** 握手；并发安全且幂等。 */
    suspend fun initialize(clientName: String = "appliance-integration", clientVersion: String = "1.0.0"): InitializeResult =
        initMutex.withLock {
            if (initialized) return@withLock InitializeResult(protocolVersion, ServerCapabilities(), serverInfo)

            val params = buildJsonObject {
                put("protocolVersion", protocolVersion)
                put("capabilities", JsonObject(emptyMap()))
                put("clientInfo", buildJsonObject {
                    put("name", clientName)
                    put("version", clientVersion)
                })
            }
            val response = request<InitializeResult>("initialize", params)
            serverInfo = response.serverInfo
            // notifications/initialized 是单向通知，无响应体
            transport.send(
                json.encodeToString(
                    JsonRpcNotification(method = "notifications/initialized"),
                ),
            )
            initialized = true
            response
        }

    suspend fun listTools(): List<ToolDescriptor> {
        ensureInitialized()
        val result = request<ToolsListResult>("tools/list", json.parseToJsonElement("{}"))
        return result.tools
    }

    /**
     * 调用工具。
     *
     * @param idempotencyKey 同一业务意图（例如「本次任务中启动 iDroid 虚拟屏」）在重试时必须
     *   传入相同键；不同意图必须使用不同键。键相同但 [arguments] 不同视为契约违规，抛
     *   [IdempotencyConflict]，避免静默覆盖首次业务效果。
     */
    suspend fun callTool(
        name: String,
        arguments: Map<String, kotlinx.serialization.json.JsonElement>,
        idempotencyKey: String,
    ): ToolsCallResult {
        ensureInitialized()
        val argsFingerprint = json.encodeToString(arguments)
        dedupeMutex.withLock {
            dedupe[idempotencyKey]?.let { cached ->
                require(cachedArgFingerprints[idempotencyKey] == argsFingerprint) {
                    throw IdempotencyConflict(idempotencyKey)
                }
                return cached
            }
        }

        val params = buildJsonObject {
            put("name", name)
            put("arguments", JsonObject(arguments))
        }
        val result = request<ToolsCallResult>("tools/call", params)

        dedupeMutex.withLock {
            // 只缓存成功结果；isError 的工具调用允许上层修正参数后重试
            if (!result.isError) {
                cachedArgFingerprints[idempotencyKey] = argsFingerprint
                dedupe[idempotencyKey] = result
                // 防止无界增长：保留最近 256 个业务意图
                if (dedupe.size > 256) {
                    val oldest = dedupe.keys.first()
                    dedupe.remove(oldest)
                    cachedArgFingerprints.remove(oldest)
                }
            }
        }
        return result
    }

    class IdempotencyConflict(key: String) :
        IllegalArgumentException("幂等键 $key 已被不同载荷使用，拒绝覆盖原业务效果")

    suspend fun clearDedupe() {
        dedupeMutex.withLock {
            dedupe.clear()
            cachedArgFingerprints.clear()
        }
    }

    private val cachedArgFingerprints = HashMap<String, String>()

    private suspend fun ensureInitialized() {
        if (!initialized) initialize()
    }

    private suspend inline fun <reified T> request(method: String, params: kotlinx.serialization.json.JsonElement?): T {
        val id = nextId.getAndIncrement()
        val payload = json.encodeToString(JsonRpcRequest(id = id, method = method, params = params))
        val raw = transport.send(payload)
            ?: throw McpProtocolException.MalformedResponse("$method 无响应体")
        val response = runCatching { json.decodeFromString<JsonRpcResponse>(raw) }
            .getOrElse { throw McpProtocolException.MalformedResponse("响应非 JSON-RPC：$raw") }
        if (response.id != null && response.id != id) {
            throw McpProtocolException.MalformedResponse("响应 id ${response.id} 与请求 $id 不匹配")
        }
        response.error?.let {
            throw McpProtocolException.RpcError(it.code, it.message, it.data?.toString())
        }
        val result = response.result ?: throw McpProtocolException.MalformedResponse("$method 缺少 result")
        return runCatching { json.decodeFromJsonElement<T>(result) }
            .getOrElse { throw McpProtocolException.MalformedResponse("$method 结果结构不符：${result}") }
    }

    override fun close() {
        transport.close()
    }
}
