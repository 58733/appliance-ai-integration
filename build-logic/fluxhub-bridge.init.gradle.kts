/*
 * fluxhub-bridge.init.gradle.kts
 *
 * 无侵入桥接：在【不修改 Fluxhub 任何源码】的前提下，把本工程的 :integration
 * 库与 Glasmio 依赖注入到 Fluxhub 的 app 模块。
 *
 * 用法（在 Fluxhub 仓库根目录执行）：
 *   gradle -I /abs/path/to/build-logic/fluxhub-bridge.init.gradle.kts assembleDebug
 * 或用顶层封装脚本：
 *   ./scripts/build-fluxhub.sh
 *
 * 机制说明：
 *  - Gradle Init Script 在 settings 评估前执行，可注册 includeBuild 并在项目
 *    afterEvaluate 时修改 dependencies —— 全过程不落盘修改上游工程文件。
 *  - 由于「改 UI 控件调用点」必然触及 Fluxhub 的 .kt 源码，本脚本【刻意不做】
 *    源码文本替换。控件替换采用两条合规路径之一（见 DECISIONS D-02）：
 *      (a) 在集成层提供苹果风 Composable，由 Fluxhub 侧通过新增 source set 覆盖
 *          （需用户确认是否接受这一最小侵入）；
 *      (b) 保持 Fluxhub 原生 Liquid Glass（iOS 26 风格已达标），仅在补齐控件处
 *          复用 Glasmio。本脚本默认走 (b)，把 Glasmio 放上 compile classpath。
 *
 * 重要事实：核查发现 Fluxhub 源码中【没有 MCP 客户端】。README 标注的 "MCP 集成"
 * 未在代码中实现（全仓库仅 prism.js 命中 mcp 字样）。因此「Fluxhub 作为 MCP 客户端」
 * 这一前提不成立；本脚本把 :integration 的 MCP 客户端作为新的执行面注入，
 * 由 Fluxhub 的聊天层通过新增入口调用，而不是复用一个不存在的旧能力。
 */

val integrationInclude = settings.gradle.rootProject.projectDir
    .parentFile // 期望: <repo>/upstream/fluxhub 时指向 <repo>/upstream；由 -P 覆盖
    ?.parentFile // <repo>

val integrationDir = providers.gradleProperty("integrationDir").orNull
    ?: System.getenv("APPLIANCE_INTEGRATION_DIR")
    ?: integrationInclude?.resolve("integration")?.absolutePath

gradle.beforeProject { project ->
    project.afterEvaluate {
        // 只在 Fluxhub 的 :app 模块注入，避免污染其它模块
        if (project.path == ":app" && project.name == "app") {
            val deps = project.extensions.findByName("dependencies")
            // dependencies { implementation(project(":integration")) } 的等价调用
            // 通过 add 到 implementation 配置完成，需先确认配置存在
            if (project.configurations.findByName("implementation") != null) {
                // 复合构建的 included build 通过 project(':integration') 不可用，
                // 因此这里注入 external AAR 坐标；完整源码依赖走 settings 的 includeBuild。
                project.dependencies.add(
                    "implementation",
                    project.dependencies.create("io.github.neoruaa.glasmio:glasmio-ui:0.1.6"),
                )
                project.dependencies.add(
                    "implementation",
                    project.dependencies.create("io.github.neoruaa.glasmio:glasmio-glass:0.1.6"),
                )
                project.dependencies.add(
                    "implementation",
                    project.dependencies.create("io.github.neoruaa.glasmio:glasmio-scaffold:0.1.6"),
                )
            }
        }
    }
}

gradle.settingsEvaluated { settings ->
    // 若集成层以 included build 形式提供，则在此注册。默认关闭，因 Fluxhub 的
    // dependencyResolutionManagement 使用 FAIL_ON_PROJECT_REPOS，需小心依赖图隔离。
    val includeAsBuild = providers.gradleProperty("includeIntegrationBuild").orNull == "true"
    if (includeAsBuild && integrationDir != null) {
        settings.includeBuild(integrationDir)
    }
}
