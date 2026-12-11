package com.appliance.integration.mcp

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.pow

/**
 * MCP 传输抽象。
 *
 * [send] 发送一条 JSON-RPC 请求/通知并返回原始响应体；通知可返回 null。
 * 实现者必须保证线程安全；调用方已用序号发生器保证 id 单调。
 */
interface McpTransport : AutoCloseable {
    suspend fun send(payload: String): String?
    override fun close() = Unit
}

/**
 * 传输层错误分级。上游协议错误（JSON-RPC error）与传输失败必须分开：
 * 前者是业务回复，重试无意义；后者才进入退避重试。
 */
sealed class McpTransportException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class EndpointUnavailable(val endpoint: String, cause: Throwable? = null) :
        McpTransportException("MCP 网关不可达：$endpoint", cause)

    class HttpStatus(val code: Int, val body: String) :
        McpTransportException("MCP 网关返回 HTTP $code：$body")

    class Timeout(val endpoint: String, cause: Throwable? = null) :
        McpTransportException("MCP 网关超时：$endpoint", cause)
}

/**
 * 默认传输：HTTP JSON-RPC 2.0。
 *
 * 为什么不是 stdio：dsh-go-second-screen 的 mcp-server.mjs 是 Node stdio 进程，
 * Android 应用进程内无法直接派生 Node 解释器和 daemon。部署脚本把 stdio
 * 桥接为回环 HTTP 端点（见 config/README），本实现只面向该端点。
 *
 * 幂等与重试：
 *  - 请求 id 由 [McpClient] 生成，网关必须原样回显；同一 id 的重试由客户端负责去重。
 *  - 仅对连接类失败与 5xx 做指数退避；4xx 直接抛出，避免把业务错误当瞬时故障。
 *  - [maxAttempts] 含首次调用，最小为 1。
 */
class HttpJsonRpcTransport(
    private val endpoint: String,
    private val http: OkHttpClient = defaultClient(),
    private val maxAttempts: Int = 3,
    private val baseBackoffMs: Long = 250L,
) : McpTransport {

    private val writeLock = Mutex()
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun send(payload: String): String? = writeLock.withLock {
        var lastError: Throwable? = null
        repeat(maxAttempts.coerceAtLeast(1)) { attempt ->
            try {
                val request = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody(mediaType))
                    .header("Accept", "application/json, text/event-stream")
                    .build()
                http.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val ex = McpTransportException.HttpStatus(response.code, body.take(512))
                        if (response.code in 500..599 || response.code == 429) {
                            lastError = ex
                        } else {
                            throw ex
                        }
                    } else {
                        return@withLock body
                    }
                }
            } catch (e: McpTransportException.HttpStatus) {
                throw e
            } catch (e: java.net.SocketTimeoutException) {
                lastError = McpTransportException.Timeout(endpoint, e)
            } catch (e: IOException) {
                lastError = McpTransportException.EndpointUnavailable(endpoint, e)
            }
            if (attempt < maxAttempts - 1) {
                delay(baseBackoffMs * 2.0.pow(attempt).toLong())
            }
        }
        throw lastError ?: McpTransportException.EndpointUnavailable(endpoint)
    }

    override fun close() {
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS) // OCR / 九连拍可能较慢
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
