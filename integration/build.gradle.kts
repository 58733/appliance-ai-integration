plugins {
    alias(libs.plugins.android.library)
    // AGP 9.x 内置 Kotlin 编译支持，不再应用 org.jetbrains.kotlin.android（与 Fluxhub 实际配置一致）
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.appliance.integration"
    // Glasmio 0.1.6 的 AAR 元数据要求 compileSdk >= 37.1（写法取自 Glasmio 官方 build.gradle.kts）。
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        // 仅库模块设置 targetSdk 无实际意义，保留以便测试清单合并
        testOptions.targetSdk = libs.versions.targetSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)

    // Shizuku 以 compileOnly 接入：集成层不假设宿主一定用 Shizuku；
    // 运行时代理通过反射/可选依赖注入，避免把 Shizuku 强行带入 Fluxhub 的依赖图。
    compileOnly(libs.shizuku.api)

    // 苹果风 UI 补齐层（Maven 依赖，不拷源码）
    api(libs.glasmio.core)
    api(libs.glasmio.glass)
    api(libs.glasmio.ui)
    api(libs.glasmio.scaffold)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
