package com.okeybot.yardimci

import kotlin.math.abs

data class Kart(val sayi: Int, val renk: String)

object Strateji {
    /**
     * Kombinasyon değerleri tahmindir. Bilinen tek şey: karışık renkli 3-4-5 = 30 puan, aynı renk daha yüksek.
     * Gerçek puanlara göre ana ekrandan değiştirilebilir.
     */
    val VARSAYILAN: Map<String, Double> = linkedMapOf(
        "renkli_seri" to 100.0,
        "renk" to 55.0,
        "ayni_sayi_uclu" to 45.0,
        "seri" to 30.0,
        "cift" to 10.0,
        "yok" to 2.0,
    )

    fun tip(k3: List<Kart>): String {
        val s = k3.map { it.sayi }.sorted()
        val ayniRenk = k3.map { it.renk }.toSet().size == 1
        val seri = s[1] == s[0] + 1 && s[2] == s[1] + 1
        return when {
            seri && ayniRenk -> "renkli_seri"
            s[0] == s[2] -> "ayni_sayi_uclu"
            ayniRenk -> "renk"
            seri -> "seri"
            s.toSet().size == 2 -> "cift"
            else -> "yok"
        }
    }

    /** Elde kalan iki kartın sonraki turda işe yarama ihtimali için küçük bir ek değer. */
    fun kalanBonusu(a: Kart, b: Kart): Double {
        var bonus = 0.0
        if (a.renk == b.renk) bonus += 6
        bonus += when (abs(a.sayi - b.sayi)) {
            0 -> 4
            1 -> 6
            2 -> 3
            else -> 0
        }
        return bonus
    }

    class Secim(val yuvalar: List<Int>, val tip: String, val deger: Double)

    fun enIyiUclu(kartlar: Map<Int, Kart>, ag: Map<String, Double>): Secim {
        val yuvalar = kartlar.keys.sorted()
        var en: Secim? = null
        for (i in 0 until yuvalar.size) for (j in i + 1 until yuvalar.size) for (k in j + 1 until yuvalar.size) {
            val uc = listOf(yuvalar[i], yuvalar[j], yuvalar[k])
            val t = tip(uc.map { kartlar.getValue(it) })
            var deger = ag[t] ?: VARSAYILAN.getValue(t)
            val kalan = yuvalar.filter { it !in uc }
            if (kalan.size == 2) deger += kalanBonusu(kartlar.getValue(kalan[0]), kartlar.getValue(kalan[1]))
            if (en == null || deger > en.deger) en = Secim(uc, t, deger)
        }
        val secilen = en!!
        return Secim(secilen.yuvalar.sortedBy { kartlar.getValue(it).sayi }, secilen.tip, secilen.deger)
    }

    /** Elde en az işe yarayan kartın yuvası. */
    fun degistirilecek(kartlar: Map<Int, Kart>): Int {
        fun potansiyel(a: Kart, b: Kart): Double {
            var p = 0.0
            if (a.renk == b.renk) p += 2
            p += when (abs(a.sayi - b.sayi)) {
                0 -> 2.0
                1 -> 3.0
                2 -> 1.5
                else -> 0.0
            }
            return p
        }
        return kartlar.keys.minByOrNull { i ->
            kartlar.keys.filter { it != i }.sumOf { j -> potansiyel(kartlar.getValue(i), kartlar.getValue(j)) }
        }!!
    }
}
