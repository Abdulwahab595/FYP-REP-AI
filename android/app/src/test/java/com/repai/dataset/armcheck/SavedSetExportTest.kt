package com.repai.dataset.armcheck

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedSetExportTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun fixture() = checkNotNull(javaClass.getResourceAsStream("/squat_review_phone_v17.json"))
        .bufferedReader().use { SquatCoachJson.decode(it.readText()) }

    private fun saved(directory: File, time: Long, withVideo: Boolean = true): File {
        val original = fixture()
        val id = "squat_right_${time}_export-test"
        val record = original.copy(sessionId = id, startedAtEpochMs = time,
            video = if(withVideo) original.video!!.copy(fileName = "$id.mp4") else null)
        val file = File(directory, "$id.json").apply { writeText(SquatCoachJson.encode(record)) }
        if(withVideo) File(directory, "$id.mp4").writeBytes(ByteArray(262144) { (it * 31).toByte() })
        return file
    }

    @Test fun newestSessionWinsRegardlessOfFileModificationAndIterationOrder() {
        val source = temporary.newFolder("source")
        val older = saved(source, 1000)
        val latest = saved(source, 2000)
        assertTrue(older.setLastModified(System.currentTimeMillis() + 60000))
        assertEquals(latest, SavedSetExport.latestSquat(listOf(latest, older)))
        assertEquals(latest, SavedSetExport.latestSquat(listOf(older, latest)))
    }

    @Test fun shareContainsOnlyTheLatestUnchangedJsonAndVideoAndNoPartialFile() {
        val source = temporary.newFolder("source")
        val older = saved(source, 1000)
        val latest = saved(source, 2000)
        val video = File(source, latest.nameWithoutExtension + ".mp4")
        val before = source.listFiles()!!.associate { it.name to SavedSetExport.sha256(it) }
        val out = temporary.newFolder("exports")
        val prepared = SavedSetExport.prepareLatestSquat(listOf(older, latest), out)
        assertTrue(prepared.includesVideo); assertEquals(8, prepared.repCount)
        assertEquals(latest.nameWithoutExtension, prepared.sessionId)
        assertEquals(listOf(latest.name, video.name), prepared.entries.map { it.name })
        assertEquals(listOf(prepared.file), out.listFiles()!!.toList())
        assertEquals("zip", prepared.file.extension)
        assertEquals(prepared.file.length(), prepared.bytes)
        assertEquals(SavedSetExport.sha256(prepared.file), prepared.sha256)
        ZipFile(prepared.file).use { zip ->
            assertEquals(2, zip.size())
            for(file in listOf(latest, video)) {
                assertArrayEquals(file.readBytes(), zip.getInputStream(zip.getEntry(file.name)).use { it.readBytes() })
            }
        }
        assertEquals(before, source.listFiles()!!.associate { it.name to SavedSetExport.sha256(it) })
    }

    @Test fun truncatedZipIsRejectedBeforeItCanBeShared() {
        val source = temporary.newFolder("source")
        val latest = saved(source, 2000)
        val prepared = SavedSetExport.prepareLatestSquat(listOf(latest), temporary.newFolder("exports"))
        val broken = temporary.newFile("truncated.zip")
        val bytes = prepared.file.readBytes()
        broken.writeBytes(bytes.copyOf(bytes.size - 32))
        assertThrows(Exception::class.java) { SavedSetExport.verify(broken, prepared.entries) }
        SavedSetExport.verify(prepared.file, prepared.entries)
    }

    @Test fun damagedLatestRecordOrMissingVideoNeverFallsBackToAnOlderSet() {
        val source = temporary.newFolder("source")
        val older = saved(source, 1000)
        val latest = saved(source, 2000)
        val output = temporary.newFolder("exports")
        File(source, latest.nameWithoutExtension + ".mp4").delete()
        assertThrows(IllegalStateException::class.java) {
            SavedSetExport.prepareLatestSquat(listOf(older, latest), output)
        }
        latest.writeText("{")
        assertThrows(Exception::class.java) {
            SavedSetExport.prepareLatestSquat(listOf(older, latest), output)
        }
        assertTrue(output.listFiles()!!.isEmpty())
        assertTrue(older.isFile)
    }

    @Test fun recordWithoutSavedVideoSharesItsResultsWithoutInventingVideo() {
        val source = temporary.newFolder("source")
        val latest = saved(source, 2000, withVideo = false)
        val prepared = SavedSetExport.prepareLatestSquat(listOf(latest), temporary.newFolder("exports"))
        assertFalse(prepared.includesVideo)
        assertEquals(listOf(latest.name), prepared.entries.map { it.name })
        ZipFile(prepared.file).use { assertEquals(1, it.size()) }
    }
}
