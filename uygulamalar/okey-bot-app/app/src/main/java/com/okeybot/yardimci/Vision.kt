package com.okeybot.yardimci

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Koordinatlar bu boyuttaki ekrana göre verilir; her çözünürlüğe ölçeklenir. */
const val REF_W = 2000.0
const val REF_H = 923.0

/** 2-8 rakamlarının hepsi bundan geniş. 1 şablonu yokken tanınmayan daha dar bir rakam 1 sayılır. */
const val DAR_ORAN = 0.60f

class Frame(val w: Int, val h: Int, val px: IntArray)

/** Rakamın 16x24'lük ikili imzası ve genişlik/yükseklik oranı. */
class Imza(val v: FloatArray, val oran: Float)

class Sablon(val rakam: Int, val v: FloatArray, val oran: Float)

sealed class Yuva {
    object Bos : Yuva()
    object Belirsiz : Yuva()
    class Dolu(val renk: String, val sayi: Int?) : Yuva()
}

object Vision {
    const val IMZA_W = 16
    const val IMZA_H = 24

    /** Puan alanındaki rakamların imza boyutu. */
    const val SAYI_W = 10
    const val SAYI_H = 16

    /** PIL'in HSV'si gibi: h, s, v hepsi 0-255. */
    fun rgbToHsv(c: Int, out: FloatArray) {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        if (mx == mn) {
            out[0] = 0f
            out[1] = 0f
            out[2] = mx.toFloat()
            return
        }
        val d = (mx - mn).toFloat()
        val rc = (mx - r) / d
        val gc = (mx - g) / d
        val bc = (mx - b) / d
        var h = when {
            r == mx -> bc - gc
            g == mx -> 2f + rc - bc
            else -> 4f + gc - rc
        }
        h /= 6f
        h -= floor(h)
        out[0] = h * 255f
        out[1] = d / mx * 255f
        out[2] = mx.toFloat()
    }

    fun renkAdi(ton: Float): String = when {
        ton < 12 || ton > 235 -> "kirmizi"
        ton < 30 -> "turuncu"
        ton < 62 -> "sari"
        ton < 115 -> "yesil"
        ton < 178 -> "mavi"
        else -> "mor"
    }

    fun otsu(deger: IntArray): Int {
        val hist = IntArray(256)
        for (d in deger) hist[d.coerceIn(0, 255)]++
        val toplam = deger.size.toDouble()
        var sToplam = 0.0
        for (t in 0 until 256) sToplam += t * hist[t].toDouble()
        var enIyi = -1.0
        var esik = 128
        var w0 = 0.0
        var s0 = 0.0
        for (t in 0 until 256) {
            w0 += hist[t]
            if (w0 == 0.0) continue
            val w1 = toplam - w0
            if (w1 == 0.0) break
            s0 += t * hist[t].toDouble()
            val m0 = s0 / w0
            val m1 = (sToplam - s0) / w1
            val varyans = w0 * w1 * (m0 - m1) * (m0 - m1)
            if (varyans > enIyi) {
                enIyi = varyans
                esik = t
            }
        }
        return esik
    }

