buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // AGP 内置版本低于定稿基线，在此统一提升；app 不再叠加 org.jetbrains.kotlin.android。
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
