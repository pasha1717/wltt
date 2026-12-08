package com.okeybot.yardimci

import kotlin.math.hypot

class MetinAyar(
    /** Kesilecek taşın oyundaki adı, örneğin "Karanlık Metini". */
    val ad: String = "Karanlık Metini",
    /** Bir taşa en çok bu kadar saniye vurulur; dolunca sıradakine geçilir. */
    val tasSuresiSn: Int = 90,
    /** Taşa dokunduktan sonra saldırı tuşuna da basar (karakter kendiliğinden vurmuyorsa). */
    val saldiriTusu: Boolean = false,
    /** Ekranda taş görünmezse bu kadar saniye bekler, sonra durur (taşların yeniden doğması için). */
    val bekleSn: Int = 120,
    val hiz: Double = 1.0,
    /** 0: sınırsız. */
    val enFazlaTas: Int = 0,
    /** Hedef panelinden (isim ve can çubuğu) hedeflendiğini ve taşın öldüğünü anlar. Kapalıysa yalnızca yazı takibi. */
    val panelKullan: Boolean = true,
)

object MetinKonum {
    /** Karakterin ekrandaki yeri (en yakın taşı seçmek için). */
    val KARAKTER = Pair(990.0, 470.0)
    val SALDIRI = Pair(1717.0, 780.0)

    /** İsim yazısının merkezinden taşın gövdesine kadar aşağı mesafe (referans birim). */
    const val DOKUNMA_OFSET = 52.0

    /** Etiketin merkezine göre denenecek dokunma noktaları (dx, dy). */
    val DOKUNMA_NOKTALARI = listOf(
        Pair(0.0, 52.0), Pair(0.0, 72.0), Pair(-22.0, 62.0), Pair(22.0, 62.0), Pair(0.0, 32.0), Pair(0.0, 92.0),
    )

    /** Dokunulmayacak arayüz dikdörtgenleri: x0, y0, x1, y1. */
    val YASAK_DIKDORTGEN = listOf(
        intArrayOf(80, 0, 610, 200), // sol üst: oyuncu, para, eşya çubuğu
        intArrayOf(910, 0, 1765, 95), // üst simge sırası
        intArrayOf(1580, 95, 1765, 180), // WHEEL, BP
        intArrayOf(1770, 0, 2000, 295), // minimap ve koordinat yazısı
        intArrayOf(595, 200, 1340, 265), // hedef paneli
        intArrayOf(120, 630, 200, 870), // yakınlaştırma çubuğu
        intArrayOf(860, 870, 1110, 923), // alt yazı
    )

    /** Dokunulmayacak arayüz düğmeleri: merkez x, merkez y, yarıçap. */
    val YASAK_DAIRE = listOf(
        intArrayOf(139, 400, 42), intArrayOf(139, 495, 42), intArrayOf(139, 590, 42),
        intArrayOf(325, 710, 95), // joystick
        intArrayOf(1368, 465, 42), intArrayOf(1463, 465, 42), intArrayOf(1560, 465, 42),
        intArrayOf(1655, 465, 42), intArrayOf(1750, 465, 42), intArrayOf(1847, 465, 42),
        intArrayOf(1652, 628, 46), intArrayOf(1740, 620, 46), intArrayOf(1820, 650, 42),
        intArrayOf(1580, 690, 40), intArrayOf(1552, 770, 42), intArrayOf(1717, 780, 68),
        intArrayOf(1840, 765, 34), intArrayOf(1571, 857, 42), intArrayOf(1841, 850, 34),
        intArrayOf(878, 857, 36),
    )

    private const val KENAR = 8

    fun yasakMi(x: Double, y: Double): Boolean {
        if (YASAK_DIKDORTGEN.any { x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] }) return true
        return YASAK_DAIRE.any { hypot(x - it[0], y - it[1]) <= it[2] + KENAR }
    }

    /** Etiketli taşa dokunulabilecek, arayüze denk gelmeyen noktalar (öncelik sırasıyla). */
    fun dokunmaNoktalari(e: EtiketKonum): List<Pair<Double, Double>> =
        DOKUNMA_NOKTALARI.map { Pair(e.x + it.first, e.y + it.second) }.filter { !yasakMi(it.first, it.second) }
}

/**
 * Seçilen isimdeki Metin taşlarını keser: ekrandaki isim yazılarından aranan ismi bulur, karaktere en yakın
 * taşa dokunur. Taş hedeflenince çıkan hedef paneli görününce hedeflendi, panel kaybolunca taş kesildi sayılır.
 * Panel görünmüyorsa yazı takibine geçer: etiketlerin hepsinin birlikte kaymasını hesaplayıp izlediği taşın
 * yazısı kaybolunca kesildi sayar.
 */
class MetinBot(private val c: Cihaz, private val ayar: MetinAyar, private val sablon: Maske2D) {
    var kesilen = 0
        private set

    private var panelModu = ayar.panelKullan
    private var panelHic = 0

