package com.cricket.live
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONObject

object Overlay {
  private val gold = Color.parseColor("#ffc43d")
  private val navy = Color.parseColor("#ee081a2f")
  fun draw(s: JSONObject, imgs: Map<String, Bitmap>, width: Int, height: Int, flash: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp); val W = width.toFloat(); val H = height.toFloat()
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG); p.typeface = Typeface.DEFAULT_BOLD
    fun box(x: Float, y: Float, w: Float, h: Float, col: Int) { p.color = col; c.drawRect(x, y, x + w, y + h, p) }
    fun text(t: String, x: Float, y: Float, size: Float, col: Int = Color.WHITE, max: Float = W, a: Paint.Align = Paint.Align.LEFT) {
      p.color = col; p.textSize = size; p.textAlign = a
      c.drawText(TextUtils.ellipsize(t, p, max, TextUtils.TruncateAt.END).toString(), x, y, p)
    }
    fun image(n: String, x: Float, y: Float, w: Float, h: Float) {
      val b = imgs[n] ?: return
      val k = minOf(w / b.width, h / b.height)
      val l = x + (w - b.width * k) / 2; val t = y + (h - b.height * k) / 2
      c.drawBitmap(b, null, RectF(l, t, l + b.width * k, t + b.height * k), p.apply { color = Color.WHITE })
    }
    val bat = s.optInt("bat"); val team = s.getJSONArray("teams").optString(bat)
    val balls = s.optInt("balls"); val runs = s.optInt("runs")
    val score = "$team  $runs/${s.optInt("wkts")}"; val overs = "${balls / 6}.${balls % 6}"
    if (s.optString("screen") == "break") {
      box(0f, 0f, W, H, Color.parseColor("#081a2f")); image("ad", 40f, H * .2f, W - 80, H * .55f)
      text(s.optString("title"), W / 2, H * .12f, 40f, gold, W - 40, Paint.Align.CENTER)
      text("$score ($overs)", W / 2, H * .88f, 44f, Color.WHITE, W - 40, Paint.Align.CENTER)
      return bmp
    }
    val w = minOf(W - 20, 900f); val x = (W - w) / 2; val y = H - 175
    box(20f, 20f, minOf(W - 40, 520f), 48f, navy); text(s.optString("title"), 36f, 54f, 28f, gold, 490f)
    box(x, y, w, 160f, navy); box(x, y, w, 6f, gold); image("logo$bat", x + 10, y + 14, 60f, 60f)
    text(score, x + 84, y + 60, 44f, Color.WHITE, w * .5f)
    text("Overs $overs", x + w - 16, y + 36, 26f, gold, w * .4f, Paint.Align.RIGHT)
    val target = s.optInt("target")
    if (target > 0) text("Chahiye ${maxOf(target - runs, 0)} run, ${maxOf(s.optInt("maxOvers") * 6 - balls, 0)} ball", x + w - 16, y + 68, 22f, Color.WHITE, w * .45f, Paint.Align.RIGHT)
    fun man(k: String) = s.getJSONObject(k).let { "${it.optString("n")}  ${it.optInt("r")} (${it.optInt("b")})" }
    text("* " + man("striker"), x + 16, y + 108, 24f, Color.WHITE, w * .5f)
    text(man("non"), x + 16, y + 142, 24f, Color.LTGRAY, w * .5f)
    val bw = s.getJSONObject("bowler")
    text("${bw.optString("n")}  ${bw.optInt("w")}-${bw.optInt("r")}", x + w - 16, y + 108, 24f, Color.WHITE, w * .45f, Paint.Align.RIGHT)
    val last = s.getJSONArray("last")
    text((0 until last.length()).joinToString("  ") { last.optString(it) }, x + w - 16, y + 142, 24f, gold, w * .45f, Paint.Align.RIGHT)
    if (s.optBoolean("ad")) image("ad", W - 260, 80f, 240f, 140f)
    if (s.optString("screen") == "player") {
      box(W / 2 - 220, H / 2 - 260, 440f, 430f, navy); image("player", W / 2 - 180, H / 2 - 240, 360f, 320f)
      text(s.optString("next"), W / 2, H / 2 + 135, 38f, gold, 420f, Paint.Align.CENTER)
    }
    val f = s.optJSONObject("flash")
    if (flash && f != null) { box(0f, H / 2 - 90, W, 180f, gold); text(f.optString("text"), W / 2, H / 2 + 32, 90f, Color.parseColor("#081a2f"), W - 40, Paint.Align.CENTER) }
    return bmp
  }
}
