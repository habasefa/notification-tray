package io.ajora.notificationtray

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class NotificationTrayModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("AjoraNotificationTray")

    /** The newest layout version this build can draw, for the server to check. */
    Constant("specVersion") { TraySpec.VERSION }
  }
}
