package com.goreecloud.spaces

import org.junit.Assert.assertEquals
import org.junit.Test

class InstallVerificationTest {
    private val signers = listOf("signer-a", "signer-b")
    @Test fun successRequiresMatchingVersionAndSigners() {
        assertEquals(InstallOutcome.MATCH, InstallVerification.compare(true, 1, signers, 1, signers.reversed()))
        assertEquals(InstallOutcome.MISMATCH, InstallVerification.compare(true, 1, signers, 2, signers))
        assertEquals(InstallOutcome.MISMATCH, InstallVerification.compare(true, 1, signers, 1, listOf("signer-a")))
        assertEquals(InstallOutcome.MISMATCH, InstallVerification.compare(true, 1, signers, 1, listOf("different")))
        assertEquals(InstallOutcome.MISMATCH, InstallVerification.compare(true, 1, emptyList(), 1, emptyList()))
    }
    @Test fun cancellationNeverReportsMatch() {
        assertEquals(InstallOutcome.NOT_CONFIRMED, InstallVerification.compare(false, 1, signers, 1, signers))
    }
    @Test fun invisibleOrMissingMetadataNeverReportsMatch() {
        assertEquals(InstallOutcome.NOT_VISIBLE, InstallVerification.compare(true, 1, signers, null, null))
        assertEquals(InstallOutcome.NOT_VISIBLE, InstallVerification.compare(true, 1, signers, 1, null))
    }
}
