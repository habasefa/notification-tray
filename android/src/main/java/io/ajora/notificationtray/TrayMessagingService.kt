package io.ajora.notificationtray

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.RemoteMessage
import expo.modules.notifications.notifications.interfaces.INotificationContent
import expo.modules.notifications.notifications.model.Notification
import expo.modules.notifications.notifications.model.NotificationRequest
import expo.modules.notifications.notifications.model.RemoteNotificationContent
import expo.modules.notifications.notifications.model.triggers.FirebaseNotificationTrigger
import expo.modules.notifications.service.ExpoFirebaseMessagingService
import expo.modules.notifications.service.NotificationsService
import expo.modules.notifications.service.delegates.FirebaseMessagingDelegate
import org.json.JSONException
import org.json.JSONObject
import java.util.Date

/**
 * expo-notifications' service for pushes, which also gets those that Firebase would show itself.
 *
 * While the app is in the background, Firebase shows a message with a title and text on its own, and the app never hears
 * of it. Expo's push service sends such messages. So the mark that makes Firebase do that is taken off a message with a
 * layout before Firebase looks at it, and put back afterwards. Messages without a layout are not touched.
 */
class TrayMessagingService : ExpoFirebaseMessagingService() {
  override val firebaseMessagingDelegate by lazy { TrayMessagingDelegate(this) }

  override fun handleIntent(intent: Intent) {
    val extras = intent.extras
    if (extras != null && takeFromFirebase(extras)) intent.replaceExtras(extras)
    super.handleIntent(intent)
  }
}

class TrayMessagingDelegate(context: Context) : FirebaseMessagingDelegate(context) {
  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    val message = giveBack(remoteMessage)
    // An open app decides in JavaScript whether to show it, as for any push.
    if (message == null || ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
      super.onMessageReceived(message ?: remoteMessage)
      return
    }
    // Like Firebase, this shows the notification without running background tasks.
    val request = createNotificationRequest(
      getNotificationIdentifier(message),
      RemoteNotificationContent(message),
      FirebaseNotificationTrigger(message)
    )
    NotificationsService.present(context, Notification(request, Date(message.sentTime)))
  }

  /** expo-notifications does not use the push's `tag`, so an update would show beside the notification it replaces. */
  override fun createNotificationRequest(
    identifier: String,
    content: INotificationContent,
    notificationTrigger: FirebaseNotificationTrigger
  ): NotificationRequest =
    super.createNotificationRequest(identifierFor(notificationTrigger.remoteMessage, identifier), content, notificationTrigger)
}

/** The `tag` of a message with a layout, or else [standard]. */
internal fun identifierFor(message: RemoteMessage, standard: String): String =
  message.notification?.tag?.takeIf { hasLayout(message.data["body"]) } ?: standard

/** Set to "1" on a message that Firebase shows by itself. The second is from older servers. */
private val FIREBASE_SHOWS = listOf("gcm.n.e", "gcm.notification.e")
/** RemoteMessage leaves keys that start with "gcm." out of the app's data. */
private const val TAKEN = "gcm.ajora.taken"

/** Changes [extras] so that Firebase passes the message on. False if it has no layout or is passed on anyway. */
internal fun takeFromFirebase(extras: Bundle): Boolean {
  val key = FIREBASE_SHOWS.find { extras.getString(it) == "1" } ?: return false
  if (!hasLayout(extras.getString("body"))) return false
  extras.remove(key)
  extras.putString(TAKEN, key)
  return true
}

/** The message as it was sent, or null if it was not taken from Firebase. */
internal fun giveBack(message: RemoteMessage): RemoteMessage? {
  val extras = message.toIntent().extras ?: return null
  val key = extras.getString(TAKEN) ?: return null
  extras.remove(TAKEN)
  extras.putString(key, "1")
  return RemoteMessage(extras)
}

private fun hasLayout(body: String?): Boolean =
  try {
    body != null && "\"tray\"" in body && !JSONObject(body).isNull("tray")
  } catch (_: JSONException) {
    false
  }
