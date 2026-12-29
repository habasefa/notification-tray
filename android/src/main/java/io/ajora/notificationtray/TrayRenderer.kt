package io.ajora.notificationtray

import android.app.Notification
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Draws a [TraySpec] with RemoteViews, the only views Android allows in the tray. */
internal class TrayRenderer(
  private val context: Context,
  /** False for people who turned animations off in the phone's settings. */
  private val animates: Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
) {
  private val metrics = context.resources.displayMetrics
  // The tray follows the system's theme, which the app may override for itself.
  private val isDark =
    Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
  private val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

  suspend fun apply(spec: TraySpec, standard: Notification): Notification = draw(spec, load(spec), standard)

  /** The slow part that does not need the standard notification, so that both can be made at the same time. */
  suspend fun load(spec: TraySpec): TrayImages =
    TrayImages.load(context, imageSizes(listOfNotNull(spec.collapsed, spec.expanded)))

  suspend fun draw(spec: TraySpec, images: TrayImages, standard: Notification): Notification {
    val now = System.currentTimeMillis()
    if (spec.expiresAt != null && spec.expiresAt <= now) throw TraySpecException("already expired")

    val frame = when {
      !spec.fullCard -> Frame.INSET
      // Since Android 12 the system draws the card of every app. Before that a
      // layout can own it, but then loses the buttons, so those keep the card.
      Build.VERSION.SDK_INT < Build.VERSION_CODES.S && standard.actions.isNullOrEmpty() -> Frame.OWNED
      else -> Frame.SYSTEM
    }
    val expanded = spec.expanded ?: spec.collapsed
    val bitmaps = ConcurrentHashMap<Any, Bitmap>()
    val (small, big) = coroutineScope {
      val small = async { onLooperThread { Drawing(images, frame, bitmaps).fit(spec.collapsed, if (frame == Frame.OWNED) 64 else 48) } }
      val big = async { onLooperThread { Drawing(images, frame, bitmaps).fit(expanded, MAX_EXPANDED_DP) } }
      small.await() to big.await()
    }
    val bytes = bitmaps.values.sumOf { it.allocationByteCount }
    if (bytes > MAX_BITMAP_BYTES) throw TraySpecException("images need $bytes bytes")
    return NotificationCompat.Builder(context, standard)
      .setStyle(if (frame == Frame.OWNED) null else NotificationCompat.DecoratedCustomViewStyle())
      .setCustomContentView(small)
      .setCustomBigContentView(big)
      .apply {
        spec.expiresAt?.let { setTimeoutAfter(it - now) }
        if (spec.alertOnce) setOnlyAlertOnce(true)
        if (frame == Frame.OWNED) setCustomHeadsUpContentView(small)
      }
      .build()
      .apply {
        // The style of the standard notification survives in the extras, and
        // the system would still use it for some of its views.
        if (frame == Frame.OWNED) extras.remove(Notification.EXTRA_TEMPLATE)
      }
  }

  /** Who draws the card around the layout. */
  private enum class Frame { INSET, SYSTEM, OWNED }

  /** Building views needs a looper. The main one would make an open app stutter. */
  private suspend fun <T> onLooperThread(block: () -> T): T {
    val thread = HandlerThread("notification-tray").apply { start() }
    try {
      return withContext(Handler(thread.looper).asCoroutineDispatcher()) { block() }
    } finally {
      thread.quitSafely()
    }
  }

  private fun imageSizes(roots: List<TrayNode>): Map<String, Int> {
    val sizes = mutableMapOf<String, Int>()
    fun visit(node: TrayNode) {
      when (node) {
        is TrayNode.Box -> node.children.forEach(::visit)
        // The system decodes the frames of an animation itself.
        is TrayNode.Image -> if (animation(node) == 0) sizes[node.source] = maxOf(px(node.size), sizes[node.source] ?: 0)
        else -> Unit
      }
    }
    roots.forEach(::visit)
    return sizes
  }

  /** The layout that plays [node], or 0 if it is a still image. */
  private fun animation(node: TrayNode.Image): Int {
    // Before Android 12 an animation cannot be tinted, so it stays still.
    val canPlay = animates && (node.tint == null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    return if (canPlay) TrayImages.animation(context, node.source) else 0
  }

  private fun px(dp: Int) = (dp * metrics.density).roundToInt()

  /** Draws one of the two sizes. They share [bitmaps], so that a picture in both counts once. */
  private inner class Drawing(
    private val images: TrayImages,
    private val frame: Frame,
    private val bitmaps: ConcurrentHashMap<Any, Bitmap>
  ) {
    private val width = px(minOf(context.resources.configuration.screenWidthDp, MAX_WIDTH_DP) - if (frame == Frame.OWNED) 16 else 100)
    private var textScale = 1f
    /** Animations are measured by an empty view of their size, because this process has no use for the frames. */
    private var isMeasuring = true
    private var hasAnimation = false

    /**
     * Draws [root] with smaller text if a large font setting makes it too tall,
     * because the tray cuts off whatever is over [maxHeight].
     *
     * Building the views here also catches what the system could not draw. It
     * would drop the whole notification without telling the app.
     */
    fun fit(root: TrayNode, maxHeight: Int): RemoteViews {
      lateinit var views: RemoteViews
      isMeasuring = true
      hasAnimation = false
      for (scale in TEXT_SCALES) {
        textScale = scale
        views = card(root)
        val view = views.apply(context, FrameLayout(context))
        view.measure(
          MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        if (view.measuredHeight <= px(maxHeight)) break
      }
      isMeasuring = false
      return if (hasAnimation) card(root) else views
    }

    private fun card(root: TrayNode): RemoteViews {
      val box = root as? TrayNode.Box
      val content = when {
        // The system's card is the background. A color that does not follow
        // the theme would leave its text unreadable there, so it stays.
        frame == Frame.SYSTEM && box?.background?.followsTheme() == true ->
          box.copy(background = null, paddingX = 0, paddingY = 0)
        frame == Frame.OWNED && box != null -> box.copy(background = null)
        else -> root
      }
      val views = draw(content, isRoot = true) ?: throw TraySpecException("nothing to draw")
      if (frame != Frame.OWNED) return views
      return views(R.layout.ajora_tray_card).apply {
        removeAllViews(R.id.ajora_tray_node)
        addView(R.id.ajora_tray_node, views)
        box?.background?.let { setInt(R.id.ajora_tray_node, "setBackgroundColor", flat(it, box.fill)) }
      }
    }

    /** Null for an image that could not be downloaded, which is left out. */
    private fun draw(node: TrayNode, isRoot: Boolean = false, inColumn: Boolean = false): RemoteViews? = when (node) {
      is TrayNode.Box -> box(node, isRoot, inColumn)
      is TrayNode.Text -> text(node)
      is TrayNode.Image -> image(node)
      is TrayNode.Countdown -> countdown(node)
      is TrayNode.Progress -> progress(node)
      is TrayNode.Dots -> dots(node)
      is TrayNode.Space -> views(R.layout.ajora_tray_space).apply {
        setViewPadding(R.id.ajora_tray_node, px(node.size), px(node.size), 0, 0)
      }
    }

    private fun box(node: TrayNode.Box, isRoot: Boolean, inColumn: Boolean): RemoteViews {
      // A child's weight comes from its own XML, because RemoteViews cannot set one.
      val layout = when {
        isRoot -> if (node.horizontal) R.layout.ajora_tray_row else R.layout.ajora_tray_column_fill
        node.horizontal -> if (node.flex) R.layout.ajora_tray_row_flex else R.layout.ajora_tray_row
        // A progress bar is as wide as its column, which would be nothing if that fits its content.
        inColumn && node.children.any { it is TrayNode.Progress } -> R.layout.ajora_tray_column_fill
        else -> if (node.flex) R.layout.ajora_tray_column_flex else R.layout.ajora_tray_column
      }
      return views(layout).apply {
        // The system may draw into the views of an earlier notification.
        removeAllViews(R.id.ajora_tray_node)
        node.children.forEach { child -> draw(child, inColumn = !node.horizontal)?.let { addView(R.id.ajora_tray_node, it) } }
        node.background?.let { background(this, it, node.fill) }
        val x = px(node.paddingX)
        val y = px(node.paddingY)
        // A fading background has no visible edge at the start, so its content lines up with what is around it.
        val start = if (node.background != null && node.fill == TrayFill.FADE && CAN_TINT) 0 else x
        setViewPadding(R.id.ajora_tray_node, if (isRtl) x else start, y, if (isRtl) start else x, y)
      }
    }

    private fun text(node: TrayNode.Text) =
      views(if (node.flex) R.layout.ajora_tray_text_flex else R.layout.ajora_tray_text).apply {
        val text = if (!node.bold) node.text else SpannableString(node.text).apply {
          setSpan(StyleSpan(Typeface.BOLD), 0, length, 0)
        }
        setTextViewText(R.id.ajora_tray_node, text)
        setInt(R.id.ajora_tray_node, "setMaxLines", node.lines)
        textStyle(this, node.size, node.color)
      }

    private fun countdown(node: TrayNode.Countdown): RemoteViews {
      val left = node.until - System.currentTimeMillis()
      if (left <= 0) throw TraySpecException("countdown already ended")
      return views(R.layout.ajora_tray_countdown).apply {
        setChronometer(R.id.ajora_tray_node, SystemClock.elapsedRealtime() + left, null, true)
        setChronometerCountDown(R.id.ajora_tray_node, true)
        textStyle(this, node.size, node.color)
      }
    }

    private fun progress(node: TrayNode.Progress): RemoteViews {
      if (node.color != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return views(R.layout.ajora_tray_progress_picture).apply {
          setImageViewBitmap(R.id.ajora_tray_node, bitmaps.computeIfAbsent(node) { drawBar(node, width - px(32), px(8), isDark, isRtl) })
          setContentDescription(R.id.ajora_tray_node, "${node.value * 100L / node.max}%")
        }
      }
      return progressBar(node)
    }

    private fun progressBar(node: TrayNode.Progress) = views(R.layout.ajora_tray_progress).apply {
      setProgressBar(R.id.ajora_tray_node, node.max, node.value, false)
      if (node.color != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColorStateList(
          R.id.ajora_tray_node,
          "setProgressTintList",
          ColorStateList.valueOf(node.color.light),
          ColorStateList.valueOf(node.color.dark)
        )
      }
    }

    private fun image(node: TrayNode.Image): RemoteViews? {
      val size = px(node.size)
      val animation = animation(node)
      if (animation != 0) return animation(node, animation, size)

      val bitmap = bitmaps[node.source to size]
        ?: images.get(node.source, size)?.let { bitmaps.putIfAbsent(node.source to size, it) ?: it }
        ?: return null
      return imageView(node.label).apply {
        setImageViewBitmap(R.id.ajora_tray_node, bitmap)
        node.tint?.let { color(this, "setColorFilter", it) }
      }
    }

    private fun animation(node: TrayNode.Image, layout: Int, size: Int): RemoteViews {
      hasAnimation = true
      val (width, height) = TrayImages.frameSize(context, node.source, size)
      if (isMeasuring) return views(R.layout.ajora_tray_space).apply { setViewPadding(R.id.ajora_tray_node, width, height, 0, 0) }
      return views(layout).apply {
        setViewPadding(R.id.ajora_tray_size, width, height, 0, 0)
        node.label?.let { setContentDescription(R.id.ajora_tray_node, it) }
        if (node.tint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          setColorStateList(
            R.id.ajora_tray_animation,
            "setIndeterminateTintList",
            ColorStateList.valueOf(node.tint.light),
            ColorStateList.valueOf(node.tint.dark)
          )
        }
      }
    }

    private fun dots(node: TrayNode.Dots) = imageView(node.label).apply {
      fun picture(dark: Boolean) = bitmaps.computeIfAbsent(node to dark) {
        drawDots(node, px(node.size).toFloat(), width - px(24), dark, isRtl).also { it.density = metrics.densityDpi }
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setIcon(
          R.id.ajora_tray_node,
          "setImageIcon",
          Icon.createWithBitmap(picture(dark = false)),
          Icon.createWithBitmap(picture(dark = true))
        )
      } else {
        setImageViewBitmap(R.id.ajora_tray_node, picture(isDark))
      }
    }

    private fun imageView(label: String?) =
      views(if (label == null) R.layout.ajora_tray_image_silent else R.layout.ajora_tray_image).apply {
        label?.let { setContentDescription(R.id.ajora_tray_node, it) }
      }

    private fun textStyle(views: RemoteViews, size: Float, color: TrayColor?) {
      views.setTextViewTextSize(R.id.ajora_tray_node, TypedValue.COMPLEX_UNIT_SP, size * textScale)
      color?.let { color(views, "setTextColor", it) }
    }

    private fun color(views: RemoteViews, method: String, color: TrayColor) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Follows the theme even if it changes while the notification is showing.
        views.setColorInt(R.id.ajora_tray_node, method, color.light, color.dark)
      } else {
        views.setInt(R.id.ajora_tray_node, method, color.pick(isDark))
      }
    }

    private fun background(views: RemoteViews, color: TrayColor, fill: TrayFill) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setInt(R.id.ajora_tray_node, "setBackgroundResource", fill.drawable)
        views.setColorStateList(
          R.id.ajora_tray_node,
          "setBackgroundTintList",
          ColorStateList.valueOf(color.light),
          ColorStateList.valueOf(color.dark)
        )
        // Multiplies, so that a drawable can have shades of the color.
        views.setBlendMode(R.id.ajora_tray_node, "setBackgroundTintBlendMode", BlendMode.MODULATE)
      } else {
        views.setInt(R.id.ajora_tray_node, "setBackgroundColor", flat(color, fill))
      }
    }

    /** Tinting needs Android 12, so older phones get square corners, and a light wash in place of a gradient. */
    private fun flat(color: TrayColor, fill: TrayFill): Int {
      val solid = color.pick(isDark)
      return if (fill.isSheer) ColorUtils.setAlphaComponent(solid, 0x33) else solid
    }

    private fun views(layout: Int) = RemoteViews(context.packageName, layout)
  }

  private companion object {
    val CAN_TINT = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val TEXT_SCALES = floatArrayOf(1f, 0.85f, 0.7f, 0.6f)
    const val MAX_EXPANDED_DP = 252
    /** The tray is no wider than this on tablets and unfolded phones. */
    const val MAX_WIDTH_DP = 420
    /** Android removes the layout of a notification with 5 MB of pictures. */
    const val MAX_BITMAP_BYTES = 4_000_000
  }
}

internal fun TrayColor.pick(dark: Boolean) = if (dark) this.dark else light

private fun TrayColor.followsTheme() =
  ColorUtils.calculateLuminance(light or 0xFF000000.toInt()) > 0.5 && ColorUtils.calculateLuminance(dark or 0xFF000000.toInt()) < 0.2
