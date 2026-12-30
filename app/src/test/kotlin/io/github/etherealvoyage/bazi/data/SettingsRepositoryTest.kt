package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.FortuneStartMethod
import io.github.etherealvoyage.bazi.core.model.ZiHourRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    private class FakeAtomicByteStore(
        initialBytes: ByteArray? = null,
        var failNextWriteWith: Throwable? = null,
        var failNextReadWith: Throwable? = null,
    ) : AtomicByteStore {
        var bytes: ByteArray? = initialBytes?.copyOf()
        var writeCount: Int = 0
        var readCount: Int = 0

        override fun readBytesOrNull(): ByteArray? {
            readCount++
            failNextReadWith?.let {
                failNextReadWith = null
                throw it
            }
            return bytes?.copyOf()
        }

        override fun writeBytes(bytes: ByteArray) {
            writeCount++
            failNextWriteWith?.let {
                failNextWriteWith = null
                throw it
            }
            this.bytes = bytes.copyOf()
        }
    }

    @Test
    fun missingFileInitializesDefaultsWithoutWriting() = runTest {
        val store = FakeAtomicByteStore(initialBytes = null)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        assertIs<SettingsLoadState.Loading>(repo.state.value)
        repo.loadIfNeeded()

        val ready = assertIs<SettingsLoadState.Ready>(repo.state.value)
        assertEquals(ZiHourRule.NEXT_DAY_AT_23, ready.settings.ziHourRule)
        assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, ready.settings.fortuneStartMethod)
        assertEquals(AppearanceMode.SYSTEM, ready.settings.appearanceMode)
        assertEquals(0, store.writeCount)
        assertNull(store.bytes)
    }

    @Test
    fun saveAndReloadRoundTripPreservesAllFieldsAndSchemaVersion() = runTest {
        val store = FakeAtomicByteStore()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val writer = SettingsRepository(store, ioDispatcher = dispatcher)
        writer.loadIfNeeded()

        val custom = AppSettings(
            ziHourRule = ZiHourRule.MIDNIGHT,
            fortuneStartMethod = FortuneStartMethod.CHINA95,
            appearanceMode = AppearanceMode.DARK,
        )
        val outcome = writer.update(custom)
        assertIs<SaveOutcome.Success>(outcome)
        assertEquals(custom, outcome.settings)
        assertEquals(custom, assertIs<SettingsLoadState.Ready>(writer.state.value).settings)

        val savedText = assertNotNull(store.bytes).decodeToString()
        assertTrue(savedText.contains("\"schemaVersion\":1"), "JSON 应显式写出 schemaVersion:1，实际：$savedText")
        assertTrue(savedText.contains("\"ziHourRule\":\"MIDNIGHT\""))
        assertTrue(savedText.contains("\"fortuneStartMethod\":\"CHINA95\""))
        assertTrue(savedText.contains("\"appearanceMode\":\"DARK\""))
        assertTrue(savedText.contains("\"visualStyle\":\"SONG_PORCELAIN\""))
        assertTrue(savedText.contains("\"reduceTransparency\":false"))
        assertTrue(savedText.contains("\"gentleMotion\":false"))

        val reader = SettingsRepository(store, ioDispatcher = dispatcher)
        reader.loadIfNeeded()
        assertEquals(custom, assertIs<SettingsLoadState.Ready>(reader.state.value).settings)
    }

    @Test
    fun corruptedJsonFailsAndRefusesOverwrite() = runTest {
        val raw = "{not valid json".toByteArray(Charsets.UTF_8)
        val store = FakeAtomicByteStore(initialBytes = raw)
        var capturedError: Throwable? = null
        val repo = SettingsRepository(
            store = store,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            onError = { capturedError = it },
        )

        repo.loadIfNeeded()
        assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertNotNull(capturedError)

        val updateOutcome = repo.update(AppSettings(appearanceMode = AppearanceMode.LIGHT))
        assertIs<SaveOutcome.Failure>(updateOutcome)
        assertEquals(0, store.writeCount)
        assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun invalidUtf8FailsAndRefusesOverwrite() = runTest {
        val raw = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x80.toByte())
        val store = FakeAtomicByteStore(initialBytes = raw)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
        assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun higherSchemaVersionFailsAndRefusesOverwrite() = runTest {
        val raw = """
            {"schemaVersion":2,"ziHourRule":"NEXT_DAY_AT_23","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"SYSTEM"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store = FakeAtomicByteStore(initialBytes = raw)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        val failed = assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertTrue(failed.reason.contains("2"))

        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
        assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun missingSchemaVersionOrUnknownFieldFailsAndRefusesOverwrite() = runTest {
        val missingVersion = """
            {"ziHourRule":"NEXT_DAY_AT_23","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"SYSTEM"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store1 = FakeAtomicByteStore(initialBytes = missingVersion)
        val repo1 = SettingsRepository(store1, ioDispatcher = StandardTestDispatcher(testScheduler))
        repo1.loadIfNeeded()
        assertIs<SettingsLoadState.Failed>(repo1.state.value)
        assertIs<SaveOutcome.Failure>(repo1.update(AppSettings()))
        assertEquals(0, store1.writeCount)
        assertTrue(missingVersion.contentEquals(assertNotNull(store1.bytes)))

        val unknownField = """
            {"schemaVersion":1,"ziHourRule":"NEXT_DAY_AT_23","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"SYSTEM","extra":true}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store2 = FakeAtomicByteStore(initialBytes = unknownField)
        val repo2 = SettingsRepository(store2, ioDispatcher = StandardTestDispatcher(testScheduler))
        repo2.loadIfNeeded()
        assertIs<SettingsLoadState.Failed>(repo2.state.value)
        assertIs<SaveOutcome.Failure>(repo2.update(AppSettings()))
        assertEquals(0, store2.writeCount)
        assertTrue(unknownField.contentEquals(assertNotNull(store2.bytes)))
    }

    @Test
    fun unknownEnumIdFailsAndRefusesOverwrite() = runTest {
        val raw = """
            {"schemaVersion":1,"ziHourRule":"UNKNOWN_RULE","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"SYSTEM"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store = FakeAtomicByteStore(initialBytes = raw)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
        assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun failedWriteKeepsPreviousStateAndStoredBytes() = runTest {
        val original = AppSettings(
            ziHourRule = ZiHourRule.NEXT_DAY_AT_23,
            fortuneStartMethod = FortuneStartMethod.MINUTE,
            appearanceMode = AppearanceMode.LIGHT,
        )
        val originalBytes = SettingsCodec.encode(original)
        val store = FakeAtomicByteStore(initialBytes = originalBytes)
        var capturedError: Throwable? = null
        val repo = SettingsRepository(
            store = store,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            onError = { capturedError = it },
        )
        repo.loadIfNeeded()
        assertEquals(original, assertIs<SettingsLoadState.Ready>(repo.state.value).settings)

        store.failNextWriteWith = IOException("磁盘已满")
        val attempted = original.copy(ziHourRule = ZiHourRule.MIDNIGHT, appearanceMode = AppearanceMode.DARK)
        val outcome = repo.update(attempted)

        val failure = assertIs<SaveOutcome.Failure>(outcome)
        assertTrue(failure.reason.contains("磁盘已满"))
        assertIs<IOException>(capturedError)
        assertEquals(original, assertIs<SettingsLoadState.Ready>(repo.state.value).settings)
        assertTrue(originalBytes.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun updateWhileLoadingRefusedWithoutWriting() = runTest {
        val store = FakeAtomicByteStore()
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        assertIs<SettingsLoadState.Loading>(repo.state.value)
        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
    }

    @Test
    fun loadIfNeededIsIdempotentOnceResolved() = runTest {
        val store = FakeAtomicByteStore()
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        repo.loadIfNeeded()
        assertEquals(1, store.readCount)
    }

    @Test
    fun legacySettingsWithNonTraditionalMethodStillLoadsAndForcesTraditionalSeconds() = runTest {
        val legacyJson = """
            {"schemaVersion":1,"ziHourRule":"MIDNIGHT","fortuneStartMethod":"CHINA95","appearanceMode":"DARK"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store = FakeAtomicByteStore(initialBytes = legacyJson)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        val ready = assertIs<SettingsLoadState.Ready>(repo.state.value)
        assertEquals(ZiHourRule.MIDNIGHT, ready.settings.ziHourRule)
        assertEquals(AppearanceMode.DARK, ready.settings.appearanceMode)
        // 计算设置固定按传统按秒折算
        assertEquals(FortuneStartMethod.TRADITIONAL_SECONDS, ready.settings.toCalculationSettings().fortuneStartMethod)
    }

    @Test
    fun legacySettingsWithMistFrostOrWithoutVisualFieldsFallBackCleanly() = runTest {
        val legacyNoVisual = """
            {"schemaVersion":1,"ziHourRule":"NEXT_DAY_AT_23","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"LIGHT"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store1 = FakeAtomicByteStore(initialBytes = legacyNoVisual)
        val repo1 = SettingsRepository(store1, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo1.loadIfNeeded()
        val ready1 = assertIs<SettingsLoadState.Ready>(repo1.state.value)
        assertEquals(AppearanceMode.LIGHT, ready1.settings.appearanceMode)
        assertEquals(0, store1.writeCount)

        val legacyMistFrost = """
            {"schemaVersion":1,"ziHourRule":"MIDNIGHT","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"DARK","visualStyle":"MIST_FROST","reduceTransparency":true,"gentleMotion":true}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store2 = FakeAtomicByteStore(initialBytes = legacyMistFrost)
        val repo2 = SettingsRepository(store2, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo2.loadIfNeeded()
        val ready2 = assertIs<SettingsLoadState.Ready>(repo2.state.value)
        assertEquals(ZiHourRule.MIDNIGHT, ready2.settings.ziHourRule)
        assertEquals(AppearanceMode.DARK, ready2.settings.appearanceMode)
        assertEquals(0, store2.writeCount)
    }

    @Test
    fun unknownVisualStyleFailsAndRefusesOverwrite() = runTest {
        val raw = """
            {"schemaVersion":1,"ziHourRule":"NEXT_DAY_AT_23","fortuneStartMethod":"TRADITIONAL_SECONDS","appearanceMode":"SYSTEM","visualStyle":"NEON_SLOP"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val store = FakeAtomicByteStore(initialBytes = raw)
        val repo = SettingsRepository(store, ioDispatcher = StandardTestDispatcher(testScheduler))

        repo.loadIfNeeded()
        val failed = assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertTrue(failed.reason.contains("NEON_SLOP"))
        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
        assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
    }

    @Test
    fun readIoFailureReportsErrorAndTransitionsToFailed() = runTest {
        val store = FakeAtomicByteStore(failNextReadWith = IOException("读取磁盘失败"))
        var capturedError: Throwable? = null
        val repo = SettingsRepository(
            store = store,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            onError = { capturedError = it },
        )

        repo.loadIfNeeded()
        val failed = assertIs<SettingsLoadState.Failed>(repo.state.value)
        assertTrue(failed.reason.contains("读取磁盘失败"))
        assertIs<IOException>(capturedError)
        assertIs<SaveOutcome.Failure>(repo.update(AppSettings()))
        assertEquals(0, store.writeCount)
    }
}
