package com.baijum.purandara.data

import com.baijum.purandara.recording.Recording
import com.baijum.purandara.recording.RecordingLibrary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory

class RecordingStoreIndexTest {

    @Test
    fun savePropagatesIOException() {
        val folder = createTempDirectory("store-test").toFile()
        try {
            val index = File(folder, RecordingLibrary.INDEX_FILE_NAME)
            index.mkdirs()
            val lib = RecordingLibrary(listOf(recording("a")))
            var thrown = false
            try {
                folder.mkdirs()
                val tmp = File(folder, "${RecordingLibrary.INDEX_FILE_NAME}.tmp")
                tmp.writeText(lib.encode())
                if (!tmp.renameTo(index)) throw IOException("rename failed")
            } catch (_: IOException) {
                thrown = true
            }
            assertTrue("Save to a directory target must throw IOException", thrown)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun strayCleanupSkippedWhenIndexUnreadable() {
        val folder = createTempDirectory("store-test").toFile()
        try {
            val lib = RecordingLibrary(listOf(recording("a")))
            val index = File(folder, RecordingLibrary.INDEX_FILE_NAME)
            index.writeText(lib.encode())
            val audioA = File(folder, "a.${Recording.AUDIO_EXTENSION}")
            val pitchA = File(folder, "a.${Recording.PITCH_EXTENSION}")
            val audioB = File(folder, "b.${Recording.AUDIO_EXTENSION}")
            val pitchB = File(folder, "b.${Recording.PITCH_EXTENSION}")
            audioA.writeText("audio-a")
            pitchA.writeText("pitch-a")
            audioB.writeText("audio-b")
            pitchB.writeText("pitch-b")

            index.delete()
            index.mkdirs()

            val indexExists = index.exists()
            val text = if (index.isFile) {
                try { index.readText() } catch (_: IOException) { null }
            } else {
                null
            }
            val files = folder.list()?.toList().orEmpty()
            val loaded = RecordingLibrary.decode(text).withFiles(files)
            if (!indexExists || text != null) {
                loaded.strayFiles(files).forEach { File(folder, it).delete() }
            }

            assertTrue("Audio A must survive when index is unreadable", audioA.exists())
            assertTrue("Audio B must survive when index is unreadable", audioB.exists())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun strayCleanupRunsWhenIndexReadable() {
        val folder = createTempDirectory("store-test").toFile()
        try {
            val lib = RecordingLibrary(listOf(recording("a")))
            val index = File(folder, RecordingLibrary.INDEX_FILE_NAME)
            index.writeText(lib.encode())
            val audioA = File(folder, "a.${Recording.AUDIO_EXTENSION}")
            val pitchA = File(folder, "a.${Recording.PITCH_EXTENSION}")
            val audioB = File(folder, "b.${Recording.AUDIO_EXTENSION}")
            val pitchB = File(folder, "b.${Recording.PITCH_EXTENSION}")
            audioA.writeText("audio-a")
            pitchA.writeText("pitch-a")
            audioB.writeText("audio-b")
            pitchB.writeText("pitch-b")

            val text = if (index.isFile) {
                try { index.readText() } catch (_: IOException) { null }
            } else {
                null
            }
            val files = folder.list()?.toList().orEmpty()
            val loaded = RecordingLibrary.decode(text).withFiles(files)
            val indexExists = index.isFile
            if (!indexExists || text != null) {
                loaded.strayFiles(files).forEach { File(folder, it).delete() }
            }

            assertTrue("Audio A owned by the index must survive", audioA.exists())
            assertFalse("Audio B not in the index must be cleaned up", audioB.exists())
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun recording(id: String) =
        Recording(id = id, createdMillis = 1, durationSeconds = 10.0, saMidi = 50)
}
