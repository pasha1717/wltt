package com.okeybot.yardimci

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.ceil

/** Aranan ismi oyunla aynı yazı tipiyle (Roboto Regular, 1080 piksel yükseklikte 19 px) çizip maskeye çevirir. */
object MetinSablon {
    fun uret(ctx: Context, ad: String, kareYuksekligi: Int): Maske2D {
        val boyut = 19f * kareYuksekligi / 1080f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.createFromAsset(ctx.assets, "Roboto-Regular.ttf")
            textSize = boyut
            color = Color.WHITE
        }
        val w = ceil(paint.measureText(ad)).toInt() + 24
        val h = ceil(boyut * 2f).toInt() + 12
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(ad, 12f, boyut * 1.3f, paint)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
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
