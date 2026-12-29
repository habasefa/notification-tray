package io.ajora.notificationtray

import org.json.JSONArray
import org.json.JSONObject

class TraySpecException(message: String) : IllegalArgumentException(message)

/** One color, or a light and dark pair. Values are ARGB. */
data class TrayColor(val light: Int, val dark: Int)

/** How a background's color is spread. */
enum class TrayFill(val drawable: Int, /** The text on it is on the system's card more than on the color. */ val isSheer: Boolean) {
  SOLID(R.drawable.ajora_tray_background, false),
  FADE(R.drawable.ajora_tray_fade, true),
  GLOW(R.drawable.ajora_tray_glow, true),
  FRAME(R.drawable.ajora_tray_frame, false),
  SPOTLIGHT(R.drawable.ajora_tray_spotlight, false)
}

sealed interface TrayNode {
  data class Box(
    val horizontal: Boolean,
    val children: List<TrayNode>,
    val flex: Boolean,
    val background: TrayColor?,
    val fill: TrayFill,
    val paddingX: Int,
    val paddingY: Int
  ) : TrayNode

  data class Text(
    val text: String,
    val size: Float,
    val color: TrayColor?,
    val bold: Boolean,
    val lines: Int,
    val flex: Boolean
  ) : TrayNode

  /** [source] is a bundled drawable name or an https URL. */
  data class Image(val source: String, val size: Int, val label: String?, val tint: TrayColor?) : TrayNode

  /** Counts down to [until], in milliseconds since the epoch. */
  data class Countdown(val until: Long, val size: Float, val color: TrayColor?) : TrayNode

  data class Progress(val value: Int, val max: Int, val color: TrayColor?) : TrayNode

  /** A row of labelled circles, such as the days of a week. */
  data class Dots(
    val items: List<Dot>,
    val size: Int,
    val color: TrayColor,
    /** For the letters and the empty circles. Follows the theme when absent. */
    val labelColor: TrayColor?,
    val label: String?
  ) : TrayNode

  data class Space(val size: Int) : TrayNode
}

data class Dot(val state: State, val label: String?) {
  enum class State { EMPTY, DONE, CURRENT }
}

