package io.github.etherealvoyage.bazi

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.etherealvoyage.bazi.core.BaziEngine
import io.github.etherealvoyage.bazi.core.DefaultBaziEngine
import io.github.etherealvoyage.bazi.data.AndroidAtomicFileStore
import io.github.etherealvoyage.bazi.data.PlaceRepository
import io.github.etherealvoyage.bazi.data.ProfileRepository
import io.github.etherealvoyage.bazi.data.SettingsRepository
import io.github.etherealvoyage.bazi.ui.AppViewModel
import io.github.etherealvoyage.bazi.ui.ArchiveViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File

// 手动单例容器：只保存 applicationContext，禁止持有 Activity 引用。
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    // 首次真正排盘时才创建核心实例，不在冷启动路径初始化历法。
    val baziEngine: BaziEngine by lazy { DefaultBaziEngine() }

    val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(
            store = AndroidAtomicFileStore { File(appContext.filesDir, "settings.json") },
            ioDispatcher = ioDispatcher,
            onError = { error -> Log.e("BaziApp", "设置读写失败", error) },
        )
    }

    // 离线地区库懒加载：首次打开地区面板或解析导入时才读取 assets。
    val placeRepository: PlaceRepository by lazy {
        PlaceRepository(
            assetOpener = {
                try {
                    appContext.assets.open("places/places_v1.tsv")
                } catch (_: java.io.FileNotFoundException) {
                    appContext.assets.open("places/places_v1.tsv.gz")
                }
            },
            ioDispatcher = ioDispatcher,
            onError = { error -> Log.e("BaziApp", "地区库读取失败", error) },
        )
    }

    // 本地原子档案库（仅存原始输入，不存计算结果）。
    val profileRepository: ProfileRepository by lazy {
        ProfileRepository(
            store = AndroidAtomicFileStore { File(appContext.filesDir, "profiles.json") },
            ioDispatcher = ioDispatcher,
            onError = { error -> Log.e("BaziApp", "档案读写失败", error) },
        )
    }

    val viewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            AppViewModel(
                baziEngineProvider = { baziEngine },
                settingsRepository = settingsRepository,
                savedStateHandle = createSavedStateHandle(),
                placeRepository = placeRepository,
                defaultDispatcher = defaultDispatcher,
                onCalculationError = { error -> Log.e("BaziApp", "排盘计算发生未预期异常", error) },
            )
        }
        initializer {
            ArchiveViewModel(
                profileRepository = profileRepository,
                placeRepository = placeRepository,
                ioDispatcher = ioDispatcher,
            )
        }
    }
}