    /** PIL'in BILINEAR küçültmesiyle aynı mantık (ölçeğe göre genişleyen üçgen süzgeç). */
    fun yenidenBoyutla(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val ara = FloatArray(dw * sh)
        val olcekX = sw.toDouble() / dw
        val filtX = max(olcekX, 1.0)
        for (x in 0 until dw) {
            val merkez = (x + 0.5) * olcekX
            val xmin = max(0, (merkez - filtX + 0.5).toInt())
            val xmax = min(sw, (merkez + filtX + 0.5).toInt())
            val w = DoubleArray(max(0, xmax - xmin))
            var toplam = 0.0
            for (i in xmin until xmax) {
                val d = abs((i - merkez + 0.5) / filtX)
                val wv = if (d < 1.0) 1.0 - d else 0.0
                w[i - xmin] = wv
                toplam += wv
            }
            if (toplam == 0.0) toplam = 1.0
            for (y in 0 until sh) {
                var s = 0.0
                for (i in xmin until xmax) s += src[y * sw + i] * w[i - xmin]
                ara[y * dw + x] = (s / toplam).toFloat()
            }
        }
        val sonuc = FloatArray(dw * dh)
        val olcekY = sh.toDouble() / dh
        val filtY = max(olcekY, 1.0)
        for (y in 0 until dh) {
            val merkez = (y + 0.5) * olcekY
            val ymin = max(0, (merkez - filtY + 0.5).toInt())
            val ymax = min(sh, (merkez + filtY + 0.5).toInt())
            val w = DoubleArray(max(0, ymax - ymin))
            var toplam = 0.0
            for (j in ymin until ymax) {
                val d = abs((j - merkez + 0.5) / filtY)
                val wv = if (d < 1.0) 1.0 - d else 0.0
                w[j - ymin] = wv
                toplam += wv
            }
            if (toplam == 0.0) toplam = 1.0
            for (x in 0 until dw) {
                var s = 0.0
                for (j in ymin until ymax) s += ara[j * dw + x] * w[j - ymin]
                sonuc[y * dw + x] = (s / toplam).toFloat()
            }
        }
        return sonuc
    }

