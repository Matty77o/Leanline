package uk.matty77o.leanline.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AutoBackupAtomicWriteTest {
    @Test fun writesOnlyValidatedCompleteBackup() {
        val dir = createTempDir(prefix = "leanline-backup-")
        try {
            val payload = byteArrayOf(1, 2, 3, 4, 5)
            val target = AutoBackup.writeVerifiedBackup(dir, "leanline-test.llbak", payload) {
                it.contentEquals(payload)
            }
            assertTrue(target.isFile)
            assertArrayEquals(payload, target.readBytes())
            assertEquals(listOf("leanline-test.llbak"), dir.list()?.toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun rejectsInvalidBackupAndRemovesTemporaryFiles() {
        val dir = createTempDir(prefix = "leanline-backup-")
        try {
            val failed = runCatching {
                AutoBackup.writeVerifiedBackup(dir, "leanline-invalid.llbak", byteArrayOf(1, 2, 3)) { false }
            }
            assertTrue(failed.isFailure)
            assertFalse(File(dir, "leanline-invalid.llbak").exists())
            assertTrue(dir.list().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun rejectsPathTraversalAndExistingTarget() {
        val dir = createTempDir(prefix = "leanline-backup-")
        try {
            assertTrue(runCatching {
                AutoBackup.writeVerifiedBackup(dir, "../outside.llbak", byteArrayOf(1)) { true }
            }.isFailure)
            File(dir, "leanline-existing.llbak").writeBytes(byteArrayOf(7))
            assertTrue(runCatching {
                AutoBackup.writeVerifiedBackup(dir, "leanline-existing.llbak", byteArrayOf(1)) { true }
            }.isFailure)
            assertArrayEquals(byteArrayOf(7), File(dir, "leanline-existing.llbak").readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
