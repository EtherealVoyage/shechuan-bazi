package io.github.etherealvoyage.bazi

import android.app.Application

// 延迟创建依赖容器，避免冷启动时提前实例化历法核心。
class BaziApplication : Application() {
    val container: AppContainer by lazy { AppContainer(applicationContext) }
}
