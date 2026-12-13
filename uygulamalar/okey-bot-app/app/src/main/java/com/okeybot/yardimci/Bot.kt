package com.okeybot.yardimci

import kotlin.math.roundToInt

class Durdur(mesaj: String) : Exception(mesaj)

/** Bot'un telefonla konuştuğu yer: ekran al, dokun, bekle. */
interface Cihaz {
    fun ekran(): Frame
    fun dokun(refX: Double, refY: Double)

    /** Beklerken durdurma istenirse Durdur fırlatır. */
    fun bekle(ms: Long)
    fun durum(metin: String)
    fun kaydet(kare: Frame, ad: String)

    /** Milisaniye saati. Testlerde sanal saatle değiştirilir. */
    fun simdi(): Long = System.currentTimeMillis()
}

class BotAyar(
    val tur: Int = 3,
    val hiz: Double = 1.0,
    /** Aynı renk seri avı: seri yokken gereksiz kartı atıp yeni kart çeker. */
    val renkliSeriAvi: Boolean = false,
    /** Destede bu kadar kart kalınca avı bırakıp eldeki en iyi üçlüyü koyar. */
    val aviMinDeste: Int = 5,
    val bitirBas: Boolean = true,
    val agirlik: Map<String, Double> = Strateji.VARSAYILAN,
    val enFazlaHamle: Int = 40,
    val desteBoyutu: Int = 24,
    /** Puan bu değere ulaşınca turu bitirir. 0: sonuna kadar oyna. */
    val hedefPuan: Int = 50,
)

object Konum {
    val ELX = doubleArrayOf(783.0, 884.0, 985.0, 1086.0, 1187.0)
    const val ELY = 300.0
    val DESTE = Pair(800.0, 598.0)
    val BITIR = Pair(988.0, 796.0)
    val KART_AT = Pair(1160.0, 712.0)
    val EVET = Pair(919.0, 531.0)
    val PENCERE = intArrayOf(700, 215, 1280, 690)
}

