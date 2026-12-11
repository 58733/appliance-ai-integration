package com.appliance.integration.session

import com.appliance.integration.input.CoordinateMapper
import com.appliance.integration.mcp.ScreenToolGateway
import kotlinx.coroutines.flow.StateFlow

/**
 * 任务编排器：把「聊天任务」翻译成一串虚拟屏操作，并维护会话状态。
 *
 * 这里刻意不实现 LLM Agent 循环 —— 那是 Fluxhub 的职责。本类提供的是
 * Agent 可调用的、带幂等与权限校验的安全执行面。
 */
class TaskOrchestrator(
    private val gateway: ScreenToolGateway,
    val session: DisplaySession,
    val mapper: CoordinateMapper,
) {
    val snapshot: StateFlow<SessionSnapshot> = session.snapshot

    /** 启动后台 iOS 实例。建屏成功后把 displayId 写入会话。 */
    suspend fun startIdroid(packageName: String): Result<SessionSnapshot> = runCatching {
        session.start()
        val started = gateway.startDisplay(key = "task:$packageName:start")
        require(started.ok) { "建屏失败：${started.text}" }

        val launched = gateway.launch(packageName, key = "task:$packageName:launch")
        require(launched.ok) { "启动 iDroid 失败：${launched.text}" }

        val status = gateway.displayStatus(key = "task:$packageName:status")
        val displayId = extractDisplayId(status.text)
        if (displayId != null) session.attachScreen(displayId)
        session.snapshot.value
    }.onFailure { e ->
        session.markError(e.message ?: e::class.java.simpleName)
    }

    /** 用户接管：AI 立即停止下发输入。 */
    suspend fun takeover(): SessionSnapshot = session.takeover()

    /** 交还 AI。 */
    suspend fun handBack(): SessionSnapshot = session.handBack()

    suspend fun stop(): SessionSnapshot {
        val result = gateway.stopDisplay(key = "task:${session.targetPackage}:stop")
        val snapshot = session.stop()
        return if (!result.ok) snapshot.copy(lastError = "停止虚拟屏时上游报错：${result.text}") else snapshot
    }

    /** 点击：仅当 AI 持有控制权时允许。 */
    suspend fun tap(nx: Float, ny: Float, key: String): ScreenToolGateway.McpToolResult {
        require(session.aiMayDrive) { "当前由用户接管，AI 不得注入输入" }
        val p = mapper.toPixels(nx, ny)
        return gateway.input(
            kind = ScreenToolGateway.InputKind.TAP,
            x = p.x,
            y = p.y,
            key = key,
        )
    }

    suspend fun swipe(
        fromNx: Float, fromNy: Float,
        toNx: Float, toNy: Float,
        key: String,
    ): ScreenToolGateway.McpToolResult {
        require(session.aiMayDrive) { "当前由用户接管，AI 不得注入输入" }
        val from = mapper.toPixels(fromNx, fromNy)
        val to = mapper.toPixels(toNx, toNy)
        return gateway.input(
            kind = ScreenToolGateway.InputKind.SWIPE,
            x = from.x,
            y = from.y,
            // dsh 的 swipe 参数以终点坐标表示；起点由上游拖拽状态机决定。
            // 若上游要求显式起点，此处需扩展 args —— 列为未验证项 R-04。
            text = "${to.x},${to.y}",
            key = key,
        )
    }

    suspend fun typeText(text: String, key: String): ScreenToolGateway.McpToolResult {
        require(session.aiMayDrive) { "当前由用户接管，AI 不得注入输入" }
        return gateway.input(ScreenToolGateway.InputKind.TEXT, text = text, key = key)
    }

    suspend fun pressKey(keycode: String, key: String): ScreenToolGateway.McpToolResult {
        require(session.aiMayDrive) { "当前由用户接管，AI 不得注入输入" }
        return gateway.input(ScreenToolGateway.InputKind.KEY, keycode = keycode, key = key)
    }

    /** 从 vdisplay_status 文本中提取 displayId；提取不到返回 null（不杜撰）。 */
    internal fun extractDisplayId(statusText: String): String? {
        val regex = Regex("""displayId\s*[=:]\s*(\d+)""", RegexOption.IGNORE_CASE)
        return regex.find(statusText)?.groupValues?.get(1)
    }
}
