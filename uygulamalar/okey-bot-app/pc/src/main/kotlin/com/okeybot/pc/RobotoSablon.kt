package com.okeybot.pc

import com.okeybot.yardimci.Maske2D
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.ceil

/** Aranan ismi oyunla aynı yazı tipiyle (Roboto Regular, 1080 piksel yükseklikte 19 px) çizip maskeye çevirir. */
object MetinSablon {
    fun uret(ad: String, kareYuksekligi: Int): Maske2D {
        val boyut = 19f * kareYuksekligi / 1080f
        val yazi = MetinSablon::class.java.getResourceAsStream("/Roboto-Regular.ttf")!!.use {
            Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(boyut)
        }
        val olcer = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics()
        olcer.font = yazi
        val w = ceil(olcer.fontMetrics.stringWidth(ad).toDouble()).toInt() + 24
        olcer.dispose()
        val h = ceil(boyut * 2f).toInt() + 12
        val bmp = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = bmp.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
        g.font = yazi
        g.color = java.awt.Color.WHITE
        g.drawString(ad, 12f, boyut * 1.3f)
        g.dispose()
        val px = IntArray(w * h)
        bmp.getRGB(0, 0, w, h, px, 0, w)
        var x0 = w
        var y0 = h
        var x1 = -1
        var y1 = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (((px[y * w + x] ushr 24) and 255) > 120) {
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        require(x1 >= 0) { "İsim çizilemedi: $ad" }
        val gw = x1 - x0 + 1
        val gh = y1 - y0 + 1
        return Maske2D(gw, gh, BooleanArray(gw * gh) { ((px[(y0 + it / gw) * w + x0 + it % gw] ushr 24) and 255) > 120 })
    }
}
