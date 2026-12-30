import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        // 除了生成 17 字节码，也限制可见 JDK API，避免电脑 JBR 25 编过却引用到高版本接口。
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}
// 核心独立于 Android 构建和设备，电脑端测试使用同一组锁定的历法依赖。
dependencyLocking { lockAllConfigurations() }

dependencies {
    implementation(libs.tyme4j)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit)
}
