package com.cricket.live
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.*
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.gl.render.filters.`object`.ImageObjectFilterRender
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.UUID

class MainActivity : Activity(), ConnectChecker {
  private lateinit var cam: RtmpCamera2
  private lateinit var linkView: TextView
  private val ui = Handler(Looper.getMainLooper())
  private val filter = ImageObjectFilterRender()
  private val imgs = HashMap<String, Bitmap>()
  private val key = UUID.randomUUID().toString().replace("-", "")
  @Volatile private var owner: String? = null
  @Volatile private var note = ""
  @Volatile private var state: JSONObject? = null
  private var portrait = false
  private var ready = false
  private var flashId = 0L
  private var flashEnd = 0L
  private var server: NanoHTTPD? = null

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    setContentView(R.layout.main)
    linkView = findViewById(R.id.link)
    cam = RtmpCamera2(findViewById<OpenGlView>(R.id.view), this)
    requestPermissions(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO), 1)
    findViewById<View>(R.id.land).setOnClickListener { begin(false) }
    findViewById<View>(R.id.port).setOnClickListener { begin(true) }
  }

  private fun begin(isPortrait: Boolean) {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
      checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      linkView.text = "Camera aur mic ki permission do"; return
    }
    portrait = isPortrait
    requestedOrientation = if (portrait) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    findViewById<View>(R.id.choose).visibility = View.GONE
    ui.postDelayed({ prepare(); startServer() }, 1000)
  }

  private fun prepare() {
    ready = cam.prepareAudio() && cam.prepareVideo(1280, 720, 30, 2500 * 1000, 2, if (portrait) 90 else 0)
    if (!ready) { linkView.text = "Is phone par camera setup nahi hua"; return }
    cam.startPreview()
    ui.postDelayed({ cam.glInterface.setFilter(filter); render() }, 500)
  }

  private fun render() {
    val s = state ?: return
    filter.setImage(Overlay.draw(s, imgs, if (portrait) 720 else 1280, if (portrait) 1280 else 720, SystemClock.elapsedRealtime() < flashEnd))
    filter.setScale(100f, 100f); filter.setPosition(0f, 0f)
  }

  private fun handle(m: JSONObject) {
    when (m.optString("t")) {
      "state" -> {
        state = m.getJSONObject("state")
        val id = state?.optJSONObject("flash")?.optLong("id") ?: 0L
        if (id != 0L && id != flashId) { flashId = id; flashEnd = SystemClock.elapsedRealtime() + 2500; ui.postDelayed({ render() }, 2600) }
        render()
      }
      "img" -> {
        val bytes = Base64.decode(m.getString("d").substringAfter(','), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { imgs[m.getString("n")] = it; render() }
      }
      "go" -> {
        val base = if (m.optString("platform") == "youtube") "rtmp://a.rtmp.youtube.com/live2/" else "rtmps://live-api-s.facebook.com:443/rtmp/"
        val k = m.optString("key").trim()
        if (ready && k.isNotEmpty() && !cam.isStreaming) { note = ""; cam.startStream(base + k) }
      }
      "stop" -> if (cam.isStreaming) cam.stopStream()
    }
  }

  private fun startServer() {
    server = object : NanoHTTPD(8080) {
      override fun serve(session: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        if (session.uri == "/") return newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/html; charset=utf-8", assets.open("control.html").bufferedReader().readText())
        val ip = session.remoteIpAddress
        if (session.uri != "/api" || session.headers["x-key"] != key || (owner != null && owner != ip))
          return newFixedLengthResponse(NanoHTTPD.Response.Status.FORBIDDEN, "text/plain", "no")
        owner = ip
        if (session.method == NanoHTTPD.Method.POST) {
          val files = HashMap<String, String>()
          session.parseBody(files)
          val m = JSONObject(files["postData"] ?: "{}")
          ui.post { handle(m) }
        }
        val out = JSONObject().put("live", cam.isStreaming).put("msg", note).put("state", state)
        return newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "application/json", out.toString())
      }
    }.also { it.start() }
    val urls = NetworkInterface.getNetworkInterfaces().toList()
      .filter { !it.name.startsWith("rmnet") && !it.name.startsWith("ccmni") }
      .flatMap { it.inetAddresses.toList() }
      .filter { it is Inet4Address && it.isSiteLocalAddress }
      .map { "http://${it.hostAddress}:8080/#$key" }
    linkView.text = if (urls.isEmpty()) "Wi-Fi ya hotspot chalu karke app dobara kholo" else "Controller link (bhejne ke liye dabao):\n" + urls.joinToString("\n")
    linkView.setOnClickListener {
      startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, urls.joinToString("\n")), "Link bhejo"))
    }
  }

  private fun say(t: String) { note = t; ui.post { android.widget.Toast.makeText(this, t, android.widget.Toast.LENGTH_SHORT).show() } }
  override fun onConnectionStarted(url: String) {}
  override fun onConnectionSuccess() = say("Live connect ho gaya")
  override fun onConnectionFailed(reason: String) { say("Live fail: $reason"); ui.post { cam.stopStream() } }
  override fun onNewBitrate(bitrate: Long) {}
  override fun onDisconnect() = say("Live band")
  override fun onAuthError() = say("Stream key galat hai")
  override fun onAuthSuccess() {}
  override fun onDestroy() {
    server?.stop()
    if (cam.isStreaming) cam.stopStream()
    cam.stopPreview()
    super.onDestroy()
  }
}
