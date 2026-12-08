package com.okeybot.yardimci

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Gerçek ekran kesitinden kurulan sahte bir telefonla Metin kesme akışı: vurulan taşın yazısı ve paneli silinir. */
class MetinBotTest {
    private val sablon = Maske2D.metinden(File("src/test/resources/sablon_karanlik.txt").readText())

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

    private inner class Sahte(val panelCiz: Boolean = true) : Cihaz {
        var saat = 1_000_000L
        val dokunuslar = ArrayList<Pair<Double, Double>>()
        val durumlar = ArrayList<String>()
        val silinen = ArrayList<EtiketKonum>()
        var hedefli: EtiketKonum? = null
        var sayac = 0
        val tumu = Etiket.bul(kesit, sablon)

        override fun simdi() = saat
        override fun bekle(ms: Long) { saat += ms }
        override fun durum(metin: String) { durumlar.add(metin) }
        override fun kaydet(kare: Frame, ad: String) {}

        private fun boya(px: IntArray, x0: Double, x1: Double, y0: Double, y1: Double, renk: Int) {
            val sx = kesit.w / REF_W
            val sy = kesit.h / REF_H
            for (y in (y0 * sy).toInt() until (y1 * sy).toInt()) for (x in (x0 * sx).toInt() until (x1 * sx).toInt()) {
                if (x in 0 until kesit.w && y in 0 until kesit.h) px[y * kesit.w + x] = renk
            }
        }

        override fun ekran(): Frame {
            hedefli?.let {
                // Hedeflenen taş birkaç ekran görüntüsü sonra ölür: yazısı ve paneli kaybolur
                if (++sayac >= 5) { silinen.add(it); hedefli = null }
            }
            val px = kesit.px.copyOf()
            for (e in silinen) for (y in e.pxY - 3 until e.pxY + sablon.h + 3) for (x in e.pxX - 3 until e.pxX + sablon.w + 3) {
                if (x in 0 until kesit.w && y in 0 until kesit.h) px[y * kesit.w + x] = 0
            }
            if (hedefli != null && panelCiz) {
                // Hedef paneli can çubuğu: iki altın kapak ve aralarında koyu çubuk
                boya(px, 1062.0, 1240.0, 240.0, 248.0, 0xFF424242.toInt())
                boya(px, 1043.0, 1057.0, 238.0, 250.0, 0xFFC8A064.toInt())
                boya(px, 1247.0, 1261.0, 238.0, 250.0, 0xFFC8A064.toInt())
            }
            return Frame(kesit.w, kesit.h, px)
        }

        override fun dokun(refX: Double, refY: Double) {
            dokunuslar.add(Pair(refX, refY))
            val hedef = tumu.filter { e -> silinen.none { it === e } }
                .minByOrNull { Math.hypot(it.x - refX, it.y + 62 - refY) }
            if (hedef != null && Math.hypot(hedef.x - refX, hedef.y + 62 - refY) < 45.0) {
                hedefli = hedef
                sayac = 0
            }
        }
    }

    private fun uygunSayisi(tel: Sahte) = tel.tumu.count { MetinKonum.dokunmaNoktalari(it).isNotEmpty() }

    @Test
    fun panelleTaslariSirayladaKesipBulamayincaDurur() {
        val tel = Sahte()
        assertTrue("etiket sayısı ${tel.tumu.size}", tel.tumu.size >= 4)
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", bekleSn = 20, tasSuresiSn = 60), sablon)
        try {
            bot.calis()
            throw AssertionError("Durdur bekleniyordu")
        } catch (e: Durdur) {
            assertTrue(e.message!!, e.message!!.contains("görünmedi"))
        }
        assertEquals(uygunSayisi(tel), bot.kesilen)
        assertEquals(uygunSayisi(tel), tel.silinen.size)
    }

    @Test
    fun yaziTakibiylaDaKeser() {
        val tel = Sahte(panelCiz = false)
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", bekleSn = 20, tasSuresiSn = 60, panelKullan = false), sablon)
        try {
            bot.calis()
        } catch (e: Durdur) {
        }
        assertEquals(uygunSayisi(tel), bot.kesilen)
    }

    @Test
    fun panelGorunmezseYaziTakibineGecer() {
        val tel = Sahte(panelCiz = false)
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", bekleSn = 20, tasSuresiSn = 60, panelKullan = true), sablon)
        try {
            bot.calis()
        } catch (e: Durdur) {
        }
        assertTrue(tel.durumlar.any { it.contains("yazı takibine geçildi") })
        assertTrue("kesilen ${bot.kesilen}", bot.kesilen >= 1)
    }

    @Test
    fun enFazlaTasSinirinaUyar() {
        val tel = Sahte()
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", enFazlaTas = 1), sablon)
        assertEquals(1, bot.calis())
        assertEquals(1, tel.silinen.size)
    }

    @Test
    fun ilkOnceKarakterinEnYakinindakini() {
        val tel = Sahte()
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", enFazlaTas = 1), sablon)
        bot.calis()
        val adaylar = tel.tumu.filter { MetinKonum.dokunmaNoktalari(it).isNotEmpty() }
        val enYakin = adaylar.minByOrNull { Etiket.uzaklik(it, MetinKonum.KARAKTER.first, MetinKonum.KARAKTER.second) }!!
        assertTrue(tel.silinen[0] === enYakin)
    }

    @Test
    fun arayuzAlanlari() {
        assertTrue(MetinKonum.yasakMi(1850.0, 200.0)) // minimap
        assertTrue(MetinKonum.yasakMi(1368.0, 465.0)) // düğme
        assertTrue(!MetinKonum.yasakMi(1411.0, 436.0)) // düğmenin yanındaki taş gövdesi
        assertTrue(!MetinKonum.yasakMi(1100.0, 570.0))
    }

    @Test
    fun yeniEkranGoruntusundaTaslarBulunurVePanelGorulur() {
        val klasor = File("/root/.claude/uploads/28373a56-d3f1-59c7-a84c-c32cfe70e6b6")
        assumeTrue(klasor.isDirectory)
        val f = yukle(File(klasor, "5175bb9b-image.png"))
        val liste = Etiket.bul(f, sablon)
        assertTrue("etiket ${liste.size}", liste.size >= 6)
        val uygun = liste.count { MetinKonum.dokunmaNoktalari(it).isNotEmpty() }
        assertTrue("uygun $uygun", uygun >= 5)
        assertTrue(Etiket.hedefPaneliVar(f))
        // Panelsiz ekran görüntüleri
        for (ad in listOf("46cb465d-image.jpg", "7cdf3dcb-image.jpg", "6c0fc45d-image.png", "16a8b9c9-image.png")) {
            assertTrue(ad, !Etiket.hedefPaneliVar(yukle(File(klasor, ad))))
        }
    }

    @Test
    fun panelYarimCozunurluktedeVar() {
        assertTrue(Etiket.hedefPaneliVar(yukle(File("src/test/resources/panel.jpg"))))
        for (ad in listOf("bos", "tam1", "iki", "bitir", "kayik1")) {
            assertTrue(ad, !Etiket.hedefPaneliVar(yukle(File("src/test/resources/$ad.jpg"))))
        }
    }
}
