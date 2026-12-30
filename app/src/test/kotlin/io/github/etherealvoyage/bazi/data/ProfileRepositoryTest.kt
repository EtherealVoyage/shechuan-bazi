package io.github.etherealvoyage.bazi.data

import io.github.etherealvoyage.bazi.core.model.Gender
import io.github.etherealvoyage.bazi.core.model.TimeZoneSpec
import io.github.etherealvoyage.bazi.ui.CalendarMode
import io.github.etherealvoyage.bazi.ui.PlaceMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRepositoryTest {

    private class FakeStore(initialBytes: ByteArray? = null) : AtomicByteStore {
        var bytes: ByteArray? = initialBytes?.copyOf()
        var writeCount: Int = 0
        override fun readBytesOrNull(): ByteArray? = bytes?.copyOf()
        override fun writeBytes(bytes: ByteArray) {
            writeCount++
            this.bytes = bytes.copyOf()
        }
    }

    private fun sample(id: String, name: String, tags: List<String> = listOf("家人"), updated: Long = 1000L) =
        BirthProfile(
            id = id,
            name = name,
            gender = Gender.MALE,
            calendarMode = CalendarMode.SOLAR,
            year = 2000,
            month = 6,
            day = 15,
            leapMonth = false,
            hour = 10,
            minute = 30,
            placeMode = PlaceMode.SELECT_PLACE,
            placeId = "cn:420100",
            placeName = "武汉市",
            placeAdminPath = "湖北省/武汉市",
            longitude = BigDecimal("114.2991"),
            timeZone = TimeZoneSpec.ChinaMainlandUtc8,
            daylightSaving = false,
            dstOverride = null,
            tags = tags,
            note = "测试备注",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = updated,
        )

    @Test
    fun missingFileInitializesEmptyWithoutWriting() = runTest {
        val store = FakeStore()
        val repo = ProfileRepository(store, StandardTestDispatcher(testScheduler))
        repo.loadIfNeeded()
        val ready = assertIs<ProfilesLoadState.Ready>(repo.state.value)
        assertTrue(ready.profiles.isEmpty())
        assertEquals(0, store.writeCount)
        assertNull(store.bytes)
    }

    @Test
    fun saveUpdateDeleteRoundTripWorks() = runTest {
        val store = FakeStore()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val writer = ProfileRepository(store, dispatcher)
        writer.loadIfNeeded()

        val p1 = sample("id-1", "张三")
        assertIs<ProfileSaveOutcome.Success>(writer.saveProfile(p1))
        val p1Updated = p1.copy(name = "张三丰", updatedAtEpochMs = 2000L)
        assertIs<ProfileSaveOutcome.Success>(writer.saveProfile(p1Updated))

        val reader = ProfileRepository(store, dispatcher)
        reader.loadIfNeeded()
        val list = assertIs<ProfilesLoadState.Ready>(reader.state.value).profiles
        assertEquals(1, list.size)
        assertEquals("张三丰", list.single().name)

        assertTrue(reader.deleteProfile("id-1"))
        assertFalse(reader.deleteProfile("id-missing"))
        assertTrue(assertIs<ProfilesLoadState.Ready>(reader.state.value).profiles.isEmpty())
    }

    @Test
    fun corruptedHigherVersionMissingSchemaAndDuplicateIdRefuseOverwrite() = runTest {
        val cases = listOf(
            "{bad json".toByteArray(Charsets.UTF_8),
            byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x80.toByte()),
            """{"schemaVersion":2,"profiles":[]}""".toByteArray(Charsets.UTF_8),
            """{"profiles":[]}""".toByteArray(Charsets.UTF_8),
            """{"schemaVersion":1,"profiles":[],"extra":true}""".toByteArray(Charsets.UTF_8),
            ProfileJsonCodec.encode(listOf(sample("dup-id", "甲"), sample("dup-id", "乙"))),
        )
        for (raw in cases) {
            val store = FakeStore(raw)
            val repo = ProfileRepository(store, StandardTestDispatcher(testScheduler))
            repo.loadIfNeeded()
            assertIs<ProfilesLoadState.Failed>(repo.state.value)
            assertIs<ProfileSaveOutcome.Failure>(repo.saveProfile(sample("id-x", "X")))
            assertEquals(0, store.writeCount)
            assertTrue(raw.contentEquals(assertNotNull(store.bytes)))
        }
    }

    @Test
    fun importSupportsSkipExistingAndOverwriteExistingStrategies() = runTest {
        val store = FakeStore()
        val repo = ProfileRepository(store, StandardTestDispatcher(testScheduler))
        repo.loadIfNeeded()
        repo.saveProfile(sample("id-1", "本地原版", updated = 1000L))

        val incoming = listOf(
            sample("id-1", "备份新版", updated = 3000L),
            sample("id-2", "新增档案", updated = 2000L),
        )

        val skipOutcome = repo.importProfiles(incoming, ImportConflictStrategy.SKIP_EXISTING)
        assertNull(skipOutcome.error)
        assertEquals(1, skipOutcome.importedCount)
        assertEquals(0, skipOutcome.overwrittenCount)
        assertEquals(1, skipOutcome.skippedCount)
        val afterSkip = assertIs<ProfilesLoadState.Ready>(repo.state.value).profiles
        assertEquals("本地原版", afterSkip.first { it.id == "id-1" }.name)
        assertEquals("新增档案", afterSkip.first { it.id == "id-2" }.name)

        val overwriteOutcome = repo.importProfiles(incoming, ImportConflictStrategy.OVERWRITE_EXISTING)
        assertNull(overwriteOutcome.error)
        assertEquals(0, overwriteOutcome.importedCount)
        assertEquals(2, overwriteOutcome.overwrittenCount)
        assertEquals(0, overwriteOutcome.skippedCount)
        val afterOverwrite = assertIs<ProfilesLoadState.Ready>(repo.state.value).profiles
        assertEquals("备份新版", afterOverwrite.first { it.id == "id-1" }.name)
    }
}
