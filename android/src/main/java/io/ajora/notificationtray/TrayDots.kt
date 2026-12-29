package io.ajora.notificationtray

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

private const val GAP = 0.32f

/** A progress bar as a picture, for Android versions where a push cannot color a real one. */
internal fun drawBar(node: TrayNode.Progress, width: Int, height: Int, dark: Boolean, rtl: Boolean): Bitmap {
  val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  val radius = height / 2f
  canvas.drawRoundRect(0f, 0f, width.toFloat(), radius * 2, radius, radius, paint.apply { color = 0x40808080 })
  val filled = width * node.value.toFloat() / node.max
  if (filled > 0) {
    val start = if (rtl) width - filled else 0f
    canvas.drawRoundRect(start, 0f, start + filled, radius * 2, radius, radius, paint.apply { color = node.color!!.pick(dark) })
  }
  return bitmap
}

/**
 * Draws a row of circles as one picture, because RemoteViews has no view for
 * them. [diameter] shrinks if the row would be wider than [maxWidth].
 */
internal fun drawDots(node: TrayNode.Dots, diameter: Float, maxWidth: Int, dark: Boolean, rtl: Boolean): Bitmap {
  val count = node.items.size
  val size = minOf(diameter, maxWidth / (count + GAP * (count - 1)))
  val gap = size * GAP
  val labelHeight = if (node.items.any { it.label != null }) size * 0.62f else 0f
  val width = (size * count + gap * (count - 1)).roundToInt()
  val bitmap = Bitmap.createBitmap(width, (size + labelHeight).roundToInt(), Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val accent = node.color.pick(dark)
  val ink = node.labelColor?.pick(dark) ?: if (dark) Color.WHITE else Color.BLACK
  val tickColor = if (ColorUtils.calculateLuminance(accent) > 0.4) 0xFF19191B.toInt() else Color.WHITE
  val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = size * 0.1f
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }
  val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = Paint.Align.CENTER
    textSize = size * 0.44f
    color = ColorUtils.setAlphaComponent(ink, 0xB3)
    // Longer labels, such as "Mon", get smaller instead of running into each other.
    val widest = node.items.maxOf { it.label?.let(::measureText) ?: 0f }
    if (widest > size + gap / 2) textSize *= (size + gap / 2) / widest
  }

  node.items.forEachIndexed { index, dot ->
    val x = (if (rtl) count - 1 - index else index) * (size + gap) + size / 2
    val y = labelHeight + size / 2
    dot.label?.let { canvas.drawText(it, x, labelHeight * 0.68f, label) }
    when (dot.state) {
      Dot.State.EMPTY ->
        canvas.drawCircle(x, y, size / 2, fill.apply { color = ColorUtils.setAlphaComponent(ink, 0x2E) })
      Dot.State.CURRENT ->
        canvas.drawCircle(x, y, (size - line.strokeWidth) / 2, line.apply { color = accent })
      Dot.State.DONE -> {
        canvas.drawCircle(x, y, size / 2, fill.apply { color = accent })
        val tick = Path().apply {
          moveTo(x - size * 0.2f, y + size * 0.01f)
          lineTo(x - size * 0.05f, y + size * 0.16f)
          lineTo(x + size * 0.22f, y - size * 0.14f)
        }
        canvas.drawPath(tick, line.apply { color = tickColor })
      }
    }
  }
  return bitmap
}
