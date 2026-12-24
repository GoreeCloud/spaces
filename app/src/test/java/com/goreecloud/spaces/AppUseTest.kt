package com.goreecloud.spaces
import org.junit.Test
import org.junit.Assert.*
class AppUseTest {
 private val dark = 100_000L
 private fun used(vararg e: UseEvent) = AppUse.inUse(e.toList(), dark)
 @Test fun theAppYouHadOpenIsInUse() {
  assertEquals(setOf("a"), used(UseEvent("a","x",Use.FRONT,50_000), UseEvent("a","x",Use.LEFT,dark-100)))
  assertEquals(setOf("a"), used(UseEvent("a","x",Use.FRONT,50_000)))
  assertEquals(setOf("a"), used(UseEvent("a","x",Use.FRONT,50_000), UseEvent("a","x",Use.LEFT,dark+50)))
 }
 @Test fun anAppYouLeftEarlierIsNot() {
  assertEquals(emptySet<String>(), used(UseEvent("a","x",Use.FRONT,50_000), UseEvent("a","x",Use.LEFT,60_000)))
  assertEquals(emptySet<String>(), used())
 }
 @Test fun movingBetweenScreensOfOneAppKeepsItInUse() =
  assertEquals(setOf("a"), used(UseEvent("a","x",Use.FRONT,1), UseEvent("a","x",Use.LEFT,2), UseEvent("a","y",Use.FRONT,3)))
 @Test fun musicCountsUntilItsLastServiceStops() {
  val start = UseEvent("m","s",Use.BUSY,1); val other = UseEvent("m","t",Use.BUSY,2)
  assertEquals(setOf("m"), used(start))
  assertEquals(setOf("m"), used(start, other, UseEvent("m","s",Use.QUIET,3)))
  assertEquals(emptySet<String>(), used(start, UseEvent("m","s",Use.QUIET,3)))
 }
 @Test fun aRestartEndsEverythingBeforeIt() =
  assertEquals(setOf("b"), used(UseEvent("m","s",Use.BUSY,1), UseEvent("a","x",Use.FRONT,2), UseEvent("","",Use.RESTART,3), UseEvent("b","s",Use.BUSY,4)))
 @Test fun orderOfTheLogDoesNotMatter() =
  assertEquals(emptySet<String>(), used(UseEvent("m","s",Use.QUIET,3), UseEvent("m","s",Use.BUSY,1)))
}
