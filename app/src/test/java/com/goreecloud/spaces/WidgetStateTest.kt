package com.goreecloud.spaces
import org.junit.Test
import org.junit.Assert.*
class WidgetStateTest {
 private fun words(s: WidgetState) = listOf(s.title, s.text, s.button, s.short)
 @Test fun beforeChoosing() = assertEquals(listOf("Freeze group", "No apps chosen yet", "Choose apps", "Choose apps"), words(WidgetState(0, 0)))
 @Test fun ready() {
  assertEquals(listOf("Freeze group", "3 apps are active", "Freeze", "Freeze 3"), words(WidgetState(3, 3)))
  assertEquals(listOf("Freeze group", "1 app is active", "Freeze", "Freeze 1"), words(WidgetState(3, 1)))
 }
 @Test fun allFrozen() {
  assertEquals(listOf("All frozen", "3 apps are resting", "Thaw", "3 frozen"), words(WidgetState(3, 0)))
  assertEquals("1 app is resting", WidgetState(1, 0).text)
 }
 @Test fun iconsAreHiddenUnlessGiven() = assertTrue(WidgetState(3, 3).icons.isEmpty())
}
