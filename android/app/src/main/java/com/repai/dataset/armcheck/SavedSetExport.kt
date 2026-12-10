package com.repai.dataset.armcheck

import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ExportEntry(val name: String, val bytes: Long, val sha256: String, val crc: Long)
data class PreparedSetExport(
    val file: File, val entries: List<ExportEntry>, val bytes: Long, val sha256: String,
    val sessionId: String, val repCount: Int, val includesVideo: Boolean
)

/** Finish and read back a private snapshot before exposing it to another application. */
object SavedSetExport {
    private val squatName = Regex("squat_(left|right)_([0-9]+)_[a-zA-Z0-9-]+\\.json")

    fun latestSquat(records: List<File>): File {
        require(records.isNotEmpty()) { "No saved squat sets." }
        // Use saved session time, not filesystem ordering, and never silently substitute an older set.
        return records.maxByOrNull { file ->
            val match = requireNotNull(squatName.matchEntire(file.name)) { "Unrecognised saved-set name." }
            match.groupValues[2].toLong()
        }!!
    }

    fun prepareLatestSquat(records: List<File>, directory: File): PreparedSetExport {
        val json = latestSquat(records)
        val record = SquatCoachJson.decode(json.readText())
        require(record.sessionId == json.nameWithoutExtension) { "Saved-set identity differs from filename." }
        val sources = mutableListOf(json)
        record.video?.let { video ->
            require(video.fileName == record.sessionId + ".mp4") { "Unrecognised saved-video name." }
            val file = File(json.parentFile, video.fileName)
            check(file.isFile && file.length() > 0) { "The saved video is missing. Your set results remain saved." }
            sources += file
        }
        return prepare(sources, directory, record.sessionId, record.detectedReps)
    }

    internal fun prepare(sources: List<File>, directory: File, sessionId: String, repCount: Int): PreparedSetExport {
        require(sources.isNotEmpty() && sources.map { it.name }.distinct().size == sources.size)
        require(sources.all { it.isFile && it.length() > 0 }) { "A saved file is missing or empty." }
        check(directory.isDirectory || directory.mkdirs()) { "Cannot prepare a sharing folder." }
        val partial = File.createTempFile("REP_AI_latest_squat_", ".partial", directory)
        val ready = File(directory, partial.nameWithoutExtension + ".zip")
        try {
            val entries = mutableListOf<ExportEntry>()
            ZipOutputStream(partial.outputStream().buffered()).use { zip ->
                zip.setLevel(Deflater.BEST_SPEED)
                for (source in sources) {
                    val sizeBefore = source.length()
                    val modifiedBefore = source.lastModified()
                    zip.putNextEntry(ZipEntry(source.name))
                    val digest = MessageDigest.getInstance("SHA-256")
                    val crc = CRC32()
                    var count = 0L
                    source.inputStream().buffered().use { input ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            zip.write(buffer, 0, read)
                            digest.update(buffer, 0, read); crc.update(buffer, 0, read); count += read
                        }
                    }
                    zip.closeEntry()
                    check(count == sizeBefore && source.length() == sizeBefore && source.lastModified() == modifiedBefore) {
                        "A saved file changed during export. Your original set remains saved."
                    }
                    entries += ExportEntry(source.name, count, hex(digest.digest()), crc.value)
                }
            }
            verify(partial, entries) // Includes the ZIP end directory and every decompressed byte.
            check(partial.renameTo(ready)) { "Cannot finish the sharing file." }
            return PreparedSetExport(ready, entries, ready.length(), sha256(ready), sessionId, repCount,
                sources.any { it.extension == "mp4" })
        } catch (error: Exception) {
            partial.delete(); ready.delete()
            throw error
        }
    }

    internal fun verify(file: File, expected: List<ExportEntry>) {
        ZipFile(file).use { zip ->
            val actual = zip.entries().asSequence().toList()
            check(actual.map { it.name } == expected.map { it.name }) { "Incomplete export directory." }
            for ((entry, original) in actual.zip(expected)) {
                check(entry.size == original.bytes && entry.crc == original.crc) { "Incomplete export entry." }
                val digest = MessageDigest.getInstance("SHA-256")
                val crc = CRC32()
                var count = 0L
                zip.getInputStream(entry).use { input ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read); crc.update(buffer, 0, read); count += read
                    }
                }
                check(count == original.bytes && hex(digest.digest()) == original.sha256 && crc.value == original.crc) {
                    "Export verification failed. Your original set remains saved."
                }
            }
        }
    }

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return hex(digest.digest())
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
}
