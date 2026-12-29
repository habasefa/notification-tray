package io.ajora.notificationtray

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.view.descendants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prints what a layout costs on top of a standard notification. Run it on its
 * own, because the first draw has to be the first in the process.
 */
@RunWith(AndroidJUnit4::class)
class TrayBenchmark {
  @Test
  fun measure() {
    val still = streak().toString()
    // The animation first, because the first draw of a process is the one that people wait for.
    report("animation", still.replace("tray_flame", "tray_blaze"))
    report("still", still)
  }

  private fun report(name: String, json: String) {
    val standard = standard()
    val spec = { TraySpec.parse(JSONObject(json)) }
    val draw = { runBlocking { TrayRenderer(context).apply(spec(), standard) } }

    val first = time { draw() }
    val stall = MainThreadStall().apply { start() }
    val runs = List(40) { time { draw() } }.sorted()
    val blocked = stall.stop()
    val notification = draw()
    val parcel = Parcel.obtain()
    // Shared memory for the pictures is counted by the size of the bitmaps, not by the parcel.
    val post = List(9) { time { parcel.setDataPosition(0); notification.writeToParcel(parcel, 0) } }.sorted()[4]
    parcel.recycle()
    Log.i(
      "TRAY_BENCH",
      "api=${Build.VERSION.SDK_INT} $name first=%.0fms median=%.1fms p95=%.1fms parcel=%.1fms mainThreadStall=%dms pictures=%dKB".format(
        first, runs[20], runs[38], post, blocked, pictureBytes(notification) / 1024
      )
    )
  }

  private fun pictureBytes(notification: Notification): Int {
    val pictures = mutableSetOf<Bitmap>()
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      for (views in listOf(notification.contentView, notification.bigContentView)) {
        val root = views.apply(context, FrameLayout(context)) as ViewGroup
        root.descendants.filterIsInstance<ImageView>().forEach { view ->
          (view.drawable as? BitmapDrawable)?.let { pictures += it.bitmap }
        }
      }
    }
    return pictures.sumOf { it.allocationByteCount }
  }

  private fun time(block: () -> Unit): Double {
    val start = System.nanoTime()
    block()
    return (System.nanoTime() - start) / 1e6
  }

  /** The longest time that the main thread could not run anything else. */
  private class MainThreadStall {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var longest = 0L
    @Volatile private var running = true
    private var last = 0L
    private val tick = object : Runnable {
      override fun run() {
        val now = SystemClock.uptimeMillis()
        longest = maxOf(longest, now - last - 2)
        last = now
        if (running) main.postDelayed(this, 2)
      }
    }

    fun start() {
      last = SystemClock.uptimeMillis()
      main.post(tick)
    }

    fun stop(): Long {
      running = false
      return longest
    }
  }
}
