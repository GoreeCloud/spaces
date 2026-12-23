package com.goreecloud.spaces

import org.junit.Assert.*
import org.junit.Test

class InstallAccessPolicyTest {
    private val flags = listOf(true, false)
    @Test fun reviewAndInstallAreDistinct() {
        for (role in SpaceRole.entries) {
            assertEquals(role == SpaceRole.OWNED_WORK, Guard.canReviewApk(role, "content"))
            assertFalse(Guard.canImportApk(role, false, "content"))
            for (scheme in listOf(null, "file", "https")) assertFalse(Guard.canReviewApk(role, scheme))
        }
    }
    @Test fun outsidePolicyOverridesEverythingElse() {
        for (own in flags) for (allowed in flags) {
            assertEquals(InstallAccess.POLICY_BLOCKED,
                InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, true, own, allowed))
        }
    }
    @Test fun ownProtectionOverridesGrantedPermission() {
        for (allowed in flags) {
            assertEquals(InstallAccess.OWN_PROTECTION,
                InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, false, true, allowed))
        }
    }
    @Test fun permissionDecidesOnlyWhenNothingRestricts() {
        assertEquals(InstallAccess.PERMISSION_REQUIRED, InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, false, false, false))
        assertEquals(InstallAccess.ALLOWED, InstallAccessPolicy.evaluate(SpaceRole.OWNED_WORK, false, false, true))
    }
    @Test fun otherProfilesNeverGainAccess() {
        for (role in listOf(SpaceRole.PERSONAL, SpaceRole.OTHER_WORK)) for (blocked in flags) for (own in flags) for (allowed in flags) {
            assertEquals(InstallAccess.WRONG_PROFILE, InstallAccessPolicy.evaluate(role, blocked, own, allowed))
        }
    }
}
