package io.ajora.notificationtray

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TraySpecTest {
  private fun parse(collapsed: String, rest: String = "") =
    TraySpec.parse(JSONObject("""{"v":1,"collapsed":$collapsed$rest}"""))

  @Test
  fun `reads a nested layout`() {
    val spec = parse(
      """{"row":[{"image":"tray_idle","size":36},{"text":"12 days","bold":true,"flex":true},{"countdown":5000}],"padding":4}""",
      ""","expiresAt":9000"""
    )
    val row = spec.collapsed as TrayNode.Box
    assertTrue(row.horizontal)
    assertEquals(4 to 4, row.paddingX to row.paddingY)
    assertEquals(TrayNode.Image("tray_idle", 36, null, null), row.children[0])
    assertTrue((row.children[1] as TrayNode.Text).flex)
    assertEquals(5000L, (row.children[2] as TrayNode.Countdown).until)
    assertEquals(9000L, spec.expiresAt)
  }

  @Test
  fun `reads single and paired colors`() {
    assertEquals(TrayColor(0xFFFFC529.toInt(), 0xFFFFC529.toInt()), (parse("""{"text":"a","color":"#ffc529"}""").collapsed as TrayNode.Text).color)
    assertEquals(TrayColor(0xFF000000.toInt(), 0x80FFFFFF.toInt()), (parse("""{"text":"a","color":["#000000","#80ffffff"]}""").collapsed as TrayNode.Text).color)
  }

  @Test
  fun `reads separate horizontal and vertical padding`() {
    val row = parse("""{"row":[],"padding":[12,6]}""").collapsed as TrayNode.Box
    assertEquals(12 to 6, row.paddingX to row.paddingY)
  }

  @Test
  fun `reads dots with labels`() {
    val dots = parse("""{"dots":[1,2,0],"labels":["M","T"],"color":"#ffc529"}""").collapsed as TrayNode.Dots
    assertEquals(listOf(Dot(Dot.State.DONE, "M"), Dot(Dot.State.CURRENT, "T"), Dot(Dot.State.EMPTY, null)), dots.items)
  }

  @Test
  fun `keeps sizes within what the tray can show`() {
    assertEquals(160, (parse("""{"image":"a","size":9000}""").collapsed as TrayNode.Image).size)
    assertEquals(40f, (parse("""{"text":"a","size":500}""").collapsed as TrayNode.Text).size)
    assertEquals(10, (parse("""{"progress":50,"max":10}""").collapsed as TrayNode.Progress).value)
  }

  @Test
  fun `rejects anything it cannot draw`() {
    val bad = listOf(
      """{"v":2,"collapsed":{"text":"a"}}""",
      """{"collapsed":{"text":"a"}}""",
      """{"v":1}""",
      """{"v":1,"collapsed":{"video":"a"}}""",
      """{"v":1,"collapsed":{"text":"a","color":"red"}}""",
      """{"v":1,"collapsed":{"progress":1,"max":0}}""",
      """{"v":1,"collapsed":{"dots":[7],"color":"#ffc529"}}""",
      """{"v":1,"collapsed":{"text":"a"},"expanded":"x"}""",
      """{"v":1,"collapsed":{"text":"a"},"expanded":{"row":[{"video":"a"}]}}"""
    )
    bad.forEach { assertThrows(it, Exception::class.java) { TraySpec.parse(JSONObject(it)) } }
  }

  @Test
  fun `ends with its last clock unless told otherwise`() {
    assertEquals(9000L, parse("""{"row":[{"countdown":5000},{"countdown":9000}]}""").expiresAt)
    assertEquals(7000L, parse("""{"countdown":5000}""", ""","expiresAt":7000""").expiresAt)
    assertEquals(null, parse("""{"text":"a"}""").expiresAt)
  }

  @Test
  fun `takes null as absent`() {
    val spec = parse("""{"text":"a","color":null}""", ""","expanded":null,"expiresAt":null""")
    assertEquals(null, spec.expanded)
    assertEquals(null, spec.expiresAt)
  }

  @Test
  fun `takes images from the app or over https only`() {
    listOf("http://a.com/b.png", "file:///data/x.png", "android:drawable/star", "../x", "").forEach {
      assertThrows(it, TraySpecException::class.java) { parse("""{"image":"$it"}""") }
    }
  }

  @Test
  fun `rejects layouts that are too big or too deep`() {
    val many = List(41) { """{"text":"a"}""" }.joinToString(",")
    assertThrows(TraySpecException::class.java) { parse("""{"row":[$many]}""") }
    val deep = """{"row":[""".repeat(7) + """{"text":"a"}""" + "]}".repeat(7)
    assertThrows(TraySpecException::class.java) { parse(deep) }
  }
}
