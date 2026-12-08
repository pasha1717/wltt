package com.okeybot.yardimci

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gerçek ekran kesitinden kurulan sahte bir telefonla Metin kesme akışı: vurulan taşın yazısı silinir. */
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

    private inner class Sahte : Cihaz {
        var saat = 1_000_000L
        val dokunuslar = ArrayList<Pair<Double, Double>>()
        val durumlar = ArrayList<String>()
        val silinen = ArrayList<EtiketKonum>()
        var bekleyen: EtiketKonum? = null
        var bekleyenSayac = 0
        val tumu = Etiket.bul(kesit, sablon)

        override fun simdi() = saat
        override fun bekle(ms: Long) { saat += ms }
        override fun durum(metin: String) { durumlar.add(metin) }
        override fun kaydet(kare: Frame, ad: String) {}

        override fun ekran(): Frame {
            bekleyen?.let {
                // vurulan taşın yazısı, birkaç ekran görüntüsü sonra silinir (öldü)
                if (++bekleyenSayac >= 2) { silinen.add(it); bekleyen = null }
            }
            val px = kesit.px.copyOf()
            for (e in silinen) for (y in e.pxY - 3 until e.pxY + sablon.h + 3) for (x in e.pxX - 3 until e.pxX + sablon.w + 3) {
                if (x in 0 until kesit.w && y in 0 until kesit.h) px[y * kesit.w + x] = 0
            }
            return Frame(kesit.w, kesit.h, px)
        }

        override fun dokun(refX: Double, refY: Double) {
            dokunuslar.add(Pair(refX, refY))
            val hedef = tumu.filter { e -> silinen.none { it === e } }
                .minByOrNull { Math.hypot(it.x - refX, it.y + MetinKonum.DOKUNMA_OFSET - refY) }
            if (hedef != null && Math.hypot(hedef.x - refX, hedef.y + MetinKonum.DOKUNMA_OFSET - refY) < 5.0) {
                bekleyen = hedef
                bekleyenSayac = 0
            }
        }
    }

    @Test
    fun taslariSirayladaKesip_bulamayincaDurur() {
        val tel = Sahte()
        assertTrue("etiket sayısı ${tel.tumu.size}", tel.tumu.size >= 4)
        val bot = MetinBot(tel, MetinAyar(ad = "Karanlık Metini", bekleSn = 20, tasSuresiSn = 60), sablon)
        try {
            bot.calis()
            throw AssertionError("Durdur bekleniyordu")
        } catch (e: Durdur) {
            assertTrue(e.message!!, e.message!!.contains("görünmedi"))
        }
        // Kesitteki uygun etiketlerin hepsi kesilmeli
        val uygun = tel.tumu.count { !MetinKonum.yasakMi(it.x, it.y + MetinKonum.DOKUNMA_OFSET) }
        assertEquals(uygun, bot.kesilen)
        assertEquals(uygun, tel.silinen.size)
        // Her dokunuş bir etiketin tam altına yapılmış olmalı
        assertEquals(uygun, tel.dokunuslar.size)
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
        val dokunulan = tel.silinen[0]
        val adaylar = tel.tumu.filter { !MetinKonum.yasakMi(it.x, it.y + MetinKonum.DOKUNMA_OFSET) }
        val enYakin = adaylar.minByOrNull { Etiket.uzaklik(it, MetinKonum.KARAKTER.first, MetinKonum.KARAKTER.second) }!!
        assertTrue(dokunulan === enYakin)
    }

    @Test
    fun yasakAlandakiEtiketeDokunmaz() {
        // Minimap bölgesinin altındaki (x>1770,y<300) taşa dokunulmaz
        assertTrue(MetinKonum.yasakMi(1850.0, 200.0))
        assertTrue(!MetinKonum.yasakMi(1100.0, 570.0))
    }
}
