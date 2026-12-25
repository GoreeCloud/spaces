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
 @Test fun whatExistsDecidesHowSetupWent() {
  for (reported in listOf(true,false)) assertEquals(SetupResult.READY,Guard.setupResult(true,true,reported,0))
  assertNull(Guard.setupResult(false,true,false,10_000))
  assertNull(Guard.setupResult(false,false,true,10_000))
  assertNull(Guard.setupResult(false,false,false,1_000))
  assertEquals(SetupResult.NOTHING,Guard.setupResult(false,false,false,4_000))
  assertEquals(SetupResult.NOTHING,Guard.setupResult(false,false,true,45_000))
  assertEquals(SetupResult.ELSEWHERE,Guard.setupResult(false,true,false,45_000))
 }
 @Test fun ownershipRequiresManagedProfile() {
  assertEquals(SpaceRole.PERSONAL,Guard.role(false,true))
  assertEquals(SpaceRole.OTHER_WORK,Guard.role(true,false))
  assertEquals(SpaceRole.OWNED_WORK,Guard.role(true,true))
 }
 @Test fun suspensionProtectsAdminSystemAndNonLaunchables() {
  val r=SpaceRole.OWNED_WORK
  assertTrue(Guard.canFreeze(r,"com.goreecloud.spaces","com.example.app",false,true))
  assertFalse(Guard.canFreeze(r,"com.goreecloud.spaces","com.goreecloud.spaces",false,true))
  assertFalse(Guard.canFreeze(r,"own","com.example.app",true,true))
  assertFalse(Guard.canFreeze(r,"own","com.example.app",false,false))
  assertFalse(Guard.canFreeze(SpaceRole.PERSONAL,"own","com.example.app",false,true))
  assertFalse(Guard.canFreeze(SpaceRole.OTHER_WORK,"own","com.example.app",false,true))
 }
 @Test fun onlyMissingBuiltInAppsCanBeAddedToOwnedWork() {
  val r=SpaceRole.OWNED_WORK
  assertTrue(Guard.canAddBuiltIn(r,"own","com.example.clock",true,false))
  assertFalse(Guard.canAddBuiltIn(r,"own","com.example.clock",false,false))
  assertFalse(Guard.canAddBuiltIn(r,"own","com.example.clock",true,true))
  assertFalse(Guard.canAddBuiltIn(r,"com.example.own","com.example.own",true,false))
  assertFalse(Guard.canAddBuiltIn(r,"own","bad name",true,false))
  assertFalse(Guard.canAddBuiltIn(SpaceRole.PERSONAL,"own","com.example.clock",true,false))
  assertFalse(Guard.canAddBuiltIn(SpaceRole.OTHER_WORK,"own","com.example.clock",true,false))
 }
 @Test fun installExistingRequiresAffiliationAndOwnership() {
  val own="com.goreecloud.spaces"
  assertTrue(Guard.canReceiveCopy(SpaceRole.OWNED_WORK,"content","0@$own.reviewed",own))
  assertFalse(Guard.canReceiveCopy(SpaceRole.PERSONAL,"content","0@$own.reviewed",own))
  assertFalse(Guard.canReceiveCopy(SpaceRole.OTHER_WORK,"content","0@$own.reviewed",own))
  assertFalse(Guard.canReceiveCopy(SpaceRole.OWNED_WORK,"file","0@$own.reviewed",own))
  for (bad in listOf(null,"","$own.reviewed","x@$own.reviewed","0@$own.reviewed.evil","0@evil.$own.reviewed","0@com-goreecloud-spaces.reviewed","0@0@$own.reviewed","0@media"))
   assertFalse(Guard.canReceiveCopy(SpaceRole.OWNED_WORK,"content",bad,own))
  assertEquals(CopyState.IN_WORK,Guard.copyState(true,false))
  assertEquals(CopyState.READY,Guard.copyState(false,true))
  assertEquals(CopyState.UNAVAILABLE,Guard.copyState(false,false))
  assertTrue(Guard.canCopy(SpaceRole.PERSONAL,own,"com.example.app",false))
  assertFalse(Guard.canCopy(SpaceRole.PERSONAL,own,own,false))
  assertFalse(Guard.canCopy(SpaceRole.PERSONAL,own,"com.example.app",true))
  assertTrue(Guard.canCopy(SpaceRole.OWNED_WORK,own,"com.example.app",false))
  assertFalse(Guard.canCopy(SpaceRole.OWNED_WORK,own,own,false))
  assertFalse(Guard.canCopy(SpaceRole.OWNED_WORK,own,"com.example.app",true))
  assertFalse(Guard.canCopy(SpaceRole.OTHER_WORK,own,"com.example.app",false))
 }
 @Test fun personalOnlyTakesWhatWorkHandsOver() {
  val own="com.goreecloud.spaces"
  assertTrue(Guard.canReceiveCopy(SpaceRole.PERSONAL,"content","10@$own.reviewed",own,false))
  assertFalse(Guard.canReceiveCopy(SpaceRole.OWNED_WORK,"content","10@$own.reviewed",own,false))
  assertFalse(Guard.canReceiveCopy(SpaceRole.PERSONAL,"content","10@$own.reviewed",own,true))
  assertFalse(Guard.canReceiveCopy(SpaceRole.OTHER_WORK,"content","10@$own.reviewed",own,false))
  assertFalse(Guard.canReceiveCopy(SpaceRole.PERSONAL,"file","10@$own.reviewed",own,false))
  for (bad in listOf(null,"","$own.reviewed","10@$own.reviewed.evil","10@media")) assertFalse(Guard.canReceiveCopy(SpaceRole.PERSONAL,"content",bad,own,false))
  assertTrue(Guard.canImportApk(SpaceRole.PERSONAL,true,"content",true))
  assertFalse(Guard.canImportApk(SpaceRole.PERSONAL,false,"content",true))
  assertFalse(Guard.canImportApk(SpaceRole.OTHER_WORK,true,"content",true))
  val max=BoundedApkCopy.MAX_BYTES
  assertTrue(Guard.canTransfer(listOf(1L,2L)) && Guard.canTransfer(listOf(max)))
  for (bad in listOf(emptyList(),listOf(0L),listOf(1L,0L),listOf(max,1L),listOf(max+1),List(129){1L})) assertFalse(Guard.canTransfer(bad))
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