/** The `data.tray` object of a push. Anything unexpected throws, so a layout is drawn whole or not at all. */
data class TraySpec(
  val collapsed: TrayNode,
  val expanded: TrayNode?,
  /** When the system should remove the notification, in milliseconds since the epoch. */
  val expiresAt: Long?,
  /** Draw the whole card where Android allows it, instead of a card inside the system's. */
  val fullCard: Boolean,
  /** Stay quiet when this replaces a notification that is still showing. */
  val alertOnce: Boolean
) {
  companion object {
    const val VERSION = 1
    private const val MAX_NODES = 40
    private const val MAX_DEPTH = 6
    private const val MAX_IMAGE_DP = 160
    private const val MAX_TEXT = 500
    private val DRAWABLE_NAME = Regex("[a-z][a-z0-9_]*")

    fun parse(json: JSONObject): TraySpec {
      val version = json.optInt("v", 0)
      if (version != VERSION) throw TraySpecException("unsupported version $version")
      val parser = Parser()
      return TraySpec(
        collapsed = parser.node(json.optJSONObject("collapsed") ?: throw TraySpecException("collapsed is missing"), 1),
        expanded = if (json.isNull("expanded")) null else parser.node(json.getJSONObject("expanded"), 1),
        // A Chronometer keeps counting below zero, so a clock always ends the notification.
        expiresAt = if (json.isNull("expiresAt")) parser.lastCountdown else json.getLong("expiresAt"),
        fullCard = json.optBoolean("fullCard"),
        alertOnce = json.optBoolean("alertOnce")
      )
    }

    internal fun parseColor(value: String): Int {
      val hex = value.removePrefix("#")
      if (!value.startsWith("#") || (hex.length != 6 && hex.length != 8)) throw TraySpecException("bad color $value")
      val number = hex.toLongOrNull(16) ?: throw TraySpecException("bad color $value")
      return (if (hex.length == 6) number or 0xFF000000 else number).toInt()
    }

    private fun color(json: JSONObject, key: String): TrayColor? = when (val value = json.opt(key)) {
      null, JSONObject.NULL -> null
      is String -> parseColor(value).let { TrayColor(it, it) }
      is JSONArray -> {
        if (value.length() != 2) throw TraySpecException("$key needs a light and a dark color")
        TrayColor(parseColor(value.getString(0)), parseColor(value.getString(1)))
      }
      else -> throw TraySpecException("bad $key")
    }

    private fun source(value: String): String {
      if (!value.startsWith("https://") && !DRAWABLE_NAME.matches(value)) {
        throw TraySpecException("image needs a bundled name or an https URL, not $value")
      }
      return value
    }

    private fun size(json: JSONObject): Float =
      (if (json.has("size")) json.getDouble("size").toFloat() else 14f).coerceIn(8f, 40f)

    private fun optString(json: JSONObject, key: String): String? =
      if (json.isNull(key)) null else json.getString(key)
  }

  private class Parser {
    private var count = 0
    var lastCountdown: Long? = null
      private set

    fun node(json: JSONObject, depth: Int): TrayNode {
      if (++count > MAX_NODES) throw TraySpecException("more than $MAX_NODES nodes")
      if (depth > MAX_DEPTH) throw TraySpecException("nested deeper than $MAX_DEPTH")

      return when {
        json.has("row") -> box(json, "row", depth)
        json.has("column") -> box(json, "column", depth)
        json.has("text") -> TrayNode.Text(
          text = json.getString("text").take(MAX_TEXT),
          size = size(json),
          color = color(json, "color"),
          bold = json.optBoolean("bold"),
          lines = json.optInt("lines", 1).coerceIn(1, 6),
          flex = json.optBoolean("flex")
        )
        json.has("image") -> TrayNode.Image(
          source = source(json.getString("image")),
          size = json.optInt("size", 40).coerceIn(8, MAX_IMAGE_DP),
          label = optString(json, "label"),
          tint = color(json, "tint")
        )
        json.has("countdown") -> TrayNode.Countdown(
          until = json.getLong("countdown").also { lastCountdown = maxOf(it, lastCountdown ?: it) },
          size = size(json),
          color = color(json, "color")
        )
        json.has("progress") -> {
          val max = json.optInt("max", 100)
          if (max <= 0) throw TraySpecException("max must be above 0")
          TrayNode.Progress(json.getInt("progress").coerceIn(0, max), max, color(json, "color"))
        }
        json.has("dots") -> dots(json)
        json.has("space") -> TrayNode.Space(json.getInt("space").coerceIn(0, 64))
        else -> throw TraySpecException("unknown node with keys ${json.keys().asSequence().toList()}")
      }
    }

    private fun box(json: JSONObject, key: String, depth: Int): TrayNode.Box {
      val children = json.getJSONArray(key)
      // One number for every side, or [horizontal, vertical].
      val padding = json.optJSONArray("padding")
      val paddingX = padding?.getInt(0) ?: json.optInt("padding")
      val paddingY = padding?.getInt(1) ?: json.optInt("padding")
      return TrayNode.Box(
        horizontal = key == "row",
        children = List(children.length()) { node(children.getJSONObject(it), depth + 1) },
        flex = json.optBoolean("flex"),
        background = color(json, "background"),
        fill = json.optString("fill", "solid").let { name ->
          TrayFill.entries.find { it.name.equals(name, ignoreCase = true) } ?: throw TraySpecException("unknown fill $name")
        },
        paddingX = paddingX.coerceIn(0, 32),
        paddingY = paddingY.coerceIn(0, 32)
      )
    }

    private fun dots(json: JSONObject): TrayNode.Dots {
      val states = json.getJSONArray("dots")
      if (states.length() !in 1..14) throw TraySpecException("dots needs 1 to 14 items")
      val labels = json.optJSONArray("labels")
      return TrayNode.Dots(
        items = List(states.length()) { index ->
          Dot(
            state = Dot.State.entries.getOrNull(states.getInt(index)) ?: throw TraySpecException("bad dot state"),
            label = labels?.optString(index)?.takeIf { it.isNotEmpty() }
          )
        },
        size = json.optInt("size", 26).coerceIn(8, 40),
        color = color(json, "color") ?: throw TraySpecException("dots needs a color"),
        labelColor = color(json, "labelColor"),
        label = optString(json, "label")
      )
    }

  }
}
