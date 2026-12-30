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

class ProfileRepository(
    private val store: AtomicByteStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onError: ((Throwable) -> Unit)? = null,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<ProfilesLoadState>(ProfilesLoadState.Loading)
    val state: StateFlow<ProfilesLoadState> = _state.asStateFlow()

    suspend fun loadIfNeeded() {
        mutex.withLock {
            if (_state.value !is ProfilesLoadState.Loading) return
            val next = try {
                withContext(ioDispatcher) {
                    val bytes = store.readBytesOrNull()
                    if (bytes == null) {
                        // 仅首次无文件时视为空库；损坏或高版本文件绝不静默覆盖。
                        ProfilesLoadState.Ready(emptyList())
                    } else {
                        ProfilesLoadState.Ready(ProfileJsonCodec.decode(bytes))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onError?.invoke(e)
                val detail = e.message?.takeIf { it.isNotBlank() } ?: "无法解析档案文件"
                ProfilesLoadState.Failed("读取档案失败：$detail")
            }
            _state.value = next
        }
    }

    suspend fun saveProfile(profile: BirthProfile): ProfileSaveOutcome = mutex.withLock {
        val ready = _state.value as? ProfilesLoadState.Ready
            ?: return ProfileSaveOutcome.Failure("档案库尚未成功读取，为保留原文件已拒绝写入")
        val existingIdx = ready.profiles.indexOfFirst { it.id == profile.id }
        val updated = if (existingIdx >= 0) {
            ready.profiles.toMutableList().apply { set(existingIdx, profile) }
        } else {
            listOf(profile) + ready.profiles
        }
        return try {
            withContext(ioDispatcher) {
                val bytes = ProfileJsonCodec.encode(updated)
                store.writeBytes(bytes)
                _state.value = ProfilesLoadState.Ready(updated)
            }
            ProfileSaveOutcome.Success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError?.invoke(e)
            ProfileSaveOutcome.Failure("保存档案失败：${e.message ?: "写入异常"}")
        }
    }

    suspend fun deleteProfile(profileId: String): Boolean = mutex.withLock {
        val ready = _state.value as? ProfilesLoadState.Ready ?: return false
        val updated = ready.profiles.filterNot { it.id == profileId }
        if (updated.size == ready.profiles.size) return false
        return try {
            withContext(ioDispatcher) {
                val bytes = ProfileJsonCodec.encode(updated)
                store.writeBytes(bytes)
                _state.value = ProfilesLoadState.Ready(updated)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError?.invoke(e)
            false
        }
    }

    suspend fun importProfiles(
        incoming: List<BirthProfile>,
        strategy: ImportConflictStrategy,
    ): ProfileImportOutcome = mutex.withLock {
        val ready = _state.value as? ProfilesLoadState.Ready
            ?: return ProfileImportOutcome(0, 0, 0, "档案库尚未成功读取，已拒绝导入")
        val merged = ready.profiles.toMutableList()
        val indexById = HashMap<String, Int>(merged.size)
        merged.forEachIndexed { i, p -> indexById[p.id] = i }

        var imported = 0
        var overwritten = 0
        var skipped = 0

        for (item in incoming) {
            val existingIdx = indexById[item.id]
            if (existingIdx != null) {
                if (strategy == ImportConflictStrategy.OVERWRITE_EXISTING) {
                    merged[existingIdx] = item
                    overwritten++
                } else {
                    skipped++
                }
            } else {
                indexById[item.id] = merged.size
                merged += item
                imported++
            }
        }

        val sorted = merged.sortedByDescending { it.updatedAtEpochMs }
        return try {
            withContext(ioDispatcher) {
                if (imported > 0 || overwritten > 0) {
                    val bytes = ProfileJsonCodec.encode(sorted)
                    store.writeBytes(bytes)
                    _state.value = ProfilesLoadState.Ready(sorted)
                }
            }
            ProfileImportOutcome(imported, overwritten, skipped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError?.invoke(e)
            ProfileImportOutcome(0, 0, 0, "写入档案库失败：${e.message ?: "磁盘异常"}")
        }
    }
}
