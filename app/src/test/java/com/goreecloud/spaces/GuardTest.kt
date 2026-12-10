package com.goreecloud.spaces
import org.junit.Test
import org.junit.Assert.*
class GuardTest {
 @Test fun provisioningFailsClosed() {
  assertTrue(Guard.canProvision(SpaceRole.PERSONAL,true,false))
  for (r in SpaceRole.entries) {
   assertFalse(Guard.canProvision(r,false,false))
   assertFalse(Guard.canProvision(r,true,true))
  }
  assertFalse(Guard.canProvision(SpaceRole.OWNED_WORK,true,false))
  assertFalse(Guard.canProvision(SpaceRole.OTHER_WORK,true,false))
 }
 @Test fun ownershipRequiresManagedProfile() {
  assertEquals(SpaceRole.PERSONAL,Guard.role(false,true))
  assertEquals(SpaceRole.OTHER_WORK,Guard.role(true,false))
  assertEquals(SpaceRole.OWNED_WORK,Guard.role(true,true))
 }
 @Test fun suspensionProtectsAdminSystemAndNonLaunchables() {
  val r=SpaceRole.OWNED_WORK
  assertTrue(Guard.canSuspend(r,"com.goreecloud.spaces","com.example.app",false,true))
  assertFalse(Guard.canSuspend(r,"com.goreecloud.spaces","com.goreecloud.spaces",false,true))
  assertFalse(Guard.canSuspend(r,"own","com.example.app",true,true))
  assertFalse(Guard.canSuspend(r,"own","com.example.app",false,false))
  assertFalse(Guard.canSuspend(SpaceRole.PERSONAL,"own","com.example.app",false,true))
  assertFalse(Guard.canSuspend(SpaceRole.OTHER_WORK,"own","com.example.app",false,true))
 }
 @Test fun installExistingRequiresAffiliationAndOwnership() {
  assertTrue(Guard.canInstallExisting(SpaceRole.OWNED_WORK,true,"com.goreecloud.spaces","com.example.app"))
  assertFalse(Guard.canInstallExisting(SpaceRole.OWNED_WORK,false,"com.goreecloud.spaces","com.example.app"))
  assertFalse(Guard.canInstallExisting(SpaceRole.PERSONAL,true,"com.goreecloud.spaces","com.example.app"))
  assertFalse(Guard.canInstallExisting(SpaceRole.OTHER_WORK,true,"com.goreecloud.spaces","com.example.app"))
  assertFalse(Guard.canInstallExisting(SpaceRole.OWNED_WORK,true,"com.goreecloud.spaces","com.goreecloud.spaces"))
 }
 @Test fun importRequiresOwnedProfilePermissionAndContentUri() {
  assertTrue(Guard.canImportApk(SpaceRole.OWNED_WORK,true,"content"))
  assertFalse(Guard.canImportApk(SpaceRole.OWNED_WORK,false,"content"))
  assertFalse(Guard.canImportApk(SpaceRole.PERSONAL,true,"content"))
  assertFalse(Guard.canImportApk(SpaceRole.OTHER_WORK,true,"content"))
  for (scheme in listOf("file","https",null)) assertFalse(Guard.canImportApk(SpaceRole.OWNED_WORK,true,scheme))
 }
 @Test fun packageInputRejectsMalformedValues() {
  for(p in listOf("","app","a..b","com.example;rm"," com.example","a.")) assertFalse(p,Guard.validPackage(p))
  assertTrue(Guard.validPackage("com.example.app"))
 }
}
