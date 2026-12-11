package com.goreecloud.spaces

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class ApkImportTest {
    @Test fun stagedBytesHaveVerifiedDigest() {
        val bytes = "abc".toByteArray()
        val out = ByteArrayOutputStream()
        val receipt = ImportIntegrity.stage(ByteArrayInputStream(bytes), out, 3)
        assertArrayEquals(bytes, out.toByteArray())
        assertEquals(3L, receipt.bytes)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", receipt.sha256)
    }
    @Test fun rejectsOversizeAndEmptyStreams() {
        assertThrows(IllegalStateException::class.java) {
            ImportIntegrity.stage(ByteArrayInputStream("abcd".toByteArray()), ByteArrayOutputStream(), 3)
        }
        assertThrows(IllegalStateException::class.java) {
            ImportIntegrity.stage(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), 3)
        }
    }
    @Test fun digestComparisonRejectsMalformedAndMismatchedValues() {
        val digest = "a".repeat(64)
        assertTrue(ImportIntegrity.acceptsDigest("", digest))
        assertTrue(ImportIntegrity.acceptsDigest(digest.uppercase(), digest))
        assertFalse(ImportIntegrity.acceptsDigest("a", digest))
        assertFalse(ImportIntegrity.acceptsDigest("b".repeat(64), digest))
        assertFalse(ImportIntegrity.acceptsDigest("z".repeat(64), digest))
    }
}
