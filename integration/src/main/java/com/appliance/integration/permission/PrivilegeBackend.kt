package com.appliance.integration.permission

import com.appliance.integration.mcp.ScreenToolGateway

/**
 * 权限后端抽象，对齐 OpenCyvis 的 PrivilegeBackend 设计（事实来源：OpenCyvis README Architecture）。
 *
 * 两种后端：
 *  - [AdbBackend]：通过 ADB shell / 无线调试，对应 dsh-go-second-screen 的默认路径。
 *    硬门槛：com.android.shell 必须拥有 ADD_TRUSTED_DISPLAY，否则无法建屏。
 *  - [ShizukuBackend]：通过 Shizuku 授权，免无线配对，OpenCyvis 标准模式支持。
 *
 * 集成层不自行实现系统级调用：所有能力探测归约为「能否成功调用网关工具」。
 * 具体授予流程由宿主 UI 引导用户完成，避免本库请求越权清单权限。
 */
interface PrivilegeBackend {
    val kind: Kind
    suspend fun probe(): ProbeResult

    enum class Kind { ADB, SHIZUKU, UNKNOWN }

    data class ProbeResult(
        val available: Boolean,
        val trustedDisplay: Boolean?,
        val detail: String,
    )
}

/**
 * 通过网关实际建一块屏来验证权限，而不是读取系统属性猜测。
 *
 * 注意幂等：vdisplay_start 重复调用由 daemon 侧去重；这里额外用固定幂等键，
 * 避免探针本身在链路重试时建出多块屏。
 */
class GatewayProbeBackend(
    override val kind: PrivilegeBackend.Kind,
    private val gateway: ScreenToolGateway,
) : PrivilegeBackend {

    override suspend fun probe(): PrivilegeBackend.ProbeResult {
        val result = gateway.startDisplay(key = "preflight:vdisplay-start")
        if (!result.ok) {
            val hint = result.text.ifBlank { "上游未返回原因" }
            return PrivilegeBackend.ProbeResult(
                available = false,
                trustedDisplay = null,
                detail = "建屏失败：$hint（若为 ADD_TRUSTED_DISPLAY 缺失，需换设备或改用 Shizuku 后端）",
            )
        }
        val status = gateway.displayStatus(key = "preflight:vdisplay-status")
        return PrivilegeBackend.ProbeResult(
            available = status.ok,
            trustedDisplay = status.ok,
            detail = status.text.take(500),
        )
    }
}

/**
 * 设备能力前置检查聚合结果。所有字段默认未知（null/UNKNOWN），
 * 只有实际探测通过才置为确认值 —— 符合「未提供材料不推成不存在」。
 */
data class PreflightReport(
    val backend: PrivilegeBackend.ProbeResult,
    val addTrustedDisplayGranted: Boolean? = null,
    val isArm64: Boolean? = null,
    val kernelAtLeast513: Boolean? = null,
    val memoryAtLeast8Gb: Boolean? = null,
    val storageAtLeast50Gb: Boolean? = null,
    val idroidInstalled: Boolean? = null,
    val idroidLockScreenAvailable: Boolean = false, // iDroid README: there is no lock screen yet
) {
    val canAttemptIntegration: Boolean
        get() = backend.available && addTrustedDisplayGranted == true && isArm64 == true && idroidInstalled == true
}