    /** Kartın ortasındaki koyu rakamı imzaya çevirir. Bulamazsa null. */
    fun rakamImzasi(v: IntArray, w: Int, h: Int): Imza? {
        val y0c = (0.18 * h).toInt()
        val y1c = (0.82 * h).toInt()
        val x0c = (0.2 * w).toInt()
        val x1c = (0.8 * w).toInt()
        val cw = x1c - x0c
        val ch = y1c - y0c
        if (cw <= 0 || ch <= 0) return null
        val orta = IntArray(cw * ch)
        for (y in 0 until ch) for (x in 0 until cw) orta[y * cw + x] = v[(y0c + y) * w + x0c + x]
        val esik = otsu(orta)
        var minY = Int.MAX_VALUE
        var maxY = -1
        var minX = Int.MAX_VALUE
        var maxX = -1
        var adet = 0
        for (y in 0 until ch) for (x in 0 until cw) {
            if (orta[y * cw + x] < esik) {
                adet++
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x < minX) minX = x
                if (x > maxX) maxX = x
            }
        }
        if (adet < 30) return null
        if ((maxY - minY) < 0.25 * h) return null
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val maske = FloatArray(bw * bh)
        for (y in 0 until bh) for (x in 0 until bw) {
            if (orta[(minY + y) * cw + minX + x] < esik) maske[y * bw + x] = 255f
        }
        val kucuk = yenidenBoyutla(maske, bw, bh, IMZA_W, IMZA_H)
        for (i in kucuk.indices) kucuk[i] = kucuk[i].roundToInt().coerceIn(0, 255) / 255f
        return Imza(kucuk, bw.toFloat() / bh)
    }

    fun rakamTani(imza: Imza?, sablon: List<Sablon>): Int? {
        if (imza == null) return null
        var sayi: Int? = null
        var uzaklik = 9.9f
        for (s in sablon) {
            var toplam = 0f
            for (i in s.v.indices) toplam += abs(imza.v[i] - s.v[i])
            val d = toplam / s.v.size + 0.6f * abs(imza.oran - s.oran)
            if (d < uzaklik) {
                uzaklik = d
                sayi = s.rakam
            }
        }
        if (uzaklik > 0.22f) {
            if (imza.oran < DAR_ORAN && sablon.none { it.rakam == 1 }) return 1
            return null
        }
        return sayi
    }

    /** Boş yuva, kart ya da belirsiz. Rakam tanınamazsa Dolu(renk, null) döner. */
    fun kartOku(f: Frame, cx: Double, cy: Double, sablon: List<Sablon>): Yuva {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val x0 = ((cx - 32) * sx).toInt().coerceIn(0, f.w - 1)
        val y0 = ((cy - 44) * sy).toInt().coerceIn(0, f.h - 1)
        val x1 = ((cx + 32) * sx).toInt().coerceIn(x0 + 1, f.w)
        val y1 = ((cy + 44) * sy).toInt().coerceIn(y0 + 1, f.h)
        val w = x1 - x0
        val h = y1 - y0
        val v = IntArray(w * h)
        val hist = IntArray(256)
        var canli = 0
        var vToplam = 0L
        val hsv = FloatArray(3)
        for (y in 0 until h) for (x in 0 until w) {
            rgbToHsv(f.px[(y0 + y) * f.w + x0 + x], hsv)
            val vi = hsv[2].roundToInt()
            v[y * w + x] = vi
            vToplam += vi
            if (hsv[1].roundToInt() > 110 && vi > 110) {
                canli++
                hist[hsv[0].roundToInt().coerceIn(0, 255)]++
            }
        }
        val oran = canli.toFloat() / (w * h)
        val vOrt = vToplam.toFloat() / (w * h)
        if (oran < 0.12f) return if (vOrt < 110f) Yuva.Bos else Yuva.Belirsiz
        if (oran < 0.35f) return Yuva.Belirsiz
        var say = 0
        var medyan = 0
        for (t in 0 until 256) {
            say += hist[t]
            if (say * 2 >= canli) {
                medyan = t
                break
            }
        }
        val renk = renkAdi(medyan.toFloat())
        val imza = rakamImzasi(v, w, h)
        return Yuva.Dolu(renk, rakamTani(imza, sablon))
    }

    fun bolgeHsv(f: Frame, x0r: Int, y0r: Int, x1r: Int, y1r: Int): Pair<Float, Float> {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val x0 = (x0r * sx).toInt().coerceIn(0, f.w - 1)
        val y0 = (y0r * sy).toInt().coerceIn(0, f.h - 1)
        val x1 = (x1r * sx).toInt().coerceIn(x0 + 1, f.w)
        val y1 = (y1r * sy).toInt().coerceIn(y0 + 1, f.h)
        var sT = 0.0
        var vT = 0.0
        val hsv = FloatArray(3)
        for (y in y0 until y1) for (x in x0 until x1) {
            rgbToHsv(f.px[y * f.w + x], hsv)
            sT += hsv[1].roundToInt()
            vT += hsv[2].roundToInt()
        }
        val n = ((x1 - x0) * (y1 - y0)).toDouble()
        return Pair((sT / n).toFloat(), (vT / n).toFloat())
    }

    /** Pencere başlık çubuğunun sol kenarı (referans ekranda, kayma yokken). */
    const val BASLIK_SOL = 707.4

    private fun basliktaMi(c: Int): Boolean {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        return r > 60 && r < 200 && g < 90 && b < 70 && r > g + 25 && g >= b - 10
    }

    /**
     * Oyun arayüzü telefonun çentik tarafına göre yatay kayabiliyor (ekranı çevirince ~26 birim).
     * Pencerenin kırmızımsı-kahve başlık çubuğunun sol kenarını bulup referanstan farkını verir.
     * Bulamazsa ya da makul değilse null.
     */
    fun pencereKaymasi(f: Frame): Double? = pencereKonumu(f)?.first

    /** Başlık çubuğu satırlarının referans ekranda dikey ortası (pencere yerinden oynamamışken). */
    const val BASLIK_Y = 173.0

    /**
     * Pencerenin referans konuma göre kayması (dx, dy). Başlık çubuğunu ekranın orta bölgesinin tamamında arar:
     * sol kenarı aynı x'te başlayan, yazıya kadar 150-240 birim süren kahve-kırmızı satırlar. Bulamazsa null.
     */
    fun pencereKonumu(f: Frame): Pair<Double, Double>? {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val xa = (300 * sx).toInt().coerceIn(0, f.w - 1)
        val xb = (1500 * sx).toInt().coerceIn(xa + 1, f.w)
        val y1 = (760 * sy).toInt().coerceIn(1, f.h)
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        for (y in 0 until y1) {
            var x = xa
            while (x < xb) {
                if (basliktaMi(f.px[y * f.w + x])) {
                    var j = x
                    while (j < xb && basliktaMi(f.px[y * f.w + j])) j++
                    val uzunluk = (j - x) / sx
                    if (uzunluk in 150.0..240.0) {
                        xs.add(x / sx)
                        ys.add(y / sy)
                    }
                    x = j
                } else {
                    x++
                }
            }
        }
        if (xs.size < 3) return null
        // Aday kümeler (aynı sol kenar, yakın satırlar), kalabalıktan aza. İlk doğrulanan başlık çubuğudur.
        val kullanildi = BooleanArray(xs.size)
        val sira = xs.indices.sortedByDescending { i -> xs.indices.count { abs(xs[it] - xs[i]) <= 2.0 && abs(ys[it] - ys[i]) <= 30.0 } }
        for (i in sira) {
            if (kullanildi[i]) continue
            val sec = xs.indices.filter { abs(xs[it] - xs[i]) <= 2.0 && abs(ys[it] - ys[i]) <= 30.0 }
            sec.forEach { kullanildi[it] = true }
            if (sec.size < 3) break
            val dx = sec.map { xs[it] }.average() - BASLIK_SOL
            val dy = sec.map { ys[it] }.average() - BASLIK_Y
            if (abs(dx) > 700.0 || abs(dy) > 560.0) continue
            if (baslikDogrula(f, dx, dy)) return Pair(dx, dy)
        }
        return null
    }

    /** Başlık çubuğunun yazıdan önceki ve sonraki iki parçası da kahve-kırmızı olmalı. */
    private fun baslikDogrula(f: Frame, dx: Double, dy: Double): Boolean {
        fun oran(x0: Double, x1: Double): Double {
            val sx = f.w / REF_W
            val sy = f.h / REF_H
            val xa = ((x0 + dx) * sx).toInt().coerceIn(0, f.w - 1)
            val xb = ((x1 + dx) * sx).toInt().coerceIn(xa + 1, f.w)
            val ya = ((BASLIK_Y - 8 + dy) * sy).toInt().coerceIn(0, f.h - 1)
            val yb = ((BASLIK_Y + 8 + dy) * sy).toInt().coerceIn(ya + 1, f.h)
            var n = 0
            var t = 0
            for (y in ya until yb) for (x in xa until xb) {
                t++
                if (basliktaMi(f.px[y * f.w + x])) n++
            }
            return n.toDouble() / t
        }
        return oran(715.0, 870.0) > 0.7 && oran(1105.0, 1235.0) > 0.7
    }

    /** Evet/Hayır penceresi: null (yok), "bitir" (turu bitir) ya da "at" (kartı at). dx: pencere kayması. */
    fun diyalogTuru(f: Frame, dx: Double = 0.0, dy: Double = 0.0): String? {
        val k = dx.roundToInt()
        val m = dy.roundToInt()
        val sOrta = bolgeHsv(f, 740 + k, 430 + m, 1260 + k, 500 + m).first
        val vEvet = bolgeHsv(f, 872 + k, 518 + m, 966 + k, 544 + m).second
        if (sOrta > 80f || vEvet < 65f) return null
        val sSol = bolgeHsv(f, 545 + k, 440 + m, 690 + k, 520 + m).first
        return if (sSol < 70f) "bitir" else "at"
    }

    fun kes(f: Frame, x0r: Int, y0r: Int, x1r: Int, y1r: Int): Frame {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val x0 = (x0r * sx).toInt().coerceIn(0, f.w - 1)
        val y0 = (y0r * sy).toInt().coerceIn(0, f.h - 1)
        val x1 = (x1r * sx).toInt().coerceIn(x0 + 1, f.w)
        val y1 = (y1r * sy).toInt().coerceIn(y0 + 1, f.h)
        val w = x1 - x0
        val h = y1 - y0
        val px = IntArray(w * h)
        for (y in 0 until h) System.arraycopy(f.px, (y0 + y) * f.w + x0, px, y * w, w)
        return Frame(w, h, px)
    }

    /** "rakam oran değer değer ..." satırlarını okur (kart rakamları 16x24, puan rakamları 10x16). */
    fun sablonlariOku(metin: String): List<Sablon> {
        val liste = ArrayList<Sablon>()
        for (satir in metin.lines()) {
            val p = satir.trim().split(" ")
            if (p.size < 4) continue
            val v = FloatArray(p.size - 2) { p[2 + it].toInt() / 255f }
            liste.add(Sablon(p[0].toInt(), v, p[1].toFloat()))
        }
        return liste
    }

    /** Puan sayısını okur: 1066,626 - 1204,648 (kutunun içi). Okunamazsa null. */
    fun puanOku(f: Frame, sablon: List<Sablon>, dx: Double = 0.0, dy: Double = 0.0): Int? {
        val k = dx.roundToInt()
        val m = dy.roundToInt()
        return sayiOku(f, 1066 + k, 626 + m, 1204 + k, 648 + m, sablon)
    }

    /** Koyu zemindeki açık renkli (Roboto) rakamları tek tek ayırıp şablonla eşleştirir. */
    fun sayiOku(f: Frame, x0r: Int, y0r: Int, x1r: Int, y1r: Int, sablon: List<Sablon>): Int? {
        val sx = f.w / REF_W
        val sy = f.h / REF_H
        val x0 = (x0r * sx).toInt().coerceIn(0, f.w - 1)
        val y0 = (y0r * sy).toInt().coerceIn(0, f.h - 1)
        val x1 = (x1r * sx).toInt().coerceIn(x0 + 1, f.w)
        val y1 = (y1r * sy).toInt().coerceIn(y0 + 1, f.h)
        val w = x1 - x0
        val h = y1 - y0
        val lum = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val c = f.px[(y0 + y) * f.w + x0 + x]
            lum[y * w + x] = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
        }
        val esik = 90
        val kolon = BooleanArray(w) { x -> (0 until h).any { lum[it * w + x] > esik } }
        val sonuc = StringBuilder()
        var x = 0
        while (x < w) {
            if (!kolon[x]) {
                x++
                continue
            }
            var b = x
            while (b < w && kolon[b]) b++
            var r0 = h
            var r1 = -1
            var mx = 1
            for (y in 0 until h) for (xx in x until b) {
                val l = lum[y * w + xx]
                if (l > esik) {
                    if (y < r0) r0 = y
                    if (y > r1) r1 = y
                }
                if (l > mx) mx = l
            }
            val gw = b - x
            val gh = r1 - r0 + 1
            x = b
            if (gh < 4 || gw < 2) continue
            val g = FloatArray(gw * gh) { i -> floor(lum[(r0 + i / gw) * w + (x - gw) + i % gw].toFloat() / mx * 255f) }
            val kucuk = yenidenBoyutla(g, gw, gh, SAYI_W, SAYI_H)
            for (i in kucuk.indices) kucuk[i] = kucuk[i].roundToInt().coerceIn(0, 255) / 255f
            val oran = gw.toFloat() / gh
            val en = FloatArray(10) { 9.9f }
            for (s in sablon) {
                if (s.v.size != kucuk.size) continue
                var t = 0f
                for (i in s.v.indices) t += abs(kucuk[i] - s.v[i])
                val d = t / s.v.size + 0.6f * abs(oran - s.oran)
                if (d < en[s.rakam]) en[s.rakam] = d
            }
            val sirali = en.indices.sortedBy { en[it] }
            val birinci = sirali[0]
            if (en[birinci] > 0.35f || en[sirali[1]] - en[birinci] < 0.02f) return null
            sonuc.append(birinci)
            if (sonuc.length > 4) return null
        }
        return if (sonuc.isEmpty()) null else sonuc.toString().toIntOrNull()
    }
}
