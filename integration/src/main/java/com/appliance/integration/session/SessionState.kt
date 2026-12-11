package com.appliance.integration.session

/**
 * 虚拟屏会话状态机。
 *
 * 接管语义的关键：控制权（controller）与会话存活（session）是两个正交维度。
 * 用户接管不等于销毁虚拟屏；交还 AI 也不等于重建。这样才能做到「随时切入、
 * 随时交还」而不丢失 iDroid 内 iOS 的运行状态。
 */
enum class SessionPhase {
    /** 未创建任何虚拟屏。 */
    IDLE,

    /** 正在创建虚拟屏 / 拉起 iDroid，尚未进入可操作态。 */
    STARTING,

    /** 虚拟屏就绪，控制权在 AI。 */
    AI_DRIVING,

    /** 用户已接管，AI 暂停下发输入。 */
    USER_TAKEOVER,

    /** AI 正在等待用户输入凭据（如验证码/密码），属于接管的子态。 */
    AWAITING_USER_INPUT,

    /** 正在销毁虚拟屏。 */
    STOPPING,

    /** 不可恢复错误；需显式 [reset] 后重试。 */
    ERROR,
}

enum class Controller {
    NONE, AI, USER,
}

data class SessionSnapshot(
    val phase: SessionPhase,
    val controller: Controller,
    val screenId: String?,
    val targetPackage: String?,
    val lastError: String?,
    val updatedAtMs: Long,
)

/**
 * 合法迁移表。集中定义便于审计，禁止在业务代码里随意赋值 phase。
 *
 * 注意：USER_TAKEOVER → AI_DRIVING 必须经由显式 handBack，不能因为一次
 * MCP 调用成功就自动切回 —— 防止 AI 在用户操作到一半时抢回控制权。
 */
object SessionTransitions {
    private val allowed: Map<SessionPhase, Set<SessionPhase>> = mapOf(
        SessionPhase.IDLE to setOf(SessionPhase.STARTING),
        SessionPhase.STARTING to setOf(SessionPhase.AI_DRIVING, SessionPhase.ERROR, SessionPhase.STOPPING),
        SessionPhase.AI_DRIVING to setOf(
            SessionPhase.USER_TAKEOVER,
            SessionPhase.AWAITING_USER_INPUT,
            SessionPhase.STOPPING,
            SessionPhase.ERROR,
        ),
        SessionPhase.USER_TAKEOVER to setOf(SessionPhase.AI_DRIVING, SessionPhase.STOPPING, SessionPhase.ERROR),
        SessionPhase.AWAITING_USER_INPUT to setOf(
            SessionPhase.AI_DRIVING,
            SessionPhase.USER_TAKEOVER,
            SessionPhase.STOPPING,
            SessionPhase.ERROR,
        ),
        SessionPhase.STOPPING to setOf(SessionPhase.IDLE, SessionPhase.ERROR),
        SessionPhase.ERROR to setOf(SessionPhase.IDLE, SessionPhase.STARTING),
    )

    fun can(from: SessionPhase, to: SessionPhase): Boolean = to in allowed[from].orEmpty()

    fun require(from: SessionPhase, to: SessionPhase) {
        require(can(from, to)) { "非法会话迁移：$from -> $to" }
    }
}

class IllegalSessionTransition(from: SessionPhase, to: SessionPhase) :
    IllegalStateException("非法会话迁移：$from -> $to")
