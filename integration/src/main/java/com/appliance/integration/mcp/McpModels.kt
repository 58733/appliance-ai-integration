package com.appliance.integration.mcp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * MCP（Model Context Protocol）JSON-RPC 2.0 线缆模型。
 *
 * 只建模集成层实际用到的报文：initialize / notifications/initialized /
 * tools/list / tools/call。刻意不引入第三方 MCP SDK，原因见 DECISIONS.md D-04：
 * 保持与传输解耦，并让 DTO 可随上游协议版本独立演进。
 *
 * 所有 data class 使用 kotlinx.serialization，字段与 MCP 2024-11 / 2025-03
 * 规范兼容（未知字段忽略由 [json] 配置保证）。
 */
internal object McpJson {
    val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }
}

@Serializable
data class JsonRpcRequest(
    val jsonrpc: String = "2.0",
    val id: Int,
    val method: String,
    val params: JsonElement? = null,
)

@Serializable
data class JsonRpcNotification(
    val jsonrpc: String = "2.0",
    val method: String,
    val params: JsonElement? = null,
)

@Serializable
data class JsonRpcError(
    val code: Int,
    val message: String,
    val data: JsonElement? = null,
)

@Serializable
data class JsonRpcResponse(
    val jsonrpc: String = "2.0",
    val id: Int? = null,
    val result: JsonElement? = null,
    val error: JsonRpcError? = null,
)

@Serializable
data class InitializeResult(
    val protocolVersion: String = "",
    val capabilities: ServerCapabilities = ServerCapabilities(),
    val serverInfo: ServerInfo = ServerInfo(),
)

@Serializable
data class ServerCapabilities(
    val tools: ToolsCapability? = null,
    @SerialName("logging") val logging: JsonElement? = null,
)

@Serializable
data class ToolsCapability(
    @SerialName("listChanged") val listChanged: Boolean = false,
)

@Serializable
data class ServerInfo(
    val name: String = "",
    val version: String = "",
)

@Serializable
data class ToolDescriptor(
    val name: String,
    val description: String = "",
    val inputSchema: JsonElement? = null,
)

@Serializable
data class ToolsListResult(
    val tools: List<ToolDescriptor> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class ToolContent(
    val type: String = "text",
    val text: String? = null,
    val data: String? = null,
    @SerialName("mimeType") val mimeType: String? = null,
)

@Serializable
data class ToolsCallResult(
    val content: List<ToolContent> = emptyList(),
    @SerialName("isError") val isError: Boolean = false,
    /** 结构化输出（MCP 2025-06 扩展），上游不支持时为 null。 */
    val structuredContent: JsonElement? = null,
)

/** 传输层统一返回原始响应字符串，由客户端按方法解码。 */
internal typealias RawRpc = String
