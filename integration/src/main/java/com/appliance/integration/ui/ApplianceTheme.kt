package com.appliance.integration.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

/**
 * 苹果风主题宿主。
 *
 * 事实：Glasmio 0.1.6 的 glasmio-glass 自带 Backdrop 渲染，无需 Kyant Backdrop 依赖
 * （来源：Glasmio README "Use in an application"）。因此本层直接包 GlasmioTheme，
 * 对需要毛玻璃的页面再套 GlasmioBackdropHost。
 *
 * sampledContent 与 overlayContent 分离：前者是被采样的背景，后者是玻璃控件。
 * 这是 Glasmio API 的硬约束 —— 玻璃控件必须放在 overlayContent，不能放进 sampledContent，
 * 否则玻璃会采样到自身产生反馈环。
 */
@Composable
fun ApplianceTheme(
    modifier: Modifier = Modifier,
    isDark: Boolean? = null,
    content: @Composable () -> Unit,
) {
    if (isDark == null) {
        GlasmioTheme(content = content)
    } else {
        GlasmioTheme(isDark = isDark, content = content)
    }
}

@Composable
fun GlassBackdropScreen(
    modifier: Modifier = Modifier,
    sampledContent: @Composable () -> Unit,
    overlayContent: @Composable () -> Unit,
) {
    GlasmioBackdropHost(
        modifier = modifier.fillMaxSize(),
        sampledContent = { sampledContent() },
        overlayContent = { overlayContent() },
    )
}

/** 便捷的无背景采样占位，供对话页等不需要玻璃采样的场景使用。 */
@Composable
fun GlassSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier) { content() }
}
