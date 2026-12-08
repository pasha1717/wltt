package com.okeybot.yardimci

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class EtiketTest {
    private val karanlik = Maske2D.metinden(File("src/test/resources/sablon_karanlik.txt").readText())

    private fun yukle(dosya: File): Frame {
        val im = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java).invoke(null, dosya)
        val bi = Class.forName("java.awt.image.BufferedImage")
        val w = bi.getMethod("getWidth").invoke(im) as Int
        val h = bi.getMethod("getHeight").invoke(im) as Int
        val px = IntArray(w * h)
        val i = Int::class.javaPrimitiveType
        bi.getMethod("getRGB", i, i, i, i, IntArray::class.java, i, i).invoke(im, 0, 0, w, h, px, 0, w)
        return Frame(w, h, px)
    }

    private val kesit = yukle(File("src/test/resources/metin_kesit.jpg"))

    @Test
    fun karanlikMetiniEtiketleriniBulur() {
        val liste = Etiket.bul(kesit, karanlik)
        // Kesitte dört etiket tam görünüyor
        assertTrue("bulunan: ${liste.size}", liste.size >= 4)
        for (e in liste) assertTrue(e.skor >= Etiket.SKOR_ESIK)
    }

    @Test
    fun baskaIsimBulunmaz() {
        // Benzer uzunlukta başka isimler (Ochao Metini, Ruh Metini): bulunmamalı
        for (dosya in listOf("sablon_ochao.txt", "sablon_ruh.txt")) {
            val baska = Maske2D.metinden(File("src/test/resources/$dosya").readText())
            assertEquals(dosya, 0, Etiket.bul(kesit, baska).size)
        }
    }

    @Test
    fun kaymaBulunur() {
        val e1 = Etiket.bul(kesit, karanlik)
        // Aynı görüntüyü 37 px sağa, 22 px aşağı kaydır
        val dx = 37
        val dy = 22
        val px = IntArray(kesit.w * kesit.h)
        for (y in 0 until kesit.h) for (x in 0 until kesit.w) {
            val sx = x - dx
            val sy = y - dy
            px[y * kesit.w + x] = if (sx in 0 until kesit.w && sy in 0 until kesit.h) kesit.px[sy * kesit.w + sx] else 0
        }
        val e2 = Etiket.bul(Frame(kesit.w, kesit.h, px), karanlik)
        val k = Etiket.kayma(e1, e2)
        assertNotNull(k)
        val sx = kesit.w / REF_W
        assertEquals(dx / sx, k!!.first, 3.0)
        assertEquals(dy / (kesit.h / REF_H), k.second, 3.0)
    }
}
