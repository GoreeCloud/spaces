package com.goreecloud.spaces

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallProblemTest {
    @Test fun androidsAnswersKeepTheirMeaning() {
        assertEquals(InstallProblem.CANCELED, InstallProblem.from(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: User rejected permissions"))
        assertEquals(InstallProblem.PARTS, InstallProblem.from(PackageInstaller.STATUS_FAILURE_INVALID, "INSTALL_FAILED_MISSING_SPLIT: Missing split for x"))
        assertEquals(InstallProblem.INVALID, InstallProblem.from(PackageInstaller.STATUS_FAILURE_INVALID, null))
        assertEquals(InstallProblem.STORAGE, InstallProblem.from(PackageInstaller.STATUS_FAILURE_STORAGE, null))
        assertEquals(InstallProblem.OTHER, InstallProblem.from(999, "unknown"))
    }
    @Test fun numbersFromTheOtherProfileAreHarmless() {
        for (bad in listOf(-1, 99, Int.MAX_VALUE, Int.MIN_VALUE)) assertEquals(InstallProblem.CANCELED, InstallProblem.at(bad))
        for (known in InstallProblem.entries) assertEquals(known, InstallProblem.at(known.ordinal))
    }
}
