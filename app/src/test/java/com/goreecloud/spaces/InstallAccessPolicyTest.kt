package com.goreecloud.spaces

import org.junit.Assert.*
import org.junit.Test

class InstallAccessPolicyTest {
    @Test fun reviewAndInstallAreDistinct() {
        for (role in SpaceRole.entries) {
            assertEquals(role == SpaceRole.OWNED_WORK, Guard.canReviewApk(role, "content"))
            assertFalse(Guard.canImportApk(role, false, "content"))
            for (scheme in listOf(null, "file", "https")) assertFalse(Guard.canReviewApk(role, scheme))
        }
    }
    @Test fun policyDenialOverridesGrantedPermission() {
        for (allowed in listOf(true, false)) {
            assertEquals(InstallAccess.POLICY_BLOCKED, InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, true, allowed))
        }
        assertEquals(InstallAccess.PERMISSION_REQUIRED, InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, false, false))
        assertEquals(InstallAccess.ALLOWED, InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, false, true))
        assertEquals(InstallAccess.WRONG_PROFILE, InstallAccessPolicy.evaluate(SpaceRole.PERSONAL, false, true))
        assertEquals(InstallAccess.WRONG_PROFILE, InstallAccessPolicy.evaluate(SpaceRole.OTHER_WORK, false, true))
    }
}
