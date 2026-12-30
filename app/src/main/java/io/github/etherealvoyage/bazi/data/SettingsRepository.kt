package io.github.etherealvoyage.bazi.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SettingsRepository(
    private val store: AtomicByteStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onError: ((Throwable) -> Unit)? = null,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<SettingsLoadState>(SettingsLoadState.Loading)
    val state: StateFlow<SettingsLoadState> = _state.asStateFlow()

    suspend fun loadIfNeeded() {
        mutex.withLock {
            if (_state.value !is SettingsLoadState.Loading) return
            val nextState = try {
                withContext(ioDispatcher) {
                    val bytes = store.readBytesOrNull()
                    if (bytes == null) {
                        // 仅首次无文件时使用默认设置；损坏或新版本绝不静默覆盖。
                        SettingsLoadState.Ready(AppSettings())
                    } else {
                        SettingsLoadState.Ready(SettingsCodec.decode(bytes))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onError?.invoke(e)
                val detail = e.message?.takeIf { it.isNotBlank() } ?: "无法解析或读取文件"
                SettingsLoadState.Failed("读取设置失败：$detail")
            }
            _state.value = nextState
        }
    }

    suspend fun update(value: AppSettings): SaveOutcome = mutex.withLock {
        if (_state.value !is SettingsLoadState.Ready) {
            return SaveOutcome.Failure("设置尚未成功读取，为保留原文件已拒绝写入")
        }
        try {
            withContext(ioDispatcher) {
                val bytes = SettingsCodec.encode(value)
                store.writeBytes(bytes)
                // 仅在落盘成功后更新内存状态，且放在 ioDispatcher 返回取消检查前避免磁盘与内存状态分叉。
                _state.value = SettingsLoadState.Ready(value)
            }
            SaveOutcome.Success(value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError?.invoke(e)
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "写入异常"
            SaveOutcome.Failure("保存设置失败：$detail")
        }
    }
}
