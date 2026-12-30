import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.etherealvoyage.bazi"
    compileSdk {
        // 固定 37.2 基线；AGP 仅声明测试到 37.1 的警告仍须保留，不在此压制或擅自降版。
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.etherealvoyage.bazi"
        minSdk = 31
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        // JBR 25 只用于运行构建工具；应用的 Java/Kotlin 字节码目标仍统一为 17。
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        // 仅从环境变量读取正式签名参数；绝不在源码或仓库中写入任何密钥路径、别名或口令。
        val storeFilePath = System.getenv("BAZI_RELEASE_STORE_FILE").orEmpty()
        val storePasswordValue = System.getenv("BAZI_RELEASE_STORE_PASSWORD").orEmpty()
        val keyAliasValue = System.getenv("BAZI_RELEASE_KEY_ALIAS").orEmpty()
        val keyPasswordValue = System.getenv("BAZI_RELEASE_KEY_PASSWORD").orEmpty()
        val envValues = listOf(storeFilePath, storePasswordValue, keyAliasValue, keyPasswordValue)
        val anySet = envValues.any { it.isNotBlank() }
        val allSet = envValues.all { it.isNotBlank() }

        if (anySet && !allSet) {
            throw GradleException(
                "正式签名环境变量配置不完整：请同时设置 BAZI_RELEASE_STORE_FILE、BAZI_RELEASE_STORE_PASSWORD、BAZI_RELEASE_KEY_ALIAS 与 BAZI_RELEASE_KEY_PASSWORD，或全部留空以构建未签名包。",
            )
        }
        if (allSet) {
            val keystoreFile = file(storeFilePath)
            if (!keystoreFile.isFile) {
                throw GradleException("指定的正式签名密钥库文件不存在，请检查 BAZI_RELEASE_STORE_FILE。")
            }
            create("release") {
                storeFile = keystoreFile
                storePassword = storePasswordValue
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
}
kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}
// 变更依赖后须同时更新编译、运行、lint 和测试配置的锁；只更新运行配置会与编译配置互相冲突。
// release R8 打包与离线复验已于 2026-12-30 通过。
dependencyLocking { lockAllConfigurations() }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.savedstate)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    // 仅启用 JVM 单元测试依赖；Android/Compose 测试与 ui-test-manifest 留待阶段 2b/UI 阶段再接入。
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.coroutines.test)
}
