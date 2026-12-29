package io.ajora.notificationtray

import android.content.Context
import android.util.Log
import expo.modules.notifications.notifications.model.Notification
import expo.modules.notifications.notifications.model.NotificationBehaviorRecord
import expo.modules.notifications.service.NotificationsService
import expo.modules.notifications.service.delegates.ExpoPresentationDelegate
import expo.modules.notifications.service.interfaces.PresentationDelegate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/** expo-notifications' receiver, with the drawing step replaced. */
class TrayNotificationsService : NotificationsService() {
  override fun getPresentationDelegate(context: Context): PresentationDelegate =
    TrayPresentationDelegate(context)
}

class TrayPresentationDelegate(context: Context) : ExpoPresentationDelegate(context) {
  override suspend fun createNotification(
    notification: Notification,
    notificationBehavior: NotificationBehaviorRecord?
  ): android.app.Notification =
    // The standard notification keeps its tap intent, buttons, channel and
    // extras. It is also what people see if the layout cannot be drawn.
    drawOrKeep(context, notification.notificationRequest.content.body) {
      super.createNotification(notification, notificationBehavior)
    }
}

private const val TAG = "NotificationTray"

/** Returns the result of [makeStandard] with the layout in `data.tray`, or that result itself if there is none or it cannot be drawn. */
internal suspend fun drawOrKeep(
  context: Context,
  data: JSONObject?,
  makeStandard: suspend () -> android.app.Notification
): android.app.Notification = coroutineScope {
  val tray = data?.opt("tray") ?: return@coroutineScope makeStandard()
  val renderer = TrayRenderer(context)
  val loading = async(Dispatchers.Default) {
    // Caught here, because a failure must not cancel the standard notification.
    runCatching {
      // FCM only carries strings, so a push sent without Expo's service has the layout as text.
      val spec = TraySpec.parse(tray as? JSONObject ?: JSONObject(tray.toString()))
      spec to renderer.load(spec)
    }
  }
  val standard = makeStandard()
  try {
    val (spec, images) = loading.await().getOrThrow()
    renderer.draw(spec, images, standard)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.w(TAG, "Layout not drawn, showing the standard notification: ${e.message}")
    standard
  } catch (e: OutOfMemoryError) {
    Log.w(TAG, "Not enough memory for the layout, showing the standard notification")
    standard
  }
}
