package com.appliance.integration.input

/**
 * 输入坐标映射。
 *
 * 三层坐标系必须区分清楚（见 CONTRACTS.md §4）：
 *  1. 归一化坐标 nx/ny ∈ [0,1]：AI 从 vdisplay_text 的 OCR 结果拿到，与分辨率无关。
 *  2. 虚拟屏像素坐标 (px, py)：vdisplay_input 接受，取决于虚拟屏尺寸。
 *  3. iDroid 显示区域：iOS 画面在虚拟屏中可能有刘海/边距裁剪，需二次映射。
 *
 * 本类只做 (1)→(2)，并保留 (2)→(3) 的扩展钩子 [insets]。iDroid 的实际偏移量
 * 属于未验证项（RISKS R-03），默认零偏移，设备实测后再注入。
 */
data class DisplayInsets(
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val contentWidth: (Int) -> Int get() = { screenWidth -> (screenWidth - left - right).coerceAtLeast(1) }
    val contentHeight: (Int) -> Int get() = { screenHeight -> (screenHeight - top - bottom).coerceAtLeast(1) }
}

class CoordinateMapper(
    var screenWidth: Int = 720,
    var screenHeight: Int = 1280,
    var insets: DisplayInsets = DisplayInsets(),
) {
    init {
        require(screenWidth > 0 && screenHeight > 0) { "虚拟屏尺寸必须为正" }
    }

    fun toPixels(nx: Float, ny: Float): PointPx {
        require(nx in 0f..1f && ny in 0f..1f) { "归一化坐标越界：nx=$nx ny=$ny" }
        val cw = insets.contentWidth(screenWidth)
        val ch = insets.contentHeight(screenHeight)
        return PointPx(
            x = insets.left + (nx * cw).toInt(),
            y = insets.top + (ny * ch).toInt(),
        )
    }

    fun toNormalized(px: Int, py: Int): NormalizedPoint {
        val cw = insets.contentWidth(screenWidth)
        val ch = insets.contentHeight(screenHeight)
        return NormalizedPoint(
            nx = ((px - insets.left).toFloat() / cw).coerceIn(0f, 1f),
            ny = ((py - insets.top).toFloat() / ch).coerceIn(0f, 1f),
        )
    }

    data class PointPx(val x: Int, val y: Int)
    data class NormalizedPoint(val nx: Float, val ny: Float)
}
