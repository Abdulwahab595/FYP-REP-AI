package com.repai.dataset.armcheck

import java.io.File

/** Reopens finalized private set files without repeating any form assessment. */
internal object CurlSavedSets {
    fun latest(directory: File): CurlCoachRecord? = directory.listFiles()
        ?.filter { it.isFile && it.name.startsWith("coach_") && it.extension == "json" }
        ?.sortedByDescending { it.lastModified() }
        ?.firstNotNullOfOrNull { file ->
            runCatching {
                val record = CurlCoachJson.decode(file.readText(Charsets.UTF_8))
                require(file.nameWithoutExtension == record.sessionId) { "Saved set identity mismatch." }
                // Check both consumers before exposing an older record in the UI.
                CurlSetReview.from(record)
                CurlMovementReview.from(record)
                record
            }.getOrNull()
        }
}
