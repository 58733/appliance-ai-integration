pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

/*
 * 编排根工程只包含本仓库自研的胶水库 :integration。
 * 五个上游项目不在此 include —— 它们通过 upstream/ 下的 git submodule 固定 commit 引用，
 * 由 init.d/fluxhub-bridge.init.gradle.kts 在构建 Fluxhub 时无侵入注入 :integration 与
 * Glasmio 依赖。这样做是为了满足「不改上游源码、不拷贝上游代码」两条硬约束。
 */
rootProject.name = "appliance-integration"
include(":integration")
