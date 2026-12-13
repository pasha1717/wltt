package com.okeybot.pc

import com.okeybot.yardimci.Bot
import com.okeybot.yardimci.BotAyar
import com.okeybot.yardimci.Durdur
import com.okeybot.yardimci.MetinAyar
import com.okeybot.yardimci.MetinBot
import com.okeybot.yardimci.Strateji
import com.okeybot.yardimci.Vision
import java.awt.GridLayout
import java.awt.Rectangle
import java.io.File
import java.util.Properties
import javax.swing.*
import kotlin.concurrent.thread

private fun kaynak(ad: String) = Bot::class.java.getResourceAsStream("/$ad")!!.bufferedReader().use { it.readText() }

private val AYAR_DOSYASI = File("ayarlar.properties")

fun main() {
    SwingUtilities.invokeLater { Pencere().goster() }
}

class Pencere {
    private val p = Properties().apply { if (AYAR_DOSYASI.exists()) AYAR_DOSYASI.inputStream().use { load(it) } }
    private fun al(k: String, v: String) = p.getProperty(k, v)

    private val mod = JComboBox(arrayOf("Okey kart oyunu", "Metin kesici")).apply { selectedIndex = al("mod", "0").toInt() }
    private val tur = JTextField(al("tur", "3"))
    private val hiz = JTextField(al("hiz", "1.0"))
    private val avi = JCheckBox("Puanlı üçlü yoksa kart at, yenisini çek", al("avi", "true").toBoolean())
    private val aviMin = JTextField(al("aviMin", "5"))
    private val hedef = JTextField(al("hedef", "50"))
    private val bitir = JCheckBox("Tur sonunda Bitir + Evet", al("bitir", "true").toBoolean())
    private val ad = JTextField(al("metinAd", "Karanlık Metini"))
    private val sure = JTextField(al("metinSure", "90"))
    private val bekleSn = JTextField(al("metinBekle", "120"))
    private val enFazla = JTextField(al("metinEnFazla", "0"))
    private val saldiri = JCheckBox("Dokununca saldırı düğmesine de bas", al("saldiri", "false").toBoolean())
    private val bolge = JTextField(al("bolge", ""))
    private val durumEtiketi = JTextArea(5, 30).apply { isEditable = false; lineWrap = true; wrapStyleWord = true }
    private val dugme = JButton("Başlat")
    private val oku = JButton("Eli oku (test)")

    @Volatile private var calisiyor = false
    @Volatile private var durdur = false

    private fun durum(s: String) = SwingUtilities.invokeLater { durumEtiketi.text = s }

    private fun kaydet() {
        p["mod"] = mod.selectedIndex.toString(); p["tur"] = tur.text; p["hiz"] = hiz.text
        p["avi"] = avi.isSelected.toString(); p["aviMin"] = aviMin.text; p["hedef"] = hedef.text
        p["bitir"] = bitir.isSelected.toString(); p["metinAd"] = ad.text; p["metinSure"] = sure.text
        p["metinBekle"] = bekleSn.text; p["metinEnFazla"] = enFazla.text; p["saldiri"] = saldiri.isSelected.toString()
        p["bolge"] = bolge.text
        AYAR_DOSYASI.outputStream().use { p.store(it, "Okey Yardimcisi PC") }
    }

    /** "x,y,genişlik,yükseklik" ya da boş (tüm ekran). */
    private fun bolgeOku(): Rectangle {
        val t = bolge.text.trim()
        if (t.isEmpty()) return PcCihaz.ekranBolgesi()
        val d = t.split(",").map { it.trim().toInt() }
        require(d.size == 4) { "Bölge 'x,y,genişlik,yükseklik' olmalı" }
        return Rectangle(d[0], d[1], d[2], d[3])
    }

    private fun cihaz() = PcCihaz(bolgeOku(), ::durum) { durdur }

    fun goster() {
        val f = JFrame("Okey Yardımcısı (PC)")
        f.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
        val panel = JPanel(GridLayout(0, 2, 6, 3))
        fun satir(e: String, c: java.awt.Component) { panel.add(JLabel(e)); panel.add(c) }
        satir("Mod", mod)
        panel.add(JLabel("— Okey —")); panel.add(JLabel(""))
        satir("Tur sayısı", tur); satir("Hız (1.0 normal)", hiz)
        panel.add(avi); panel.add(JLabel("")); satir("Avı bırakma (kalan deste)", aviMin)
        satir("Hedef puan (0: sonuna kadar)", hedef); panel.add(bitir); panel.add(JLabel(""))
        panel.add(JLabel("— Metin —")); panel.add(JLabel(""))
        satir("Taşın adı", ad); satir("Taş başı süre (sn)", sure); satir("Taş görünmezse bekle (sn)", bekleSn)
        satir("En fazla taş (0: sınırsız)", enFazla); panel.add(saldiri); panel.add(JLabel(""))
        panel.add(JLabel("— Ekran —")); panel.add(JLabel(""))
        satir("Oyun bölgesi x,y,gen,yük (boş: tüm ekran)", bolge)
        panel.add(dugme); panel.add(oku)
        val kok = JPanel(java.awt.BorderLayout(4, 4))
        kok.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
        kok.add(panel, java.awt.BorderLayout.NORTH)
        kok.add(JScrollPane(durumEtiketi), java.awt.BorderLayout.CENTER)
        kok.add(JLabel("Acil durdurma: fareyi ekranın sol üst köşesine götür."), java.awt.BorderLayout.SOUTH)
        f.contentPane = kok
        f.pack()
        f.isAlwaysOnTop = true
        f.setLocation(Math.max(0, java.awt.Toolkit.getDefaultToolkit().screenSize.width - f.width - 10), 40)
        f.isVisible = true
        dugme.addActionListener { if (calisiyor) durdur = true else baslat() }
        oku.addActionListener { if (!calisiyor) elOku() }
    }

