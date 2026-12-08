package com.okeybot.yardimci

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Bir yazının ikili (beyaz yazı = true) maskesi. */
class Maske2D(val w: Int, val h: Int, val v: BooleanArray) {
    fun at(x: Int, y: Int) = v[y * w + x]

    companion object {
        /** Test dosyası biçimi: ilk satır "genişlik yükseklik", sonra her satır 0/1 dizisi. */
        fun metinden(metin: String): Maske2D {
            val satirlar = metin.lines().filter { it.isNotBlank() }
            val (w, h) = satirlar[0].trim().split(" ").map { it.toInt() }
            val v = BooleanArray(w * h)
            for (y in 0 until h) for (x in 0 until w) v[y * w + x] = satirlar[1 + y][x] == '1'
            return Maske2D(w, h, v)
        }
    }
}

/** Ekranda bulunan bir isim etiketi. x, y: referans ekranda etiketin merkezi. */
class EtiketKonum(val x: Double, val y: Double, val skor: Double, val pxX: Int, val pxY: Int)

/**
 * Oyunun dünyadaki isim yazılarını (Roboto, beyaz) bulur. Aranan isim Roboto'dan çizilip ekrandaki
 * beyaz yazı kümeleriyle karşılaştırılır; başka isimler düşük puan alır.
 */
object Etiket {
    /** Dice puanı bu değerin üstündeyse aranan isim sayılır (doğru isim ~0.65-0.7, yanlış isim <=0.45). */
    const val SKOR_ESIK = 0.52

    /** Yazı parlak ve renksiz: V>185, S<70. */
    fun beyazMaske(f: Frame): BooleanArray {
        val m = BooleanArray(f.w * f.h)
        for (i in f.px.indices) {
            val c = f.px[i]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            val mx = max(r, max(g, b))
            if (mx <= 185) continue
            val mn = min(r, min(g, b))
            if ((mx - mn) * 255 < 70 * mx) m[i] = true
        }
        return m
    }

    class Kutu(val x0: Int, val y0: Int, val x1: Int, val y1: Int)

    /** Harfleri tek yazıya bağlamak için yatay boşlukları kapatıp bağlı bileşenlerin kutularını verir. */
    fun bilesenler(m: BooleanArray, w: Int, h: Int, bosluk: Int = 10): List<Kutu> {
        val k = m.copyOf()
        for (y in 0 until h) {
            var son = -1
            val taban = y * w
            for (x in 0 until w) {
                if (!m[taban + x]) continue
                if (son in 0 until x - 1 && x - son - 1 <= bosluk) {
                    for (xx in son + 1 until x) k[taban + xx] = true
                }
                son = x
            }
        }
        val gorulen = BooleanArray(w * h)
        val kuyruk = IntArray(w * h)
        val liste = ArrayList<Kutu>()
        for (bas in 0 until w * h) {
            if (!k[bas] || gorulen[bas]) continue
            var bas_i = 0
            var son_i = 0
            kuyruk[son_i++] = bas
            gorulen[bas] = true
            var x0 = w
            var y0 = h
            var x1 = -1
            var y1 = -1
            while (bas_i < son_i) {
                val p = kuyruk[bas_i++]
                val cy = p / w
                val cx = p - cy * w
                if (cx < x0) x0 = cx
                if (cx > x1) x1 = cx
                if (cy < y0) y0 = cy
                if (cy > y1) y1 = cy
                for (dy in -2..2) {
                    val ny = cy + dy
                    if (ny < 0 || ny >= h) continue
                    for (dx in -1..1) {
                        val nx = cx + dx
                        if (nx < 0 || nx >= w) continue
                        val q = ny * w + nx
                        if (k[q] && !gorulen[q]) {
                            gorulen[q] = true
                            kuyruk[son_i++] = q
                        }
                    }
                }
            }
            liste.add(Kutu(x0, y0, x1, y1))
        }
        return liste
    }

    private fun dice(m: BooleanArray, w: Int, xa: Int, ya: Int, s: Maske2D): Double {
        var kesisim = 0
        var a = 0
        var b = 0
        for (y in 0 until s.h) {
            val mt = (ya + y) * w + xa
            val st = y * s.w
            for (x in 0 until s.w) {
                val mv = m[mt + x]
                val sv = s.v[st + x]
                if (mv) a++
                if (sv) b++
                if (mv && sv) kesisim++
            }
        }
        return 2.0 * kesisim / max(1, a + b)
    }

