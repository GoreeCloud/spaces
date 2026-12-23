package com.goreecloud.spaces

import org.junit.Assert.*
import org.junit.Test

class InstallWindowPolicyTest {
    private val opened = 1_700_000_000_000L
    @Test fun staysOpenOnlyInsideTheWindow() {
        assertFalse(InstallWindowPolicy.expired(opened, opened))
        assertFalse(InstallWindowPolicy.expired(opened, opened + InstallWindowPolicy.WINDOW_MS - 1))
        assertTrue(InstallWindowPolicy.expired(opened, opened + InstallWindowPolicy.WINDOW_MS))
    }
    @Test fun missingOrImpossibleTimesFailClosed() {
        assertTrue(InstallWindowPolicy.expired(0, opened))
        assertTrue(InstallWindowPolicy.expired(-1, opened))
        // The clock moved backwards after opening.
        assertTrue(InstallWindowPolicy.expired(opened, opened - 1))
    }
}
