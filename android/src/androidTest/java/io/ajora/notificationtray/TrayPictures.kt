package io.ajora.notificationtray

import android.app.NotificationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Posts real notifications and photographs the tray, because only the system
 * can show what it does with a layout. For emulators: the pictures show every
 * notification on the device. Fetch them with
 * `adb exec-out run-as io.ajora.notificationtray.test cat files/streak.png`.
 */
@RunWith(AndroidJUnit4::class)
class TrayPictures {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val manager = context.getSystemService(NotificationManager::class.java)

  private fun shell(command: String) =
    ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }

  @Test
  fun photograph() {
    if (Build.VERSION.SDK_INT >= 33) shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
    for (name in DESIGNS + "buttons") {
      val layout = if (name == "buttons") streak() else design(name)
      manager.cancelAll()
      manager.notify(1, runBlocking { drawOrKeep(context, data(layout)) { standard(name == "buttons") } })
      shell("cmd statusbar expand-notifications")
      Thread.sleep(2500)
      File(context.filesDir, "$name.png").outputStream().use {
        instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
      }
      shell("cmd statusbar collapse")
      Thread.sleep(800)
    }
    manager.cancelAll()
  }
}
