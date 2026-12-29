package io.ajora.notificationtray

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.messaging.RemoteMessage
import expo.modules.notifications.notifications.model.RemoteNotificationContent
import expo.modules.notifications.notifications.model.triggers.FirebaseNotificationTrigger
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Pushes as Firebase hands them over, from Expo's push service and sent directly. */
@RunWith(AndroidJUnit4::class)
class FirebaseMessageTest {
  private val message = RemoteMessage(
    Bundle().apply {
      putString("title", "Fallback title")
      putString("message", "Fallback text")
      putString("channelId", CHANNEL)
      putString("body", JSONObject().put("tray", streak()).toString())
    }
  )

  @Test
  fun is_read_by_expo_notifications() {
    val content = RemoteNotificationContent(message)
    assertEquals("Fallback title", content.title)
    assertEquals("Fallback text", content.text)
    assertEquals(CHANNEL, FirebaseNotificationTrigger(message).getNotificationChannel())
  }

  @Test
  fun draws_its_layout() {
    val standard = standard()
    val drawn = runBlocking { drawOrKeep(context, RemoteNotificationContent(message).body) { standard } }
    assertNotSame(standard, drawn)
    assertNotNull(drawn.bigContentView)
  }

  /** What Expo's push service sends: Firebase would show it without telling the app. */
  private fun fromExpo(body: String) = Bundle().apply {
    putString("gcm.n.e", "1")
    putString("gcm.n.title", "Fallback title")
    putString("gcm.n.body", "Fallback text")
    putString("gcm.n.tag", "streak")
    putString("gcm.n.android_channel_id", CHANNEL)
    putString("body", body)
  }

  @Test
  fun a_push_with_a_layout_is_taken_from_firebase_and_given_back_whole() {
    val sent = fromExpo(JSONObject().put("tray", streak()).toString())
    val extras = Bundle(sent)
    assertTrue(takeFromFirebase(extras))
    // This is how Firebase decides whether to show a message itself.
    assertNull(RemoteMessage(extras).notification)

    val message = giveBack(RemoteMessage(extras))!!
    assertEquals("Fallback title", message.notification?.title)
    assertEquals("Fallback text", message.notification?.body)
    assertEquals("streak", message.notification?.tag)
    assertEquals(RemoteMessage(sent).data, message.data)
    val drawn = runBlocking { drawOrKeep(context, RemoteNotificationContent(message).body) { standard() } }
    assertNotNull(drawn.bigContentView)
  }

  @Test
  fun a_tag_replaces_only_a_push_with_a_layout() {
    val withLayout = RemoteMessage(fromExpo(JSONObject().put("tray", streak()).toString()))
    assertEquals("streak", identifierFor(withLayout, "id"))
    assertEquals("id", identifierFor(RemoteMessage(fromExpo("{}")), "id"))
    assertEquals("id", identifierFor(message, "id"))
  }

  @Test
  fun every_other_push_is_left_to_firebase() {
    for (body in listOf("""{"type":"news"}""", """{"tray":null}""", """{"note":"a \"tray\" b"}""", "not json", "")) {
      val extras = fromExpo(body)
      assertFalse(body, takeFromFirebase(extras))
      assertEquals("1", extras.getString("gcm.n.e"))
    }
    assertFalse(takeFromFirebase(Bundle(message.toIntent().extras)))
    assertNull(giveBack(message))
  }
}
