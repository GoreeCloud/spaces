package com.goreecloud.spaces

import org.junit.Assert.*
import org.junit.Test

class ReviewStateValidationTest {
    @Test fun stagingNamesCannotEscapeDirectory() {
        assertTrue(ReviewStateValidation.validName("spaces-123456.apk"))
        for (name in listOf("../spaces-1.apk", "spaces-../a.apk", "/spaces-1.apk",
            "spaces-1.apk/other", "unrelated.apk", "spaces-.apk", "spaces-" + "x".repeat(128) + ".apk"))
            assertFalse(name, ReviewStateValidation.validName(name))
    }
    @Test fun receiptsRequireBoundedBytesAndCanonicalDigest() {
        val hash = "a".repeat(64)
        assertTrue(ReviewStateValidation.validReceipt(1, hash))
        assertTrue(ReviewStateValidation.validReceipt(BoundedApkCopy.MAX_BYTES, hash))
        assertFalse(ReviewStateValidation.validReceipt(0, hash))
        assertFalse(ReviewStateValidation.validReceipt(BoundedApkCopy.MAX_BYTES + 1, hash))
        assertFalse(ReviewStateValidation.validReceipt(1, "x".repeat(64)))
    }
    @Test fun signerListsAreBoundedUniqueAndCanonical() {
        val hash = "b".repeat(64)
        assertTrue(ReviewStateValidation.validSigners(listOf(hash)))
        assertFalse(ReviewStateValidation.validSigners(emptyList()))
        assertFalse(ReviewStateValidation.validSigners(listOf(hash, hash)))
        assertFalse(ReviewStateValidation.validSigners(listOf("bad")))
        assertFalse(ReviewStateValidation.validSigners((1..33).map { it.toString(16).padStart(64, '0') }))
    }
}