class Bot(
    private val c: Cihaz,
    private val ayar: BotAyar,
    private val sablon: List<Sablon>,
    private val puanSablon: List<Sablon> = emptyList(),
) {
    /** Her hamleden sonra alınan oyun penceresi görüntüleri (özet için). */
    val kareler = ArrayList<Frame>()

    /** Oyun penceresinin yatay kayması (referans birim). Her ekran görüntüsünde yeniden bulunur. */
    private var dx = 0.0

    /** Pencerenin dikey kayması (oyunda sürüklenmişse). */
    private var dy = 0.0

    /** Son bulunan Evet/Hayır penceresinin kayması: pencereyle mi gidiyor, ekranda sabit mi, bilinmiyor; ikisi de denenir. */
    private var evetDx = 0.0
    private var evetDy = 0.0
    private var pencereYok = 0

    private fun ekranAl(): Frame {
        val f = c.ekran()
        val d = Vision.pencereKonumu(f)
        if (d != null) {
            dx = d.first
            dy = d.second
            pencereYok = 0
        } else if (++pencereYok >= 5) {
            c.kaydet(f, "pencere_yok")
            throw Durdur("Okey penceresi bulunamadı. Pencere açık mı?")
        }
        return f
    }

    private fun bekle(ms: Long) = c.bekle((ms * ayar.hiz).toLong())

    private fun dokun(p: Pair<Double, Double>) = c.dokun(p.first + dx, p.second + dy)

    private fun elOku(f: Frame): List<Yuva> = Konum.ELX.map { Vision.kartOku(f, it + dx, Konum.ELY + dy, sablon) }

    private fun pencereKes(f: Frame): Frame {
        val k = dx.roundToInt()
        val m = dy.roundToInt()
        return Vision.kes(f, Konum.PENCERE[0] + k, Konum.PENCERE[1] + m, Konum.PENCERE[2] + k, Konum.PENCERE[3] + m)
    }

    private fun yaz(el: List<Yuva>): String = el.joinToString(" ") {
        when {
            it is Yuva.Bos -> "-"
            it is Yuva.Dolu && it.sayi != null -> "${it.sayi}${it.renk[0]}"
            else -> "?"
        }
    }

    private fun belirsizMi(y: Yuva) = y is Yuva.Belirsiz || (y is Yuva.Dolu && y.sayi == null)

    /** Animasyon bitip iki okuma aynı olana kadar bekler. */
    private fun kararliEl(): Pair<Frame, List<Yuva>> {
        var onceki: String? = null
        var f = ekranAl()
        var el = elOku(f)
        for (i in 0 until 6) {
            f = ekranAl()
            el = elOku(f)
            val imza = yaz(el)
            if (imza == onceki) break
            onceki = imza
            c.bekle(350)
        }
        return Pair(f, el)
    }

    /** Puan alanını iki kez okuyup aynı çıkarsa değeri verir. Okunamazsa null. */
    private fun puanOku(): Int? {
        if (puanSablon.isEmpty()) return null
        var onceki: Int? = null
        for (i in 0 until 3) {
            val p = Vision.puanOku(ekranAl(), puanSablon, dx, dy)
            if (p != null && p == onceki) return p
            onceki = p
            c.bekle(300)
        }
        return null
    }

    /** Desteden kalan kart sayısı ("X 19" kutusu). Okunamazsa null. */
    private fun desteOku(f: Frame): Int? {
        if (puanSablon.isEmpty()) return null
        val k = dx.roundToInt()
        val m = dy.roundToInt()
        return Vision.sayiOku(f, 882 + k, 626 + m, 913 + k, 648 + m, puanSablon)
    }

    private fun hedefeUlasti(): Boolean {
        if (ayar.hedefPuan <= 0) return false
        val p = puanOku()
        if (p == null) {
            c.durum("Puan okunamadı")
            return false
        }
        c.durum("Puan: $p")
        return p >= ayar.hedefPuan
    }

    private fun yuvayaDokun(yuva: Int) {
        c.dokun(Konum.ELX[yuva] + dx, Konum.ELY + dy)
        bekle(500)
    }

    /** Evet/Hayır penceresini önce Okey penceresiyle birlikte kaymış, sonra yalnız yatay, sonra ekran ortasında arar. */
    private fun diyalogBul(f: Frame): String? {
        for ((ax, ay) in listOf(Pair(dx, dy), Pair(dx, 0.0), Pair(0.0, 0.0))) {
            val t = Vision.diyalogTuru(f, ax, ay)
            if (t != null) {
                evetDx = ax
                evetDy = ay
                return t
            }
        }
        return null
    }

    private fun diyalogBekle(tur: String, deneme: Int = 12): Boolean {
        repeat(deneme) {
            bekle(500)
            // Türü ayırmak arka plana bağlı (sol kenar oyun dünyasına denk geliyor); beklenen anda çıkan pencere bizimkidir.
            if (diyalogBul(ekranAl()) != null) return true
        }
        return false
    }

    /** Kart At, kart, Evet. Kart gerçekten gitmediyse ya da pencere çıkmadıysa durur. */
    private fun kartDegistir(yuva: Int, eski: Kart) {
        dokun(Konum.KART_AT)
        bekle(500)
        yuvayaDokun(yuva)
        if (!diyalogBekle("at", 8)) {
            // Oyun geç tepki verdiyse ya da dokunuş kaçtıysa karta bir kez daha dokun
            yuvayaDokun(yuva)
        }
        if (diyalogBul(ekranAl()) == null && !diyalogBekle("at", 12)) throw Durdur("Kart At sonrası 'kartı at' penceresi çıkmadı. Sıra farklı olabilir.")
        c.dokun(Konum.EVET.first + evetDx, Konum.EVET.second + evetDy)
        bekle(800)
        val y = kararliEl().second[yuva]
        if (y is Yuva.Dolu && y.sayi == eski.sayi && y.renk == eski.renk) {
            throw Durdur("Kart atılamadı: ${eski.sayi}${eski.renk[0]} yerinde duruyor.")
        }
    }

    private fun turBitir() {
        dokun(Konum.BITIR)
        if (!diyalogBekle("bitir")) throw Durdur("Bitir sonrası 'turu bitir' penceresi çıkmadı.")
        c.dokun(Konum.EVET.first + evetDx, Konum.EVET.second + evetDy)
        bekle(2000)
    }

    private fun turOyna(): Int {
        var desteBitti = false
        var cekBasarisiz = 0
        var belirsiz = 0
        var hamle = 0
        val goruldu = HashSet<Kart>()
        var atilan = 0
        var sonDeste: Int? = null
        if (hedefeUlasti()) {
            c.durum("Puan zaten ${ayar.hedefPuan} ve üstü: tur bitiriliyor")
            return hamle
        }
        while (hamle < ayar.enFazlaHamle) {
            val (img, el) = kararliEl()
            c.durum("El: ${yaz(el)}")
            if (diyalogBul(img) != null) throw Durdur("Beklemediğim bir Evet/Hayır penceresi açık, dokunmadım.")
            if (el.any { belirsizMi(it) }) {
                belirsiz++
                if (belirsiz >= 2) {
                    c.kaydet(img, "bilinmeyen")
                    val hepsi = el.all { it is Yuva.Belirsiz }
                    throw Durdur(
                        if (hepsi) "Kartlar okunamadı. Okey penceresi açık mı?"
                        else "Tanımadığım bir kart var (${yaz(el)}). Ekran görüntüsünü Galeri > OkeyYardimci'a kaydettim."
                    )
                }
                c.bekle(800)
                continue
            }
            belirsiz = 0
            val kartlar = HashMap<Int, Kart>()
            el.forEachIndexed { i, y -> if (y is Yuva.Dolu) kartlar[i] = Kart(y.sayi!!, y.renk) }
            val deste = desteOku(img)
            if (deste != null && sonDeste != null && deste > sonDeste) {
                // Deste sayısı arttı: yeni oyun başladı (oyunun Auto Restart'ı kendiliğinden başlatmış olabilir)
                c.durum("Yeni oyun başladı, kart takibi sıfırlandı")
                goruldu.clear()
                desteBitti = false
                cekBasarisiz = 0
                atilan = 0
            }
            if (deste != null) {
                sonDeste = deste
                if (deste == 0) desteBitti = true
            }
            goruldu.addAll(kartlar.values)
            if (kartlar.isEmpty() && desteBitti) return hamle
            if (kartlar.size < el.size && !desteBitti) {
                val once = yaz(el)
                dokun(Konum.DESTE)
                bekle(800)
                val (img2, el2) = kararliEl()
                if (yaz(el2) == once) {
                    cekBasarisiz++
                    // Deste sayacı okunabiliyorsa onunla karşılaştır: sayaç 0 değilse deste bitmemiştir.
                    val kalan = desteOku(img2)
                    if (kalan == 0 || (kalan == null && cekBasarisiz >= 2)) {
                        desteBitti = true
                        c.durum("Deste bitmiş görünüyor")
                    } else if (cekBasarisiz >= 6) {
                        throw Durdur("Desteden kart çekilemiyor (sayaç ${kalan ?: "?"}). Yeşil desteye dokunuş işlemiyor olabilir.")
                    }
                } else {
                    cekBasarisiz = 0
                }
                continue
            }
            if (kartlar.size < 3) {
                c.durum("Elde 3'ten az kart var ve deste boş: tur bitti.")
                kareler.add(pencereKes(ekranAl()))
                return hamle
            }
            val desteKalan = deste ?: (ayar.desteBoyutu - goruldu.size)
            val karar = Strateji.karar(kartlar, goruldu, desteKalan, ayar.agirlik, ayar.renkliSeriAvi && !desteBitti && (deste != null || atilan < ayar.desteBoyutu), ayar.aviMinDeste)
            if (karar is Strateji.Karar.Degistir) {
                val atilacak = kartlar.getValue(karar.yuva)
                c.durum("Puanlı üçlü yok: ${atilacak.sayi}${atilacak.renk[0]} atılıyor (destede ~$desteKalan kart)")
                kartDegistir(karar.yuva, atilacak)
                atilan++
                continue
            }
            val secim = (karar as Strateji.Karar.Yerlestir).secim
            val ad = secim.yuvalar.joinToString(" + ") { "${kartlar[it]!!.sayi}${kartlar[it]!!.renk[0]}" }
            c.durum("Seçilen: $ad (${secim.tip}) [deste $desteKalan${if (desteBitti) ", bitti" else ""}]")
            for (i in secim.yuvalar) yuvayaDokun(i)
            bekle(2200)
            kareler.add(pencereKes(ekranAl()))
            hamle++
            if (hedefeUlasti()) {
                c.durum("Puan ${ayar.hedefPuan}'e ulaştı: tur bitiriliyor")
                return hamle
            }
        }
        return hamle
    }

    /** Ayarlardaki tur sayısı kadar oynar. Yapılan toplam hamleyi döndürür. */
    fun oyna(): Int {
        var toplam = 0
        for (tur in 1..ayar.tur) {
            c.durum("Tur $tur/${ayar.tur}")
            val hamle = turOyna()
            toplam += hamle
            c.durum("Tur $tur: $hamle hamle")
            if (!ayar.bitirBas) break
            turBitir()
            c.durum("Tur $tur bitirildi, kazanç alındı")
        }
        return toplam
    }
}
