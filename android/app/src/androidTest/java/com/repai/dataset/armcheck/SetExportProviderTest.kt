package com.repai.dataset.armcheck

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetExportProviderTest {
    @Test fun completedSharingFileCanBeReadThroughThePrivateProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "set_exports").apply { mkdirs() }
        val file = File.createTempFile("provider-test", ".zip", directory)
        try {
            val expected = byteArrayOf(1, 3, 7, 9)
            file.writeBytes(expected)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
            assertEquals("content", uri.scheme)
            val provider = context.packageManager.resolveContentProvider(uri.authority!!, 0)!!
            assertFalse(provider.exported); assertTrue(provider.grantUriPermissions)
            assertArrayEquals(expected, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        } finally { file.delete() }
    }

    @Test fun unrelatedPrivateCacheFilesCannotBeSharedByThisProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("not-a-set-export", ".txt", context.cacheDir)
        try {
            assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
            }
        } finally { file.delete() }
    }
}