    private fun sayi(t: JTextField, v: Double) = t.text.trim().replace(',', '.').toDoubleOrNull() ?: v

    private fun elOku() {
        thread {
            try {
                durdur = false
                val c = cihaz()
                Thread.sleep(1500)
                val f = c.ekran()
                val sab = Vision.sablonlariOku(kaynak("sablon.txt"))
                val puan = Vision.sablonlariOku(kaynak("puan_sablon.txt"))
                val konum = Vision.pencereKonumu(f)
                val dx = konum?.first
                val dyy = konum?.second ?: 0.0
                val el = com.okeybot.yardimci.Konum.ELX.joinToString(" ") {
                    when (val y = Vision.kartOku(f, it + (dx ?: 0.0), com.okeybot.yardimci.Konum.ELY + dyy, sab)) {
                        is com.okeybot.yardimci.Yuva.Bos -> "-"
                        is com.okeybot.yardimci.Yuva.Belirsiz -> "?"
                        is com.okeybot.yardimci.Yuva.Dolu -> if (y.sayi == null) "?" else "${y.sayi}${y.renk[0]}"
                    }
                }
                val d = dx ?: 0.0
                durum("Pencere konumu: ${konum ?: "bulunamadı"}\nEl: $el\nPuan: ${Vision.puanOku(f, puan, d, dyy)}\nDeste: ${Vision.sayiOku(f, (882 + d).toInt(), (626 + dyy).toInt(), (913 + d).toInt(), (648 + dyy).toInt(), puan)}\nGördüğü ekran kayitlar klasörüne kaydedildi.")
                c.kaydet(f, "test")
            } catch (e: Exception) {
                durum("Hata: ${e.javaClass.simpleName} ${e.message}")
            }
        }
    }

    private fun baslat() {
        try {
            kaydet()
            val c = cihaz()
            calisiyor = true
            durdur = false
            dugme.text = "Durdur"
            thread(name = "bot") {
                try {
                    durum("5 sn sonra başlıyor, oyun penceresini öne getir...")
                    Thread.sleep(5000)
                    if (mod.selectedIndex == 0) okeyCalistir(c) else metinCalistir(c)
                } catch (e: Durdur) {
                    durum(e.message ?: "Durdu")
                } catch (e: Exception) {
                    durum("Hata: ${e.javaClass.simpleName} ${e.message}")
                } finally {
                    calisiyor = false
                    SwingUtilities.invokeLater { dugme.text = "Başlat" }
                }
            }
        } catch (e: Exception) {
            durum("Ayar hatası: ${e.message}")
        }
    }

    private fun okeyCalistir(c: PcCihaz) {
        val ayar = BotAyar(
            tur = sayi(tur, 3.0).toInt().coerceAtLeast(1), hiz = sayi(hiz, 1.0).coerceIn(0.3, 5.0),
            renkliSeriAvi = avi.isSelected, aviMinDeste = sayi(aviMin, 5.0).toInt().coerceIn(0, 24),
            bitirBas = bitir.isSelected, agirlik = Strateji.VARSAYILAN, hedefPuan = sayi(hedef, 50.0).toInt(),
        )
        val bot = Bot(c, ayar, Vision.sablonlariOku(kaynak("sablon.txt")), Vision.sablonlariOku(kaynak("puan_sablon.txt")))
        val n = bot.oyna()
        durum("Bitti. $n hamle.")
    }

    private fun metinCalistir(c: PcCihaz) {
        val ayar = MetinAyar(
            ad = ad.text.trim(), tasSuresiSn = sayi(sure, 90.0).toInt(), saldiriTusu = saldiri.isSelected,
            bekleSn = sayi(bekleSn, 120.0).toInt(), hiz = sayi(hiz, 1.0).coerceIn(0.3, 5.0),
            enFazlaTas = sayi(enFazla, 0.0).toInt(),
        )
        val sab = MetinSablon.uret(ayar.ad, c.ekran().h)
        val bot = MetinBot(c, ayar, sab)
        try {
            durum("Bitti. ${bot.calis()} taş kesildi.")
        } catch (e: Durdur) {
            durum("${e.message} Kesilen: ${bot.kesilen}")
        }
    }
}