    /** Karede şablonla eşleşen isim etiketlerini bulur (skora göre azalan). */
    fun bul(f: Frame, sablon: Maske2D, esik: Double = SKOR_ESIK): List<EtiketKonum> {
        val m = beyazMaske(f)
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val sonuc = ArrayList<EtiketKonum>()
        for (k in bilesenler(m, f.w, f.h)) {
            val w = k.x1 - k.x0 + 1
            val h = k.y1 - k.y0 + 1
            if (w < 0.85 * sablon.w || w > 1.15 * sablon.w || h < 6 || h > sablon.h + 12) continue
            var en = -1.0
            var ex = 0
            var ey = 0
            for (oy in -3..3) for (ox in -3..3) {
                val xa = k.x0 + ox
                val ya = k.y0 + oy
                if (xa < 0 || ya < 0 || xa + sablon.w > f.w || ya + sablon.h > f.h) continue
                val d = dice(m, f.w, xa, ya, sablon)
                if (d > en) {
                    en = d
                    ex = xa
                    ey = ya
                }
            }
            if (en >= esik) sonuc.add(EtiketKonum((ex + sablon.w / 2.0) / sx, (ey + sablon.h / 2.0) / sy, en, ex, ey))
        }
        return sonuc.sortedByDescending { it.skor }
    }

    /**
     * İki tarama arasındaki kamera kayması: etiketler birlikte kaydığı için tüm çiftlerin farklarından
     * en çok oy alan fark. Eşleşme yoksa null.
     */
    fun kayma(onceki: List<EtiketKonum>, simdiki: List<EtiketKonum>, azamiKayma: Double = 400.0): Pair<Double, Double>? {
        if (onceki.isEmpty() || simdiki.isEmpty()) return null
        val oy = HashMap<Pair<Int, Int>, MutableList<Pair<Double, Double>>>()
        for (p in onceki) for (q in simdiki) {
            val dx = q.x - p.x
            val dy = q.y - p.y
            if (hypot(dx, dy) > azamiKayma) continue
            oy.getOrPut(Pair((dx / 6).roundToInt(), (dy / 6).roundToInt())) { ArrayList() }.add(Pair(dx, dy))
        }
        val en = oy.values.maxByOrNull { it.size } ?: return null
        return Pair(en.sumOf { it.first } / en.size, en.sumOf { it.second } / en.size)
    }

    /** Hedef panelinin çubuk uçlarındaki altın/ten rengi. */
    private fun tanMi(c: Int): Boolean {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        return r > 140 && g > 95 && b > 35 && r - b > 50 && g < r
    }

    /**
     * Bir taş hedeflenince üstte isim ve can çubuğu olan panel çıkıyor (ölünce kayboluyor). Panelin yeri
     * yatay kayabildiği için can çubuğunun iki ucundaki altın kapakları arar: aynı satırda ~204 birim arayla
     * iki kapak ve aralarında koyu çubuk. Can dolu ya da az olsa da kapaklar görünür.
     */
    fun hedefPaneliVar(f: Frame): Boolean {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val xa = (700 * sx).toInt().coerceIn(0, f.w - 1)
        val xb = (1700 * sx).toInt().coerceIn(xa + 1, f.w)
        val y0 = (228 * sy).toInt().coerceIn(0, f.h - 1)
        val y1 = (258 * sy).toInt().coerceIn(y0 + 1, f.h)
        var puan = 0
        for (y in y0 until y1) {
            val merkezler = ArrayList<Double>()
            var x = xa
            while (x < xb) {
                if (tanMi(f.px[y * f.w + x])) {
                    var j = x
                    while (j < xb && tanMi(f.px[y * f.w + j])) j++
                    val w = (j - x) / sx
                    if (w in 4.0..28.0) merkezler.add((x + j) / 2.0 / sx)
                    x = j
                } else {
                    x++
                }
            }
            var buldu = false
            for (i in merkezler.indices) {
                for (j in i + 1 until merkezler.size) {
                    val d = merkezler[j] - merkezler[i]
                    if (d < 190.0 || d > 220.0) continue
                    val ax = ((merkezler[i] + 16) * sx).toInt().coerceIn(0, f.w - 1)
                    val bx = ((merkezler[j] - 16) * sx).toInt().coerceIn(ax + 1, f.w)
                    // Çubuk düz renkli: gri iz ve kırmızı dolgu. Oyun penceresi süsleri gibi karışık alanlar elenir.
                    var duz = 0
                    for (xx in ax until bx) {
                        val c = f.px[y * f.w + xx]
                        val r = (c shr 16) and 255
                        val g = (c shr 8) and 255
                        val b = c and 255
                        val gri = max(r, max(g, b)) - min(r, min(g, b)) <= 14
                        val kirmizi = r > 100 && r - g > 40 && r - b > 40
                        if (gri || kirmizi) duz++
                    }
                    if (duz >= 0.9 * (bx - ax)) buldu = true
                }
            }
            if (buldu) puan++
        }
        return puan >= 3
    }

    fun uzaklik(a: EtiketKonum, x: Double, y: Double) = hypot(a.x - x, a.y - y)

    fun fark(a: Double, b: Double) = abs(a - b)
}
