package com.okeybot.yardimci

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gerçek ekran görüntülerinden kurulan sahte bir telefonla tam oyun akışını dener. */
class AkisTest {
    private val sablon = Vision.sablonlariOku(File("src/main/assets/sablon.txt").readText())
    private val puanSablon = Vision.sablonlariOku(File("src/main/assets/puan_sablon.txt").readText())

    private fun yukle(ad: String): Frame {
        val dosya = File("src/test/resources/$ad.jpg")
        val im = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java).invoke(null, dosya)
        val bi = Class.forName("java.awt.image.BufferedImage")
        val w = bi.getMethod("getWidth").invoke(im) as Int
        val h = bi.getMethod("getHeight").invoke(im) as Int
        val px = IntArray(w * h)
        val i = Int::class.javaPrimitiveType
        bi.getMethod("getRGB", i, i, i, i, IntArray::class.java, i, i).invoke(im, 0, 0, w, h, px, 0, w)
        return Frame(w, h, px)
    }

    /** Gerçek ekranda deste bitince sayaç 0 görünür; fixture'da sayaç kutusu boşaltılarak "okunamıyor" durumu kurulur. */
    private fun desteSayaciniSil(f: Frame): Frame {
        val px = f.px.copyOf()
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        for (y in (622 * sy).toInt() until (654 * sy).toInt()) for (x in (878 * sx).toInt() until (918 * sx).toInt()) px[y * f.w + x] = 0xFF000000.toInt()
        return Frame(f.w, f.h, px)
    }

    private val resimler = listOf("bos", "tam1", "iki", "tam2", "bitir", "bir", "kayik1").associateWith {
        if (it == "iki") desteSayaciniSil(yukle(it)) else yukle(it)
    }

    /** S0 boş el, S1 dolu el, S2 üç kart ortada, S3 yeni el, S4 iki kart kaldı, DLG Bitir penceresi. */
    private class Sahte(val r: Map<String, Frame>, val ilkHamleSonrasi: String = "S2") : Cihaz {
        var d = "S0"
        var say = 0
        var tur = 0
        val dokunuslar = ArrayList<String>()
        val durumlar = ArrayList<String>()

        override fun ekran(): Frame = r.getValue(
            mapOf("S0" to "bos", "S1" to "tam1", "S2" to "iki", "S3" to "tam2", "S4" to "iki", "S5" to "bir", "DLG" to "bitir")[d]!!,
        )

        override fun dokun(refX: Double, refY: Double) {
            val deste = Math.abs(refX - 800) < 30 && Math.abs(refY - 598) < 30
            val el = Math.abs(refY - 300) < 20
            val bitir = Math.abs(refX - 988) < 30 && Math.abs(refY - 796) < 20
            val evet = Math.abs(refX - 919) < 30 && Math.abs(refY - 531) < 20
            dokunuslar.add("$d:${refX.toInt()},${refY.toInt()}")
            when {
                d == "S0" && deste -> d = "S1"
                d == "S1" && el -> if (++say == 3) { d = ilkHamleSonrasi; say = 0 }
                d == "S2" && deste -> d = "S3"
                d == "S3" && el -> if (++say == 3) { d = "S4"; say = 0 }
                (d == "S4" || d == "S5") && bitir -> d = "DLG"
                d == "DLG" && evet -> { d = "S0"; tur++ }
            }
        }

        override fun bekle(ms: Long) {}
        override fun durum(metin: String) { durumlar.add(metin) }
        override fun kaydet(kare: Frame, ad: String) {}
    }

    @Test
    fun ikiTurTamAkis() {
        val tel = Sahte(resimler)
        val bot = Bot(tel, BotAyar(tur = 2), sablon)
        val hamle = bot.oyna()
        assertEquals(4, hamle)
        assertEquals(2, tel.tur)
        assertEquals("S0", tel.d)
        assertEquals(6, bot.kareler.size) // 4 hamle + her tur sonunda bir görüntü
        // İlk hamlede 4m+5m+8m: el yuvaları 3, 4, 5 (4-5-8 rakam sırasıyla)
        val ilkUc = tel.dokunuslar.filter { it.startsWith("S1:") }.take(3)
        val ilkX = ilkUc.map { it.substringAfter(":").substringBefore(",").toInt() }
        assertEquals(3, ilkX.size)
        for ((i, x) in ilkX.withIndex()) assertTrue("x=$x", Math.abs(x - listOf(985, 1086, 1187)[i]) <= 2)
        assertTrue(tel.durumlar.any { it.contains("Tur 2 bitirildi") })
    }

    @Test
    fun hedefPuanaUlasincaTuruBitirir() {
        // İlk hamleden sonra ekranda Puan 90 görünür: 50 hedefini geçti, çekmeden Bitir + Evet.
        val tel = Sahte(resimler, ilkHamleSonrasi = "S5")
        val bot = Bot(tel, BotAyar(tur = 1, hedefPuan = 50), sablon, puanSablon)
        assertEquals(1, bot.oyna())
        assertEquals(1, tel.tur)
        assertEquals("S0", tel.d)
        assertTrue(tel.dokunuslar.none { it.startsWith("S5:800,598") })
        assertTrue(tel.durumlar.any { it.contains("Puan: 90") })
    }

    @Test
    fun hedefPuanSifirsaSonunaKadarOynar() {
        val tel = Sahte(resimler)
        val bot = Bot(tel, BotAyar(tur = 1, hedefPuan = 0), sablon, puanSablon)
        assertEquals(2, bot.oyna())
        assertEquals(1, tel.tur)
    }

    @Test
    fun hedefAltindaOynamayaDevamEder() {
        // Puan 30 (<50): ikinci hamle de yapılır
        val tel = Sahte(resimler)
        val bot = Bot(tel, BotAyar(tur = 1, hedefPuan = 50), sablon, puanSablon)
        assertEquals(2, bot.oyna())
        assertTrue(tel.durumlar.any { it.contains("Puan: 30") })
    }

    @Test
    fun kayikPenceredeDokunuslarKayar() {
        // Oyun arayüzü ~26 birim sağa kaymış: ilk hamlenin dokunuşları da o kadar kaymalı.
        val kayikResimler = resimler + ("tam1" to resimler.getValue("kayik1"))
        val tel = Sahte(kayikResimler)
        Bot(tel, BotAyar(tur = 1, hedefPuan = 0), sablon, puanSablon).oyna()
        val xler = tel.dokunuslar.filter { it.startsWith("S1:") }.take(3).map { it.substringAfter(":").substringBefore(",").toInt() }
        val asil = listOf(783, 884, 985, 1086, 1187)
        assertEquals(3, xler.size)
        for (x in xler) {
            val yakin = asil.minByOrNull { Math.abs(it + 26 - x) }!!
            assertTrue("x=$x", Math.abs(yakin + 26 - x) <= 3)
        }
    }

    /** Seri avı: Kart At, kart, Evet sırası; atılan kartın yuvası boşalınca desteden çeker. */
    private class AviSahte(val r: Map<String, Frame>) : Cihaz {
        var d = "A0"
        var say = 0
        val dokunuslar = ArrayList<String>()
        val durumlar = ArrayList<String>()

        override fun ekran(): Frame = r.getValue(
            mapOf("A0" to "bos", "A1" to "kayik2", "A2" to "kayik2", "A3" to "at", "A4" to "bos", "A5" to "tam1", "A6" to "iki")[d]!!,
        )

        override fun dokun(refX: Double, refY: Double) {
            val deste = Math.abs(refX - 800) < 40 && Math.abs(refY - 598) < 30
            val kartAt = Math.abs(refX - 1160) < 60 && Math.abs(refY - 712) < 20
            val el = Math.abs(refY - 300) < 20
            val evet = Math.abs(refX - 919) < 40 && Math.abs(refY - 531) < 20
            dokunuslar.add("$d:${refX.toInt()},${refY.toInt()}")
            when {
                d == "A0" && deste -> d = "A1"
                d == "A1" && kartAt -> d = "A2"
                d == "A2" && el -> d = "A3"
                d == "A3" && evet -> d = "A4"
                d == "A4" && deste -> d = "A5"
                d == "A5" && el -> if (++say == 3) { d = "A6"; say = 0 }
            }
        }

        override fun bekle(ms: Long) {}
        override fun durum(metin: String) { durumlar.add(metin) }
        override fun kaydet(kare: Frame, ad: String) {}
    }

    @Test
    fun seriYokkenKartAtarVeCeker() {
        val tel = AviSahte(resimler + ("kayik2" to yukle("kayik2")) + ("at" to yukle("at")))
        // Avı yalnız destede >=19 kart varken (ilk karar) yapılır; sonrasında eldeki en iyi üçlü konur.
        val ayar = BotAyar(tur = 1, hedefPuan = 0, renkliSeriAvi = true, aviMinDeste = 19, bitirBas = false)
        try {
            Bot(tel, ayar, sablon, puanSablon).oyna()
        } catch (e: Durdur) {
            // İkinci karar sahte telefonda sürdürülemez; yalnızca ilk av sırası denetlenir
        }
        val sira = tel.dokunuslar.filter { !it.startsWith("A0") }.map { it.substringBefore(":") }
        assertTrue(tel.durumlar.any { it.contains("Puanlı üçlü yok") })
        // Kart At (A1), kart (A2), Evet (A3), çek (A4)
        assertEquals(listOf("A1", "A2", "A3", "A4"), sira.take(4))
    }

    /** Oyun kendiliğinden yeni oyuna geçer (Auto Restart): deste sayısı 16'dan 19'a çıkar. */
    private class YeniOyunSahte(val r: Map<String, Frame>) : Cihaz {
        var d = "E0"
        var say = 0
        val dokunuslar = ArrayList<String>()
        val durumlar = ArrayList<String>()

        override fun ekran(): Frame = r.getValue(mapOf("E0" to "tam2", "E1" to "tam1", "E2" to "iki")[d]!!)

        override fun dokun(refX: Double, refY: Double) {
            val el = Math.abs(refY - 300) < 20
            dokunuslar.add("$d:${refX.toInt()},${refY.toInt()}")
            if (el && ++say == 3) {
                say = 0
                d = if (d == "E0") "E1" else "E2"
            }
        }

        override fun bekle(ms: Long) {}
        override fun durum(metin: String) { durumlar.add(metin) }
        override fun kaydet(kare: Frame, ad: String) {}
    }

    @Test
    fun desteSayisiArtincaYeniOyunuAnlar() {
        val tel = YeniOyunSahte(resimler)
        val ayar = BotAyar(tur = 1, hedefPuan = 0, renkliSeriAvi = false, bitirBas = false)
        try {
            Bot(tel, ayar, sablon, puanSablon).oyna()
        } catch (e: Durdur) {
            // Sahte telefonda son durumda deste sayacı 19 kalıp kart gelmediği için çekme hatası beklenir
            assertTrue(e.message!!, e.message!!.contains("çekilemiyor"))
        }
        assertTrue(tel.durumlar.any { it.contains("Yeni oyun başladı") })
    }

    @Test
    fun yeniOyundaKartTakibiSifirlanipAviDevamEder() {
        // Eski oyundan kalma "görülen kart" listesi yüzünden av kapanmamalı: yeni oyunda (deste 19) kart atılır
        val tel = AviSahte(resimler + ("kayik2" to yukle("kayik2")) + ("at" to yukle("at")))
        val ayar = BotAyar(tur = 1, hedefPuan = 0, renkliSeriAvi = true, aviMinDeste = 5, bitirBas = false)
        try {
            Bot(tel, ayar, sablon, puanSablon).oyna()
        } catch (e: Durdur) {
        }
        assertTrue(tel.durumlar.any { it.contains("Puanlı üçlü yok") && it.contains("destede ~19") })
    }

    @Test
    fun beklenmedikPenceredeDokunmaz() {
        val tel = Sahte(resimler)
        tel.d = "DLG"
        try {
            Bot(tel, BotAyar(tur = 1), sablon).oyna()
            throw AssertionError("Durdur bekleniyordu")
        } catch (e: Durdur) {
            assertTrue(e.message!!.contains("Evet/Hayır"))
        }
        assertTrue(tel.dokunuslar.isEmpty())
    }
}
