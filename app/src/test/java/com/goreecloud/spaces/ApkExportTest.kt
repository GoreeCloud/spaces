package com.goreecloud.spaces

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class ApkExportTest {
    @Test fun exactCopyProducesKnownDigest() {
        val bytes = "abc".toByteArray()
        val output = ByteArrayOutputStream()
        val result = BoundedApkCopy.copy(ByteArrayInputStream(bytes), output, 3)
        assertArrayEquals(bytes, output.toByteArray())
        assertEquals(3L, result.bytes)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.sha256)
    }
    @Test fun destinationReadbackRejectsChangedBytesAndSize() {
        val data = "abc".toByteArray()
        val receipt = BoundedApkCopy.copy(ByteArrayInputStream(data), ByteArrayOutputStream(), 3)
        BoundedApkCopy.verify(ByteArrayInputStream(data), receipt)
        for (changed in listOf("abd", "ab", "abcd")) {
            assertThrows(IllegalStateException::class.java) {
                BoundedApkCopy.verify(ByteArrayInputStream(changed.toByteArray()), receipt)
            }
        }
    }
    @Test fun rejectsShortAndOverlongInputs() {
        for (expected in listOf(2L, 4L)) {
            assertThrows(IllegalStateException::class.java) {
                BoundedApkCopy.copy(ByteArrayInputStream("abc".toByteArray()), ByteArrayOutputStream(), expected)
            }
        }
    }
    @Test fun rejectsInvalidSizeBeforeCopy() {
        for (size in listOf(0L, -1L, BoundedApkCopy.MAX_BYTES + 1)) {
            assertThrows(IllegalArgumentException::class.java) {
                BoundedApkCopy.copy(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), size)
            }
        }
    }
    @Test fun exportRequiresPersonalNonSystemSingleApk() {
        val own = "com.goreecloud.spaces"
        val target = "com.example.app"
        assertTrue(Guard.canExport(SpaceRole.PERSONAL,own,target,false,false))
        assertFalse(Guard.canExport(SpaceRole.PERSONAL,own,own,false,false))
        assertFalse(Guard.canExport(SpaceRole.PERSONAL,own,target,true,false))
        assertFalse(Guard.canExport(SpaceRole.PERSONAL,own,target,false,true))
        assertFalse(Guard.canExport(SpaceRole.OWNED_WORK,own,target,false,false))
        assertFalse(Guard.canExport(SpaceRole.OTHER_WORK,own,target,false,false))
    }
}
