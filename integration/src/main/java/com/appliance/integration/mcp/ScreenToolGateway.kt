package com.appliance.integration.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 后台屏工具网关：把 dsh-go-second-screen 通过 MCP 暴露的工具封装成类型化方法。
 *
 * 事实边界（来自 mcp-server.mjs 源码核查，2026-12）：
 *  - screen/src/tool-spec.js 定义 35 个 screen 工具；web/src/tool-spec.js 定义 10 个 web 工具。
 *  - 但 screen/bin/mcp-server.mjs 的 ACTION_MAP 只桥接约 17 个 + screen_modes = 约 18 个；
 *    vdisplay_stream / vdisplay_stream_stop 被 HIDDEN 集合隐藏（依赖插件进程内状态）。
 *  - web 包工具不在该 MCP server 内，需要另一条 CDP 链路；本网关不覆盖。
 *  - 因此「49 个 MCP 工具」的表述与源码不符；本层只依赖实际可调用的子集，
 *    调用未知工具时上游返回 isError=true，由 [McpToolResult] 承载，不伪装成功。
 *
 * 本层不持有虚拟屏状态：displayId 等由 dsh daemon 持有。每次调用只负责arguments 组装。
 */
class ScreenToolGateway(
    private val client: McpClient,
    private val json: Json = McpJson.json,
) {

    data class McpToolResult(
        val name: String,
        val text: String,
        val images: List<ByteArray> = emptyList(),
        val mimeTypes: List<String> = emptyList(),
        val isError: Boolean = false,
    ) {
        val ok: Boolean get() = !isError
    }

    sealed class GatewayException(message: String, cause: Throwable? = null) : RuntimeException(message, cause) {
        class ToolRejected(val tool: String, val hint: String) : GatewayException("$tool 被拒绝：$hint")
    }

    private suspend fun invoke(
        tool: String,
        args: Map<String, JsonElement>,
        key: String,
    ): McpToolResult {
        val result = client.callTool(tool, args, idempotencyKey = key)
        val texts = result.content.filter { it.type == "text" }.mapNotNull { it.text }
        val images = result.content.filter { it.type == "image" }.mapNotNull { it.data }
        val mimes = result.content.filter { it.type == "image" }.mapNotNull { it.mimeType }
        return McpToolResult(
            name = tool,
            text = texts.joinToString("\n"),
            images = images.map { java.util.Base64.getDecoder().decode(it) },
            mimeTypes = mimes,
            isError = result.isError,
        )
    }

    // ---- 虚拟屏生命周期 ----

    suspend fun startDisplay(key: String = "vd-start") = invoke("vdisplay_start", emptyMap(), key)

    suspend fun stopDisplay(key: String = "vd-stop") = invoke("vdisplay_stop", emptyMap(), key)

    suspend fun displayStatus(key: String = "vd-status") = invoke("vdisplay_status", emptyMap(), key)

    suspend fun listThirdPartyApps(key: String = "vd-apps") = invoke("vdisplay_apps", emptyMap(), key)

    suspend fun screenModes(key: String = "screen-modes") = invoke("screen_modes", emptyMap(), key)

    /** 把目标 App 投到当前活动虚拟屏；pkg 必须先经 [listThirdPartyApps] 确认可见。 */
    suspend fun launch(packageName: String, activity: String? = null, key: String = "vd-launch:$packageName"): McpToolResult {
        val args = buildJsonObject {
            put("pkg", packageName)
            activity?.let { put("activity", it) }
        }
        return invoke("vdisplay_launch", args, key)
    }

    // ---- 观察 ----

    /** OCR 读屏，返回文字 + 归一化坐标（nx/ny），0 图片 token。优先于截图。 */
    suspend fun readText(key: String = "vd-text") = invoke("vdisplay_text", emptyMap(), key)

    /** 截图。width 建议 <= 720，避免 base64 撑爆 MCP 帧（上游硬限 1.5MB）。 */
    suspend fun screenshot(width: Int? = null, region: String? = null, key: String = "vd-shot"): McpToolResult {
        val args = buildJsonObject {
            width?.let { put("width", it) }
            region?.let { put("region", it) }
        }
        return invoke("vdisplay_shot", args, key)
    }

    suspend fun screenshotMain(key: String = "shot-main") = invoke("screen_shot_main", emptyMap(), key)

    // ---- 输入注入 ----

    /**
     * 注入 tap/swipe/text/key。
     *
     * 注意：这是注入到 Android 虚拟屏的输入通道。iDroid 内的 iOS 触控走
     * ikernel 的 HID 回传，两者不在同一条链路 —— 能否穿透取决于 iDroid 是否把
     * 虚拟屏上的 MotionEvent 转交给 iOS。这是集成层最大的未验证项（见 RISKS.md R-02）。
     */
    suspend fun input(
        kind: InputKind,
        x: Int? = null,
        y: Int? = null,
        text: String? = null,
        keycode: String? = null,
        key: String = "vd-input:${kind.value}:${x ?: ""}:${y ?: ""}:${text ?: ""}:${keycode ?: ""}",
    ): McpToolResult {
        val args = buildJsonObject {
            put("kind", kind.value)
            x?.let { put("x", it) }
            y?.let { put("y", it) }
            text?.let { put("text", it) }
            keycode?.let { put("key", it) }
        }
        return invoke("vdisplay_input", args, key)
    }

    enum class InputKind(val value: String) {
        TAP("tap"), SWIPE("swipe"), TEXT("text"), KEY("key"),
    }

    // ---- 多屏池与租约（AI / 用户互斥的核心） ----

    suspend fun poolInfo(key: String = "screen-pool") = invoke("screen_pool", emptyMap(), key)

    suspend fun newScreen(key: String = "screen-new") = invoke("screen_new", emptyMap(), key)

    suspend fun useScreen(screenId: String, key: String = "screen-use:$screenId") =
        invoke("screen_use", buildJsonObject { put("screenId", screenId) }, key)

    suspend fun closeScreen(screenId: String, key: String = "screen-close:$screenId") =
        invoke("screen_close", buildJsonObject { put("screenId", screenId) }, key)

    /** 检查 App 占用级别：FREE / USER_BG / USER_ACTIVE / AI_HELD / FOREIGN。 */
    suspend fun checkApp(packageName: String, key: String = "check-app:$packageName") =
        invoke("screen_check_app", buildJsonObject { put("pkg", packageName) }, key)

    suspend fun claimApp(packageName: String, mode: String = "fail", key: String = "claim-app:$packageName") =
        invoke(
            "screen_claim_app",
            buildJsonObject {
                put("pkg", packageName)
                put("mode", mode)
            },
            key,
        )

    suspend fun releaseApp(packageName: String, key: String = "release-app:$packageName") =
        invoke("screen_release_app", buildJsonObject { put("pkg", packageName) }, key)

    suspend fun leases(key: String = "screen-leases") = invoke("screen_leases", emptyMap(), key)
}
