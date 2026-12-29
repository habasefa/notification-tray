package io.ajora.notificationtray

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject

const val CHANNEL = "test"

val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

fun standard(buttons: Boolean = false): Notification {
  if (Build.VERSION.SDK_INT >= 26) {
    context.getSystemService(NotificationManager::class.java)
      .createNotificationChannel(NotificationChannel(CHANNEL, CHANNEL, NotificationManager.IMPORTANCE_DEFAULT))
  }
  return NotificationCompat.Builder(context, CHANNEL)
    .setSmallIcon(android.R.drawable.ic_dialog_info)
    .setContentTitle("Standard title")
    .setContentText("Standard text")
    // expo-notifications gives every notification this style.
    .setStyle(NotificationCompat.BigTextStyle().bigText("Standard text"))
    .apply {
      if (buttons) {
        val intent = PendingIntent.getActivity(context, 0, Intent("test"), PendingIntent.FLAG_IMMUTABLE)
        addAction(0, "Study now", intent)
      }
    }
    .build()
}

val DESIGNS = listOf("streak", "countdown", "progress", "reward")

fun streak() = design("streak")

/** What the ready-made designs in src make. `npm run fixture` writes the files. */
fun design(name: String): JSONObject {
  val text = InstrumentationRegistry.getInstrumentation().context.assets.open("$name.json")
    .bufferedReader().use { it.readText() }
  return JSONObject(text.replace("1000000000000", (System.currentTimeMillis() + 3_600_000).toString()))
}

fun data(tray: Any) = JSONObject().put("tray", tray)
