package com.appliance.integration.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appliance.integration.session.Controller
import com.appliance.integration.session.SessionPhase
import com.appliance.integration.session.SessionSnapshot
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

/**
 * 悬浮窗/内嵌预览里的「旁观 + 接管」控制条。全部使用 Glasmio 控件，
 * 不残留 Material 风格按钮 —— 满足硬约束 4。
 */
@Composable
fun TakeoverBar(
    snapshot: SessionSnapshot,
    autoHandBack: Boolean,
    onAutoHandBackChange: (Boolean) -> Unit,
    onTakeover: () -> Unit,
    onHandBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = phaseLabel(snapshot.phase),
                style = GlasmioTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Text(
            text = controllerLabel(snapshot.controller),
            style = GlasmioTheme.typography.bodyLarge,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlasmioButton(
                onClick = onTakeover,
                enabled = snapshot.phase == SessionPhase.AI_DRIVING ||
                    snapshot.phase == SessionPhase.AWAITING_USER_INPUT,
                modifier = Modifier.weight(1f),
            ) {
                Text("我来操作")
            }
            GlasmioButton(
                onClick = onHandBack,
                enabled = snapshot.phase == SessionPhase.USER_TAKEOVER ||
                    snapshot.phase == SessionPhase.AWAITING_USER_INPUT,
                modifier = Modifier.weight(1f),
            ) {
                Text("交还 AI")
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "离开界面自动交还",
                style = GlasmioTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            GlasmioSwitch(
                checked = autoHandBack,
                onCheckedChange = onAutoHandBackChange,
            )
        }

        snapshot.lastError?.let { err ->
            Text(
                text = "错误：$err",
                style = GlasmioTheme.typography.bodySmall,
            )
        }
    }
}

private fun phaseLabel(phase: SessionPhase): String = when (phase) {
    SessionPhase.IDLE -> "未启动"
    SessionPhase.STARTING -> "正在启动 iOS 虚拟手机"
    SessionPhase.AI_DRIVING -> "AI 正在操作"
    SessionPhase.USER_TAKEOVER -> "你正在操作"
    SessionPhase.AWAITING_USER_INPUT -> "等待你输入"
    SessionPhase.STOPPING -> "正在关闭"
    SessionPhase.ERROR -> "出错"
}

private fun controllerLabel(controller: Controller): String = when (controller) {
    Controller.NONE -> "当前无控制权"
    Controller.AI -> "控制权：AI"
    Controller.USER -> "控制权：你"
}
