package com.appliance.integration.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 一块后台虚拟屏会话。持有 phase / controller，并把所有状态变更收敛到 [mutex] 内。
 *
 * 幂等约定（与 CONTRACTS.md §3 对齐）：
 *  - [start] 对同一 targetPackage 幂等：已在 STARTING/AI_DRIVING/USER_TAKEOVER/AWAITING_USER_INPUT
 *    且目标包相同时直接返回当前快照，不重复建屏。
 *  - 已在 USER_TAKEOVER 时 [start] 不会把控制权抢回 AI —— 这是硬约束，不是可选优化。
 *  - [takeover] / [handBack] 天然幂等：重复调用返回同一快照。
 *  - 与网关交互的幂等键由调用方（[TaskOrchestrator]）按业务意图生成，本类不自行杜撰。
 */
class DisplaySession(
    val targetPackage: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val _snapshot = MutableStateFlow(
        SessionSnapshot(SessionPhase.IDLE, Controller.NONE, null, targetPackage, null, clock()),
    )
    val snapshot: StateFlow<SessionSnapshot> = _snapshot.asStateFlow()

    /** 当前是否允许 AI 下发输入。用户接管或等待输入时一律拒绝。 */
    val aiMayDrive: Boolean
        get() = _snapshot.value.phase == SessionPhase.AI_DRIVING &&
            _snapshot.value.controller == Controller.AI

    suspend fun start(): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        when (cur.phase) {
            SessionPhase.STARTING,
            SessionPhase.AI_DRIVING,
            SessionPhase.USER_TAKEOVER,
            SessionPhase.AWAITING_USER_INPUT,
            -> cur // 幂等：不重复建屏，也不抢控制权

            SessionPhase.IDLE, SessionPhase.ERROR -> {
                transition(SessionPhase.STARTING, Controller.NONE)
                // 真实建屏由 Orchestrator 调用 gateway；此处只推进本地状态，
                // 失败时由 Orchestrator 调 [markError] 落到 ERROR。
                transition(SessionPhase.AI_DRIVING, Controller.AI)
            }

            SessionPhase.STOPPING -> throw IllegalSessionTransition(SessionPhase.STOPPING, SessionPhase.STARTING)
        }
    }

    suspend fun attachScreen(screenId: String): SessionSnapshot = mutex.withLock {
        _snapshot.value.copy(screenId = screenId, updatedAtMs = clock()).also { _snapshot.value = it }
    }

    /** 用户从聊天界面切入虚拟屏。幂等。 */
    suspend fun takeover(): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        when (cur.phase) {
            SessionPhase.USER_TAKEOVER -> cur
            SessionPhase.IDLE, SessionPhase.STARTING, SessionPhase.STOPPING -> {
                throw IllegalSessionTransition(cur.phase, SessionPhase.USER_TAKEOVER)
            }
            else -> {
                SessionTransitions.require(cur.phase, SessionPhase.USER_TAKEOVER)
                transition(SessionPhase.USER_TAKEOVER, Controller.USER)
            }
        }
    }

    /** 用户交还给 AI。幂等。 */
    suspend fun handBack(): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        when (cur.phase) {
            SessionPhase.AI_DRIVING -> cur
            SessionPhase.USER_TAKEOVER, SessionPhase.AWAITING_USER_INPUT -> {
                SessionTransitions.require(cur.phase, SessionPhase.AI_DRIVING)
                transition(SessionPhase.AI_DRIVING, Controller.AI)
            }
            else -> throw IllegalSessionTransition(cur.phase, SessionPhase.AI_DRIVING)
        }
    }

    /** AI 遇到登录/验证码时主动请求用户介入。 */
    suspend fun requestUserInput(): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        SessionTransitions.require(cur.phase, SessionPhase.AWAITING_USER_INPUT)
        transition(SessionPhase.AWAITING_USER_INPUT, Controller.USER)
    }

    suspend fun markError(message: String): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        if (cur.phase == SessionPhase.ERROR) return@withLock cur
        SessionTransitions.require(cur.phase, SessionPhase.ERROR)
        transition(SessionPhase.ERROR, Controller.NONE, message)
    }

    suspend fun stop(): SessionSnapshot = mutex.withLock {
        val cur = _snapshot.value
        when (cur.phase) {
            SessionPhase.IDLE -> cur
            SessionPhase.STOPPING -> cur
            else -> {
                SessionTransitions.require(cur.phase, SessionPhase.STOPPING)
                transition(SessionPhase.STOPPING, Controller.NONE)
                transition(SessionPhase.IDLE, Controller.NONE)
            }
        }
    }

    private fun transition(to: SessionPhase, controller: Controller, error: String? = null): SessionSnapshot {
        SessionTransitions.require(_snapshot.value.phase, to)
        val next = _snapshot.value.copy(
            phase = to,
            controller = controller,
            lastError = if (to == SessionPhase.ERROR) error else null,
            updatedAtMs = clock(),
        )
        _snapshot.value = next
        return next
    }
}
