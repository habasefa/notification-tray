package io.ajora.notificationtray

import android.app.Notification
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AnimationDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrayRendererTest {
  private val ownsCard = Build.VERSION.SDK_INT < 31

  private fun draw(tray: Any, standard: Notification = standard(), context: android.content.Context = io.ajora.notificationtray.context) =
    runBlocking { drawOrKeep(context, data(tray)) { standard } }

  private fun layout(collapsed: String, rest: String = "") = JSONObject("""{"v":1,"collapsed":$collapsed$rest}""")

  /** Plays animations even where the device's settings turn them off, as on many test devices. */
  private fun play(collapsed: String) =
    runBlocking { TrayRenderer(context, animates = true).apply(TraySpec.parse(layout(collapsed)), standard()) }

  private fun inflate(notification: Notification, expanded: Boolean = false): View {
    lateinit var view: View
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val views = if (expanded) notification.bigContentView else notification.contentView
      view = views.apply(context, FrameLayout(context))
      val width = (311 * context.resources.displayMetrics.density).toInt()
      view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), 0)
      view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }
    return view
  }

  private inline fun <reified T : View> View.all(): List<T> =
    (sequenceOf(this) + ((this as? ViewGroup)?.descendants ?: emptySequence())).filterIsInstance<T>().toList()

  private fun texts(view: View) = view.all<TextView>().filter { it !is Chronometer }.map { it.text.toString() }

  @Test
  fun draws_the_streak_in_both_sizes() {
    val drawn = draw(streak())
    assertTrue("12-day streak 🔥" in texts(inflate(drawn)))
    val big = inflate(drawn, expanded = true)
    assertTrue("One short lesson today keeps it alive." in texts(big))
    assertEquals(1, big.all<Chronometer>().size)
    assertTrue(big.all<ImageView>().any { it.contentDescription == "5 of 7 days done this week" })
  }

  @Test
  fun every_design_fits_without_smaller_text() {
    val density = context.resources.displayMetrics.density
    for (name in DESIGNS) {
      val drawn = draw(design(name))
      assertNotNull(name, drawn.bigContentView)
      val small = inflate(drawn)
      val big = inflate(drawn, expanded = true)
      val limit = if (ownsCard) 64 else 48
      assertTrue("$name ${small.height / density}dp", small.height <= limit * density + 1)
      assertTrue("$name ${big.height / density}dp", big.height <= 252 * density + 1)
      val title = small.all<TextView>().first()
      val expected = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 15f, context.resources.displayMetrics)
      assertEquals(name, expected, title.textSize, 0.5f)
    }
  }

  @Test
  fun alerts_once_only_when_the_layout_asks() {
    fun isQuiet(name: String) = draw(design(name)).flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
    assertTrue(isQuiet("progress"))
    assertTrue(!isQuiet("streak"))
  }

  @Test
  fun colors_a_progress_bar_on_every_version() {
    val view = inflate(draw(layout("""{"progress":1,"max":4,"color":"#ff0000"}""")))
    val bar = view.all<View>().single { it is ProgressBar || it is ImageView }
    val picture = Bitmap.createBitmap(bar.width, bar.height, Bitmap.Config.ARGB_8888).also { bar.draw(android.graphics.Canvas(it)) }
    val y = bar.height / 2
    assertEquals(Color.RED, picture.getPixel(bar.width / 8, y))
    assertTrue(picture.getPixel(bar.width / 2, y) != Color.RED)
    if (bar is ImageView) assertEquals("25%", bar.contentDescription)
  }

  @Test
  fun a_progress_bar_is_as_wide_as_the_text_beside_the_picture() {
    val drawn = draw(design("progress"))
    for (view in listOf(inflate(drawn), inflate(drawn, expanded = true))) {
      val height = (8 * context.resources.displayMetrics.density).toInt()
      val bar = view.all<View>().single { it is ProgressBar || (it is ImageView && it.height in height - 1..height + 1) }
      assertTrue("${bar.width} of ${view.width}", bar.width > view.width / 2)
    }
  }

  /** The opacity of a red background from its left edge to its right, half way down. */
  private fun opacity(fill: String): List<Int> {
    val view = inflate(draw(layout("""{"row":[{"space":60}],"background":"#ff0000","fill":"$fill","padding":[10,30]}""")))
    val box = view.all<View>().first { it.id == R.id.ajora_tray_node && it.background != null }
    val picture = Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888)
    box.background.setBounds(0, 0, box.width, box.height)
    box.background.draw(android.graphics.Canvas(picture))
    return List(box.width) { picture.getPixel(it, box.height / 2) }.onEach {
      if (Color.alpha(it) > 200) assertTrue(Color.red(it) > 240 && Color.green(it) < 10)
    }.map(Color::alpha)
  }

  @Test
  fun spreads_a_background_as_its_fill_says() {
    val dp = context.resources.displayMetrics.density
    assertTrue(opacity("solid").drop(2).dropLast(2).all { it == 255 })
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      assertTrue(opacity("frame").all { it == 255 })
      for (sheer in listOf("glow", "fade")) assertTrue(opacity(sheer).all { it in 40..60 })
      return
    }
    val frame = opacity("frame")
    assertEquals(255, frame[(0.7f * dp).toInt()])
    assertEquals(0, frame[(2.8f * dp).toInt()])
    assertEquals(255, frame[frame.size / 2])
    val fade = opacity("fade")
    assertTrue(fade[2] < 10 && fade[fade.size - 3] > 200)
    val glow = opacity("glow")
    assertTrue("${glow[2]} ${glow[glow.size / 2]}", glow[2] > 100 && glow[glow.size / 2] < 60)
    assertEquals(glow[2].toFloat(), glow[glow.size - 3].toFloat(), 6f)
  }

  @Test
  fun a_spotlight_is_deepest_at_the_start_and_lit_at_the_end() {
    val view = inflate(draw(layout("""{"row":[{"space":60}],"background":"#ff0000","fill":"spotlight","padding":[10,30]}""")))
    val box = view.all<View>().first { it.id == R.id.ajora_tray_node && it.background != null }
    val picture = Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888)
    box.background.setBounds(0, 0, box.width, box.height)
    box.background.draw(android.graphics.Canvas(picture))
    val (start, end) = listOf(0.1f, 0.85f).map { picture.getPixel((box.width * it).toInt(), (box.height * 0.45f).toInt()) }
    for (color in listOf(start, end)) assertTrue(Color.alpha(color) == 255 && Color.green(color) < 10)
    assertTrue(Color.red(end) > 240)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) assertTrue(Color.red(start) in 80..140)
  }

  @Test
  fun a_whole_card_with_a_see_through_fill_is_a_light_wash_before_android_12() {
    if (!ownsCard) return
    for ((fill, opacity) in listOf("solid" to 255, "glow" to 0x33)) {
      val tray = layout("""{"row":[{"text":"a"}],"background":"#ff0000","fill":"$fill"}""", ""","fullCard":true""")
      val color = inflate(draw(tray)).all<View>().firstNotNullOf { it.background as? android.graphics.drawable.ColorDrawable }.color
      assertEquals(fill, opacity, Color.alpha(color))
    }
  }

  @Test
  fun an_unknown_fill_shows_the_standard_notification() {
    val standard = standard()
    assertSame(standard, draw(layout("""{"row":[{"text":"a"}],"background":"#ff0000","fill":"dots"}"""), standard))
  }

  @Test
  fun a_large_progress_does_not_overflow() {
    val view = inflate(draw(layout("""{"progress":2000000000,"max":2000000000,"color":"#ff0000"}""")))
    view.all<ImageView>().firstOrNull()?.let { assertEquals("100%", it.contentDescription) }
  }

  @Test
  fun keeps_title_buttons_and_channel_of_the_standard_notification() {
    val drawn = draw(streak(), standard(buttons = true))
    assertEquals("Standard title", drawn.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    assertEquals("Study now", drawn.actions.single().title.toString())
    if (Build.VERSION.SDK_INT >= 26) assertEquals(CHANNEL, drawn.channelId)
  }

  @Test
  fun disappears_when_the_clock_ends() {
    if (Build.VERSION.SDK_INT < 26) return
    assertTrue(draw(streak()).timeoutAfter in 3_500_000..3_600_000)
  }

  @Test
  fun owns_the_card_only_where_android_allows_it_and_no_buttons_would_be_lost() {
    val style = { n: Notification -> n.extras.getString(Notification.EXTRA_TEMPLATE) }
    assertEquals(ownsCard, style(draw(streak())) == null)
    assertNotNull(style(draw(streak(), standard(buttons = true))))
    assertNotNull(style(draw(layout("""{"text":"a"}"""))))
  }

  @Test
  fun pops_up_with_the_layout_too() {
    val drawn = draw(streak())
    val popUp = Notification.Builder.recoverBuilder(context, drawn).createHeadsUpContentView() ?: return
    assertTrue("12-day streak 🔥" in texts(inflate(Notification().apply { contentView = popUp })))
  }

  @Test
  fun keeps_a_background_whose_text_would_be_unreadable_on_the_system_card() {
    fun isPadded(background: String): Boolean {
      val tray = layout("""{"row":[{"text":"a"}],"background":$background,"padding":10}""", ""","fullCard":true""")
      val root = draw(tray, standard(buttons = true)).contentView
      return inflate(Notification().apply { contentView = root }).all<ViewGroup>().any { it.paddingLeft > 0 }
    }
    // Before Android 12 the builder already puts its own padded views around the layout.
    if (Build.VERSION.SDK_INT < 31) return
    assertTrue(isPadded("\"#5b2bd9\""))
    assertTrue(!isPadded("""["#ffffff","#000000"]"""))
  }

  @Test
  fun shows_the_standard_notification_when_a_layout_cannot_be_drawn() {
    val standard = standard()
    val now = System.currentTimeMillis()
    val bad = listOf<Any>(
      layout("""{"video":"a"}"""),
      layout("""{"image":"not_bundled"}"""),
      layout("""{"countdown":${now - 1000}}"""),
      layout("""{"text":"a"}""", ""","expiresAt":${now - 1000}"""),
      JSONObject("""{"v":99,"collapsed":{"text":"a"}}"""),
      "not json",
      42,
      JSONArray(),
      JSONObject.NULL
    )
    bad.forEach { assertSame("$it", standard, draw(it, standard)) }
    runBlocking {
      assertSame(standard, drawOrKeep(context, null) { standard })
      assertSame(standard, drawOrKeep(context, JSONObject()) { standard })
    }
  }

  @Test
  fun refuses_more_pictures_than_android_keeps() {
    val images = (1..12).joinToString(",") { """{"image":"tray_flame","size":${160 - it}}""" }
    val standard = standard()
    if (context.resources.displayMetrics.density >= 2.5f) assertSame(standard, draw(layout("""{"row":[$images]}"""), standard))
  }

  @Test
  fun reads_a_layout_that_arrives_as_text() {
    assertTrue("12-day streak 🔥" in texts(inflate(draw(streak().toString()))))
  }

  @Test
  fun plays_an_animation_at_the_size_of_the_layout() {
    val view = inflate(play("""{"row":[{"image":"tray_blaze","size":44,"label":"A flame"}]}"""))
    val animation = view.all<ProgressBar>().single()
    val size = 44 * context.resources.displayMetrics.density
    assertEquals(size, animation.width.toFloat(), 1f)
    assertEquals(size, animation.height.toFloat(), 1f)
    assertEquals(6, (animation.indeterminateDrawable as AnimationDrawable).numberOfFrames)
    assertEquals("A flame", (animation.parent as View).contentDescription)
  }

  @Test
  fun shows_the_first_frame_when_animations_are_off() {
    val spec = TraySpec.parse(layout("""{"image":"tray_blaze","label":"A flame"}"""))
    val view = inflate(runBlocking { TrayRenderer(context, animates = false).apply(spec, standard()) })
    assertEquals(0, view.all<ProgressBar>().size)
    assertEquals("A flame", view.all<ImageView>().single().contentDescription)
  }

  @Test
  fun tints_a_still_image() {
    val view = inflate(draw(layout("""{"image":"tray_logo","tint":"#ff0000"}""")))
    val image = view.all<ImageView>().first { it.drawable != null }
    val picture = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also { image.draw(android.graphics.Canvas(it)) }
    val colors = (0 until picture.width).map { picture.getPixel(it, picture.height / 2) }.filter { Color.alpha(it) == 255 }
    assertTrue(colors.isNotEmpty() && colors.all { it == Color.RED })
  }

  @Test
  fun tints_an_animation_or_keeps_it_still() {
    val view = inflate(play("""{"image":"tray_blaze","tint":"#ff0000"}"""))
    if (Build.VERSION.SDK_INT >= 31) {
      assertEquals(Color.RED, view.all<ProgressBar>().single().indeterminateTintList?.defaultColor)
    } else {
      assertEquals(0, view.all<ProgressBar>().size)
    }
  }

  @Test
  fun leaves_out_an_image_that_cannot_be_downloaded() {
    val drawn = draw(layout("""{"row":[{"image":"https://localhost:1/a.png"},{"text":"still here"}]}"""))
    val view = inflate(drawn)
    assertTrue("still here" in texts(view))
  }

  @Test
  fun scales_bundled_images_and_vectors_to_their_longer_side() = runBlocking {
    val images = TrayImages.load(context, mapOf("tray_flame" to 100, "tray_vector" to 100))
    val sizes = { bitmap: Bitmap? -> bitmap!!.width to bitmap.height }
    assertEquals(100 to 100, sizes(images.get("tray_flame", 100)))
    // A vector's own size is rounded to whole pixels before it is scaled.
    assertTrue(sizes(images.get("tray_vector", 100)).let { it.first == 100 && it.second in 49..51 })
    assertEquals(30 to 30, sizes(images.get("tray_flame", 30)))
  }

  @Test
  fun shrinks_the_text_until_a_large_font_setting_fits() {
    val large = context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = 2f })
    val density = context.resources.displayMetrics.density
    val drawn = draw(layout("""{"column":[{"text":"One","size":15},{"text":"Two","size":13}]}"""), context = large)
    lateinit var view: View
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      view = drawn.contentView.apply(large, FrameLayout(large))
      view.measure(View.MeasureSpec.makeMeasureSpec((311 * density).toInt(), View.MeasureSpec.EXACTLY), 0)
    }
    val column = view.all<TextView>().first { it.text.toString() == "One" }.parent as View
    assertTrue("${column.measuredHeight / density}dp", column.measuredHeight <= 48 * density + 1)
  }

  @Test
  fun mirrors_the_week_for_right_to_left_languages() {
    val dots = TraySpec.parse(layout("""{"dots":[1,0],"color":"#ff0000","labelColor":"#0000ff"}""")).collapsed as TrayNode.Dots
    fun firstIsDone(rtl: Boolean) = drawDots(dots, 40f, 1000, dark = false, rtl = rtl).let { Color.red(it.getPixel(20, 4)) > 200 }
    assertTrue(firstIsDone(rtl = false))
    assertTrue(!firstIsDone(rtl = true))
  }

  @Test
  fun keeps_a_long_week_inside_the_card() {
    val dots = TraySpec.parse(
      layout("""{"dots":[1,1,1,1,1,1,1,1,1,1,1,1,1,1],"labels":["Monday","Wednesday"],"size":40,"color":"#ff0000"}""")
    ).collapsed as TrayNode.Dots
    assertTrue(drawDots(dots, 140f, 800, dark = true, rtl = false).width <= 801)
  }

  @Test
  fun draws_many_at_once() = runBlocking {
    val drawn = List(20) { async(kotlinx.coroutines.Dispatchers.Default) { drawOrKeep(context, data(streak())) { standard() } } }.awaitAll()
    drawn.forEach { assertTrue("12-day streak 🔥" in texts(inflate(it))) }
    assertNull(drawn.firstOrNull { it.bigContentView == null })
  }
}