    /** Hedeflenemeyen etiketler (x, y, bırakılma saati): bir süre atlanır. */
    private val kotu = ArrayList<Triple<Double, Double, Long>>()

    private fun bekle(ms: Long) = c.bekle((ms * ayar.hiz).toLong())

    private fun uygun(e: EtiketKonum): Boolean {
        if (MetinKonum.dokunmaNoktalari(e).isEmpty()) return false
        val simdi = c.simdi()
        kotu.removeAll { simdi - it.third > 30_000 }
        return kotu.none { hypot(it.first - e.x, it.second - e.y) < 45.0 }
    }

    /** Etiketin izlenebilir olduğu alan: ekran kenarlarında ve arayüzün arkasında "kayboldu" sayılmaz. */
    private fun gorunur(x: Double, y: Double) =
        x > 60 && x < 1940 && y > 110 && y < 800 && !MetinKonum.yasakMi(x, y)

    fun calis(): Int {
        var bosBasi = 0L
        var kaydedildi = false
        while (ayar.enFazlaTas == 0 || kesilen < ayar.enFazlaTas) {
            val f = c.ekran()
            val liste = Etiket.bul(f, sablon).filter { uygun(it) }
            if (liste.isEmpty()) {
                val simdi = c.simdi()
                if (bosBasi == 0L) bosBasi = simdi
                val gecen = (simdi - bosBasi) / 1000
                if (!kaydedildi && gecen >= 10) {
                    c.kaydet(f, "metin_yok")
                    kaydedildi = true
                }
                if (gecen >= ayar.bekleSn) {
                    throw Durdur("'${ayar.ad}' $gecen sn boyunca görünmedi. Ekran görüntüsünü Galeri > OkeyYardimci'a kaydettim.")
                }
                c.durum("'${ayar.ad}' aranıyor... ($gecen sn) Kesilen: $kesilen")
                bekle(2500)
                continue
            }
            bosBasi = 0L
            kaydedildi = false
            val hedef = liste.minByOrNull { Etiket.uzaklik(it, MetinKonum.KARAKTER.first, MetinKonum.KARAKTER.second) }!!
            tasKes(hedef, liste)
        }
        return kesilen
    }

    /** Taşı hedefler: panel modunda panel çıkana kadar farklı noktalara dener. false: hedeflenemedi. */
    private fun hedefle(hedef: EtiketKonum): Boolean {
        val noktalar = MetinKonum.dokunmaNoktalari(hedef).take(3)
        for ((i, p) in noktalar.withIndex()) {
            c.dokun(p.first, p.second)
            c.durum("${kesilen + 1}. taş hedefleniyor (deneme ${i + 1})")
            if (!panelModu) return true
            for (k in 0 until 4) {
                bekle(700)
                if (Etiket.hedefPaneliVar(c.ekran())) {
                    panelHic = 0
                    return true
                }
            }
        }
        return false
    }

    private fun tasKes(hedef: EtiketKonum, ilk: List<EtiketKonum>) {
        val basla = c.simdi()
        if (!hedefle(hedef)) {
            kotu.add(Triple(hedef.x, hedef.y, c.simdi()))
            panelHic++
            if (panelModu && panelHic >= 3 && kesilen == 0) {
                panelModu = false
                c.durum("Hedef paneli görünmedi, yazı takibine geçildi")
            } else {
                c.durum("Taş hedeflenemedi, sıradakine geçiliyor")
            }
            return
        }
        var iz = Pair(hedef.x, hedef.y)
        var onceki = ilk
        c.durum("${kesilen + 1}. taşa vuruluyor (kesilen: $kesilen)")
        var kayip = 0
        var panelYok = 0
        while (true) {
            bekle(1500)
            if (ayar.saldiriTusu) c.dokun(MetinKonum.SALDIRI.first, MetinKonum.SALDIRI.second)
            val f = c.ekran()
            if (panelModu) {
                if (Etiket.hedefPaneliVar(f)) panelYok = 0 else panelYok++
                if (panelYok >= 2) {
                    kesilen++
                    c.durum("$kesilen. taş kesildi")
                    return
                }
            } else {
                val simdiki = Etiket.bul(f, sablon)
                val k = Etiket.kayma(onceki, simdiki, 250.0)
                if (k != null) iz = Pair(iz.first + k.first, iz.second + k.second)
                val yakin = simdiki.minByOrNull { Etiket.uzaklik(it, iz.first, iz.second) }
                if (yakin != null && Etiket.uzaklik(yakin, iz.first, iz.second) < 35.0) {
                    iz = Pair(yakin.x, yakin.y)
                    kayip = 0
                } else if (gorunur(iz.first, iz.second)) {
                    kayip++
                }
                onceki = simdiki
                if (kayip >= 2) {
                    kesilen++
                    c.durum("$kesilen. taş kesildi")
                    return
                }
            }
            if ((c.simdi() - basla) / 1000 > ayar.tasSuresiSn) {
                c.durum("Süre doldu, sıradaki taşa geçiliyor (kesilen: $kesilen)")
                return
            }
        }
    }
}
