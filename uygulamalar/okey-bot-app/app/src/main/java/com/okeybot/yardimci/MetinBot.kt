package com.okeybot.yardimci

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
)

object MetinKonum {
    /** Karakterin ekrandaki yeri (en yakın taşı seçmek için). */
    val KARAKTER = Pair(990.0, 470.0)
    val SALDIRI = Pair(1717.0, 780.0)

    /** İsim yazısının merkezinden taşın gövdesine kadar aşağı mesafe (referans birim). */
    const val DOKUNMA_OFSET = 52.0

    /** Dokunulmayacak arayüz alanları: x0, y0, x1, y1. */
    val YASAK = listOf(
        intArrayOf(880, 0, 1780, 100),
        intArrayOf(80, 95, 610, 200),
        intArrayOf(1770, 0, 2000, 300),
        intArrayOf(1320, 420, 2000, 923),
        intArrayOf(0, 340, 440, 923),
        intArrayOf(0, 820, 2000, 923),
    )

    fun yasakMi(x: Double, y: Double) = YASAK.any { x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] }
}

/**
 * Seçilen isimdeki Metin taşlarını keser: ekrandaki isim yazılarından aranan ismi bulur, karaktere en yakın
 * taşa dokunur, taşın yazısı kaybolunca (kamera kaymasını hesaba katarak) kesildi sayıp sıradakine geçer.
 */
class MetinBot(private val c: Cihaz, private val ayar: MetinAyar, private val sablon: Maske2D) {
    var kesilen = 0
        private set

    private fun bekle(ms: Long) = c.bekle((ms * ayar.hiz).toLong())

    private fun uygun(e: EtiketKonum) = !MetinKonum.yasakMi(e.x, e.y + MetinKonum.DOKUNMA_OFSET)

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

    private fun tasKes(hedef: EtiketKonum, ilk: List<EtiketKonum>) {
        var iz = Pair(hedef.x, hedef.y)
        var onceki = ilk
        val basla = c.simdi()
        c.dokun(hedef.x, hedef.y + MetinKonum.DOKUNMA_OFSET)
        c.durum("${kesilen + 1}. taşa vuruluyor (kesilen: $kesilen)")
        var kayip = 0
        while (true) {
            bekle(1500)
            if (ayar.saldiriTusu) c.dokun(MetinKonum.SALDIRI.first, MetinKonum.SALDIRI.second)
            val simdiki = Etiket.bul(c.ekran(), sablon)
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
            if ((c.simdi() - basla) / 1000 > ayar.tasSuresiSn) {
                c.durum("Süre doldu, sıradaki taşa geçiliyor (kesilen: $kesilen)")
                return
            }
        }
    }
}
