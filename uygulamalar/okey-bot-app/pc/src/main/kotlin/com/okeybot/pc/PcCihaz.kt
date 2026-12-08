package com.okeybot.pc

import com.okeybot.yardimci.Cihaz
import com.okeybot.yardimci.Durdur
import com.okeybot.yardimci.Frame
import com.okeybot.yardimci.REF_H
import com.okeybot.yardimci.REF_W
import java.awt.MouseInfo
import java.awt.Robot
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Bilgisayar ekranından Cihaz. Oyun bölgesi (varsayılan tüm ekran) yüksekliğe göre 2000x923'lük referans
 * düzene oturtulur: yatayda ortalanır, taşan kısım kesilir, eksik kısım siyah doldurulur.
 */
class PcCihaz(
    private val bolge: Rectangle,
    private val log: (String) -> Unit,
    private val durdurIstendi: () -> Boolean,
) : Cihaz {
    private val robot = Robot()
    private val olcek = bolge.height / REF_H
    private val vw = (REF_W * olcek).toInt()
    private val ox = (vw - bolge.width) / 2

    companion object {
        fun ekranBolgesi(): Rectangle = Rectangle(Toolkit.getDefaultToolkit().screenSize)
    }

    private fun kontrol() {
        if (durdurIstendi()) throw Durdur("Durduruldu.")
        val m = MouseInfo.getPointerInfo()?.location
        if (m != null && m.x <= 2 && m.y <= 2) throw Durdur("Fare sol üst köşeye götürüldü, durduruldu.")
    }

    override fun ekran(): Frame {
        kontrol()
        val im = robot.createScreenCapture(bolge)
        val w = im.width
        val h = im.height
        val ham = IntArray(w * h)
        im.getRGB(0, 0, w, h, ham, 0, w)
        val px = IntArray(vw * h) { 0xFF000000.toInt() }
        for (y in 0 until h) for (x in 0 until w) {
            val vx = x + ox
            if (vx in 0 until vw) px[y * vw + vx] = ham[y * w + x] or 0xFF000000.toInt()
        }
        return Frame(vw, h, px)
    }

    override fun dokun(refX: Double, refY: Double) {
        kontrol()
        val x = bolge.x + (refX * olcek).toInt() - ox
        val y = bolge.y + (refY * olcek).toInt()
        robot.mouseMove(x, y)
        robot.delay(60)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        robot.delay(70)
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
        robot.delay(40)
    }

    override fun bekle(ms: Long) {
        var kalan = ms
        while (kalan > 0) {
            kontrol()
            val s = minOf(100L, kalan)
            Thread.sleep(s)
            kalan -= s
        }
        kontrol()
    }

    override fun durum(metin: String) = log(metin)

    override fun kaydet(kare: Frame, ad: String) {
        val klasor = File("kayitlar").apply { mkdirs() }
        val bmp = BufferedImage(kare.w, kare.h, BufferedImage.TYPE_INT_RGB)
        bmp.setRGB(0, 0, kare.w, kare.h, kare.px, 0, kare.w)
        ImageIO.write(bmp, "png", File(klasor, "okey_${ad}_${System.currentTimeMillis() / 1000}.png"))
    }
}
