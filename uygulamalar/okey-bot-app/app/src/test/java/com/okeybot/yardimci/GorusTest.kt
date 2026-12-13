package com.okeybot.yardimci

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class GorusTest {
    private val sablon = Vision.sablonlariOku(File("src/main/assets/sablon.txt").readText())

    /** Android derleme sınıf yolunda javax.imageio yok; testin çalıştığı JDK'dan yansımayla okunur. */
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

    private fun resim(ad: String) = yukle(File("src/test/resources/$ad.jpg"))

    private fun el(f: Frame): String = Konum.ELX.joinToString(" ") {
        when (val y = Vision.kartOku(f, it, Konum.ELY, sablon)) {
            is Yuva.Bos -> "-"
            is Yuva.Belirsiz -> "?"
            is Yuva.Dolu -> if (y.sayi == null) "?" else "${y.sayi}${y.renk[0]}"
        }
    }

    @Test
    fun sablonlarYuklenir() {
        assertEquals(setOf(1, 2, 3, 4, 5, 6, 7, 8), sablon.map { it.rakam }.toSet())
    }

    @Test
    fun elleriDogruOkur() {
        assertEquals("6k 3k 4m 5m 8m", el(resim("tam1")))
        assertEquals("6k 7m 2s 3m 8m", el(resim("tam2")))
        assertEquals("7k 3s 2m 5k 5m", el(resim("at")))
        assertEquals("6k - - - 8m", el(resim("iki")))
        assertEquals("- - - - -", el(resim("bos")))
        assertEquals("- 3s 6m - -", el(resim("bitir")))
        assertEquals("2s 6s 8s 7s 1m", el(resim("bir")))
    }

    @Test
    fun birSablonsuzDaTanir() {
        // 1 şablonu olmadan da dar rakam 1 sayılır
        val sablonsuz = sablon.filter { it.rakam != 1 }
        val y = Vision.kartOku(resim("bir"), Konum.ELX[4], Konum.ELY, sablonsuz)
        assertEquals(1, (y as Yuva.Dolu).sayi)
        assertEquals("mavi", y.renk)
    }

    private val puanSablon = Vision.sablonlariOku(File("src/main/assets/puan_sablon.txt").readText())

    @Test
    fun puanYarimCozunurluktedeYanlisOkumaz() {
        // Yarı çözünürlükte okuyamayabilir (null) ama asla yanlış sayı vermemeli.
        val beklenen = mapOf("tam1" to 0, "iki" to 30, "tam2" to 30, "bitir" to 50, "at" to 0, "bir" to 90, "bos" to 0)
        for ((ad, deger) in beklenen) {
            val p = Vision.puanOku(resim(ad), puanSablon)
            assertTrue("$ad: $p", p == null || p == deger)
        }
    }

    @Test
    fun puanTamCozunurluktenOkunur() {
        val klasor = File("/root/.claude/uploads/28373a56-d3f1-59c7-a84c-c32cfe70e6b6")
        assumeTrue(klasor.isDirectory)
        fun p(ad: String) = Vision.puanOku(yukle(File(klasor, ad)), puanSablon)
        assertEquals(0, p("4c15fd64-image.jpg"))
        assertEquals(0, p("7cdf3dcb-image.jpg"))
        assertEquals(30, p("42139dd4-image.jpg"))
        assertEquals(30, p("7130eb16-image.jpg"))
        assertEquals(50, p("f6df6195-image.jpg"))
        assertEquals(0, p("6a4a9b09-image.jpg"))
        assertEquals(90, p("6c0fc45d-image.png"))
    }

    @Test
    fun puanSablonlariTamdir() {
        assertEquals((0..9).toSet(), puanSablon.map { it.rakam }.toSet())
    }

    private fun elKayikli(f: Frame): String {
        val dx = Vision.pencereKaymasi(f) ?: 0.0
        return Konum.ELX.joinToString(" ") {
            when (val y = Vision.kartOku(f, it + dx, Konum.ELY, sablon)) {
                is Yuva.Bos -> "-"
                is Yuva.Belirsiz -> "?"
                is Yuva.Dolu -> if (y.sayi == null) "?" else "${y.sayi}${y.renk[0]}"
            }
        }
    }

    @Test
    fun pencereKaymasiBulunur() {
        for (ad in listOf("bos", "tam1", "iki", "tam2", "bitir", "at", "bir")) {
            val d = Vision.pencereKaymasi(resim(ad))
            assertTrue("$ad: $d", d != null && Math.abs(d) < 3.0)
        }
        for (ad in listOf("kayik1", "kayik2")) {
            val d = Vision.pencereKaymasi(resim(ad))
            assertTrue("$ad: $d", d != null && d > 23.0 && d < 29.0)
        }
    }

    @Test
    fun kayikPenceredeKartlariOkur() {
        assertEquals("7s 3m 6k 4m 4k", elKayikli(resim("kayik1")))
        assertEquals("7s 3m 6k 4m 4s", elKayikli(resim("kayik2")))
        // eski düzende kayma 0 sayılır, okuma değişmez
        assertEquals("6k 3k 4m 5m 8m", elKayikli(resim("tam1")))
    }

    @Test
    fun kayikPenceredePuanVeDiyalogOkunur() {
        val klasor = File("/root/.claude/uploads/28373a56-d3f1-59c7-a84c-c32cfe70e6b6")
        assumeTrue(klasor.isDirectory)
        for (ad in listOf("8cb5cda3-image.png", "16a8b9c9-image.png")) {
            val f = yukle(File(klasor, ad))
            val dx = Vision.pencereKaymasi(f)!!
            assertTrue(dx > 23.0 && dx < 29.0)
            assertEquals(0, Vision.puanOku(f, puanSablon, dx))
            assertNull(Vision.diyalogTuru(f, dx))
        }
    }

    @Test
    fun pencereleriTanir() {
        assertEquals("bitir", Vision.diyalogTuru(resim("bitir")))
        assertEquals("at", Vision.diyalogTuru(resim("at")))
        assertNull(Vision.diyalogTuru(resim("tam1")))
        assertNull(Vision.diyalogTuru(resim("iki")))
        assertNull(Vision.diyalogTuru(resim("bos")))
    }

    @Test
    fun tamCozunurlukteDeOkur() {
        val klasor = File("/root/.claude/uploads/28373a56-d3f1-59c7-a84c-c32cfe70e6b6")
        assumeTrue(klasor.isDirectory)
        assertEquals("6k 3k 4m 5m 8m", el(yukle(File(klasor, "7cdf3dcb-image.jpg"))))
        assertEquals("6k 7m 2s 3m 8m", el(yukle(File(klasor, "7130eb16-image.jpg"))))
        assertEquals("bitir", Vision.diyalogTuru(yukle(File(klasor, "f6df6195-image.jpg"))))
    }

    @Test
    fun stratejiTipleri() {
        assertEquals("seri", Strateji.tip(listOf(Kart(3, "kirmizi"), Kart(4, "mavi"), Kart(5, "mavi"))))
        assertEquals("renk", Strateji.tip(listOf(Kart(4, "mavi"), Kart(5, "mavi"), Kart(8, "mavi"))))
        assertEquals("renkli_seri", Strateji.tip(listOf(Kart(6, "mavi"), Kart(7, "mavi"), Kart(8, "mavi"))))
        assertEquals("ayni_sayi_uclu", Strateji.tip(listOf(Kart(5, "mavi"), Kart(5, "sari"), Kart(5, "kirmizi"))))
        // Çift diye bir kombinasyon yok: iki aynı rakam + başka kart "yok" sayılır
        assertEquals("yok", Strateji.tip(listOf(Kart(5, "mavi"), Kart(5, "sari"), Kart(2, "kirmizi"))))
        assertEquals("yok", Strateji.tip(listOf(Kart(1, "mavi"), Kart(5, "sari"), Kart(8, "kirmizi"))))
    }

    private fun k(sayi: Int, renk: String) = Kart(sayi, renk)

    @Test
    fun renkliSeriVarsaHemenKoyar() {
        val el = mapOf(0 to k(3, "mavi"), 1 to k(4, "mavi"), 2 to k(5, "mavi"), 3 to k(1, "sari"), 4 to k(8, "kirmizi"))
        val g = el.values.toSet()
        val kr = Strateji.karar(el, g, 19, Strateji.VARSAYILAN, true, 5)
        assertTrue(kr is Strateji.Karar.Yerlestir)
        assertEquals("renkli_seri", (kr as Strateji.Karar.Yerlestir).secim.tip)
        assertEquals(listOf(0, 1, 2), kr.secim.yuvalar)
    }

    @Test
    fun seriYoksaGereksizKartiAtar() {
        // 3m 4m yan yana: bunlar kalmalı, ilgisiz üç karttan biri atılmalı
        val el = mapOf(0 to k(3, "mavi"), 1 to k(4, "mavi"), 2 to k(8, "kirmizi"), 3 to k(1, "sari"), 4 to k(6, "sari"))
        val kr = Strateji.karar(el, el.values.toSet(), 19, Strateji.VARSAYILAN, true, 5)
        assertTrue(kr is Strateji.Karar.Degistir)
        val yuva = (kr as Strateji.Karar.Degistir).yuva
        assertTrue("atılan yuva $yuva", yuva in listOf(2, 3, 4))
    }

    @Test
    fun olmusPencereleriHesabaKatmaz() {
        // 4m'nin tamamlayıcıları 3m,5m,2m,6m: 5m ve 2m görüldüyse 4m için yalnız (3,4,5)/(2,3,4)/(4,5,6) ölü, (3,... kalan
        val el = setOf(k(3, "mavi"), k(4, "mavi"))
        val hicGorulmedi = Strateji.seriPotansiyeli(el, el)
        val goruldu = el + k(5, "mavi") + k(2, "mavi")
        val olu = Strateji.seriPotansiyeli(el, goruldu)
        assertTrue("$hicGorulmedi > $olu", hicGorulmedi > olu)
    }

    @Test
    fun desteAzalincaAviBirakilir() {
        val el = mapOf(0 to k(3, "mavi"), 1 to k(4, "mavi"), 2 to k(8, "kirmizi"), 3 to k(1, "sari"), 4 to k(6, "sari"))
        val kr = Strateji.karar(el, el.values.toSet(), 4, Strateji.VARSAYILAN, true, 5)
        assertTrue(kr is Strateji.Karar.Yerlestir)
    }

    @Test
    fun aviKapaliysaAtmaz() {
        val el = mapOf(0 to k(3, "mavi"), 1 to k(4, "mavi"), 2 to k(8, "kirmizi"), 3 to k(1, "sari"), 4 to k(6, "sari"))
        val kr = Strateji.karar(el, el.values.toSet(), 19, Strateji.VARSAYILAN, false, 5)
        assertTrue(kr is Strateji.Karar.Yerlestir)
    }

    @Test
    fun enIyiUcluRakamSirasiyla() {
        val kartlar = mapOf(0 to Kart(6, "kirmizi"), 1 to Kart(7, "mavi"), 2 to Kart(2, "sari"), 3 to Kart(3, "mavi"), 4 to Kart(8, "mavi"))
        val s = Strateji.enIyiUclu(kartlar, Strateji.VARSAYILAN)
        assertEquals(3, s.yuvalar.toSet().size)
        val sayilar = s.yuvalar.map { kartlar.getValue(it).sayi }
        assertEquals(sayilar.sorted(), sayilar)
        assertEquals("renk", s.tip)
    }

    /** Kareyi referans birimde (rx, ry) kadar kaydırır, boşalan yer siyah. */
    private fun kaydir(f: Frame, rx: Double, ry: Double): Frame {
        val ox = (rx * f.w / REF_W).toInt()
        val oy = (ry * f.h / REF_H).toInt()
        val px = IntArray(f.w * f.h) { 0xFF000000.toInt() }
        for (y in 0 until f.h) for (x in 0 until f.w) {
            val sx = x - ox
            val sy = y - oy
            if (sx in 0 until f.w && sy in 0 until f.h) px[y * f.w + x] = f.px[sy * f.w + sx]
        }
        return Frame(f.w, f.h, px)
    }

    @Test
    fun suruklenmisPencereyiBulur() {
        for ((rx, ry) in listOf(Pair(150.0, 120.0), Pair(-200.0, -100.0), Pair(0.0, 200.0))) {
            val f = kaydir(resim("tam1"), rx, ry)
            val (dx, dy) = Vision.pencereKonumu(f)!!
            assertTrue("dx $dx / $rx", Math.abs(dx - rx) < 4.0)
            assertTrue("dy $dy / $ry", Math.abs(dy - ry) < 4.0)
            val el = Konum.ELX.joinToString(" ") {
                when (val y = Vision.kartOku(f, it + dx, Konum.ELY + dy, sablon)) {
                    is Yuva.Bos -> "-"
                    is Yuva.Belirsiz -> "?"
                    is Yuva.Dolu -> if (y.sayi == null) "?" else "${y.sayi}${y.renk[0]}"
                }
            }
            assertEquals("6k 3k 4m 5m 8m", el)
            val d = kaydir(resim("at"), rx, ry)
            val (ax, ay) = Vision.pencereKonumu(d)!!
            assertEquals("at", Vision.diyalogTuru(d, ax, ay))
        }
    }
}
