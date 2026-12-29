package io.ajora.notificationtray

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** Every image of a layout, decoded once at its largest use. */
internal class TrayImages private constructor(private val images: Map<String, Bitmap?>) {
  /** The image with its longer side at [size] pixels, or null if it could not be downloaded. */
  fun get(source: String, size: Int): Bitmap? {
    val image = images[source] ?: return null
    val scale = size.toFloat() / maxOf(image.width, image.height)
    return Bitmap.createScaledBitmap(image, side(image.width * scale), side(image.height * scale), true)
      .also { it.density = image.density }
  }

  companion object {
    // Android ends a broadcast after 10 seconds, and the notification still has to be posted.
    private const val DOWNLOAD_MS = 6_000L
    private const val SOCKET_MS = 4_000
    private const val MAX_DOWNLOAD_BYTES = 512 * 1024

    /** The layout that the config plugin made for an animation, or 0 for any other image. */
    @SuppressLint("DiscouragedApi")
    fun animation(context: Context, name: String): Int =
      if (name.startsWith("https://")) 0
      else context.resources.getIdentifier("ajora_animation_$name", "layout", context.packageName)

    /** Width and height of an animation with its longer side at [size] pixels, from the header of its first frame. */
    @SuppressLint("DiscouragedApi")
    fun frameSize(context: Context, name: String, size: Int): Pair<Int, Int> {
      val id = context.resources.getIdentifier("ajora_frame_${name}_1", "drawable", context.packageName)
      if (id == 0) throw TraySpecException("no frames of $name")
      val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeResource(context.resources, id, options)
      if (options.outWidth <= 0 || options.outHeight <= 0) throw TraySpecException("frames of $name could not be read")
      val scale = size.toFloat() / maxOf(options.outWidth, options.outHeight)
      return side(options.outWidth * scale) to side(options.outHeight * scale)
    }

    /** [sizes] is the largest size in pixels at which each source is shown. */
    suspend fun load(context: Context, sizes: Map<String, Int>): TrayImages = coroutineScope {
      TrayImages(
        sizes.map { (source, size) ->
          async(Dispatchers.IO) {
            val image = if (source.startsWith("https://")) download(source, size) else bundled(context, source, size)
            image?.density = context.resources.displayMetrics.densityDpi
            source to image
          }
        }.awaitAll().toMap()
      )
    }

    // The name comes from the push, so there is no R.drawable constant to use.
    @SuppressLint("DiscouragedApi")
    private fun bundled(context: Context, name: String, size: Int): Bitmap {
      fun find(drawable: String) = context.resources.getIdentifier(drawable, "drawable", context.packageName)
      // The first frame stands in for an animation.
      val id = find(name).takeIf { it != 0 } ?: find("ajora_frame_${name}_1")
      if (id == 0) throw TraySpecException("no bundled image $name")
      decode(size) { BitmapFactory.decodeResource(context.resources, id, it) }?.let { return it }

      // Vector drawables have no pixels to decode.
      val drawable = ContextCompat.getDrawable(context, id)
      if (drawable == null || drawable.intrinsicWidth <= 0 || drawable.intrinsicHeight <= 0) {
        throw TraySpecException("image $name could not be read")
      }
      val scale = size.toFloat() / maxOf(drawable.intrinsicWidth, drawable.intrinsicHeight)
      return drawable.toBitmap(side(drawable.intrinsicWidth * scale), side(drawable.intrinsicHeight * scale))
    }

    /** Null on any failure: a layout without a picture is better than no layout. */
    private suspend fun download(url: String, size: Int): Bitmap? {
      // Blocking calls ignore cancellation, so this scope is left behind when time is up.
      val result = CoroutineScope(Dispatchers.IO).async {
        runCatching {
          val bytes = fetch(url)
          decode(size) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
        }.getOrNull()
      }
      return withTimeoutOrNull(DOWNLOAD_MS) { result.await() }
    }

    private fun fetch(url: String): ByteArray {
      val connection = URL(url).openConnection() as HttpURLConnection
      connection.connectTimeout = SOCKET_MS
      connection.readTimeout = SOCKET_MS
      try {
        if (connection.responseCode != 200) throw TraySpecException("image returned ${connection.responseCode}")
        return connection.inputStream.use { input ->
          val out = ByteArrayOutputStream()
          val buffer = ByteArray(8192)
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_DOWNLOAD_BYTES) throw TraySpecException("image is over $MAX_DOWNLOAD_BYTES bytes")
          }
          out.toByteArray()
        }
      } finally {
        connection.disconnect()
      }
    }

    /** Decodes straight to [size], so a large file never fills the memory at its full size. */
    private fun decode(size: Int, read: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
      val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      read(options)
      val longest = maxOf(options.outWidth, options.outHeight)
      if (longest <= 0) return null
      options.inJustDecodeBounds = false
      options.inSampleSize = Integer.highestOneBit(maxOf(1, longest / size))
      options.inScaled = true
      options.inDensity = longest / options.inSampleSize
      options.inTargetDensity = size
      return read(options)
    }

    private fun side(value: Float) = value.roundToInt().coerceAtLeast(1)
  }
}
