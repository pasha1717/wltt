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
            else -> "yok"
        }
    }

    /** Elde kalan iki kartın sonraki turda işe yarama ihtimali için küçük bir ek değer. */
    fun kalanBonusu(a: Kart, b: Kart): Double {
        var bonus = 0.0
        if (a.renk == b.renk) bonus += 6
        bonus += when (abs(a.sayi - b.sayi)) {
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

    sealed class Karar {
        class Yerlestir(val secim: Secim) : Karar()
        class Degistir(val yuva: Int) : Karar()
    }

    val RENKLER = listOf("kirmizi", "sari", "mavi")

    /**
     * Elde kalan kartlarla aynı renk ardışık üçlüye (renkli seri) ne kadar yakınız.
     * Deste 24 kart: 1-8 rakamları x 3 renk, her kart bir tane. Görülmüş (atılmış ya da kullanılmış) bir kart
     * desteye geri dönmez; eksik kartlarından biri görülmüş bir pencere artık tamamlanamaz ("ölü").
     */
    fun seriPotansiyeli(el: Set<Kart>, goruldu: Set<Kart>): Double {
        var d = 0.0
        for (renk in RENKLER) for (n in 1..6) {
            val pencere = listOf(Kart(n, renk), Kart(n + 1, renk), Kart(n + 2, renk))
            if (pencere.any { it !in el && it in goruldu }) continue
            d += when (pencere.count { it in el }) {
                3 -> 1000.0
                2 -> 10.0
                1 -> 1.0
                else -> 0.0
            }
        }
        return d
    }

    /** Atılınca elde kalan kartların seri potansiyeli en yüksek kalan kartın yuvası. */
    fun atilacakKart(kartlar: Map<Int, Kart>, goruldu: Set<Kart>): Int {
        val el = kartlar.values.toSet()
        return kartlar.keys.sorted().maxByOrNull { y -> seriPotansiyeli(el - kartlar.getValue(y), goruldu) }!!
    }

    /** Elde kalan kartların ileride puanlı üçlü olma ihtimali: aynı renk, aynı rakam, yakın rakam çiftleri. */
    fun yakinlik(el: Collection<Kart>): Int {
        val l = el.toList()
        var p = 0
        for (i in l.indices) for (j in i + 1 until l.size) {
            val a = l[i]
            val b = l[j]
            if (a.renk == b.renk) p += 2
            if (a.sayi == b.sayi) p += 2
            if (abs(a.sayi - b.sayi) in 1..2) p += 2 - abs(a.sayi - b.sayi) + 1
        }
        return p
    }

    /** Atılınca kalan kartların birbirine en yakın olduğu kartın yuvası. */
    fun puansizdaAtilacak(kartlar: Map<Int, Kart>): Int =
        kartlar.keys.sorted().maxByOrNull { y -> yakinlik(kartlar.filterKeys { it != y }.values) }!!

    /**
     * Puan getiren bir üçlü (aynı renk, seri, aynı rakam) varsa en iyisini koy. Hiçbiri yoksa ve destede yeterince
     * kart varsa en gereksiz kartı at, yeni kart çek; boşa "yok" üçlüsü koyma. Deste azalınca eldeki en iyiyi koy.
     */
    fun karar(
        kartlar: Map<Int, Kart>,
        goruldu: Set<Kart>,
        desteKalan: Int,
        ag: Map<String, Double>,
        avAcik: Boolean,
        aviMinDeste: Int,
    ): Karar {
        val en = enIyiUclu(kartlar, ag)
        if (!avAcik || kartlar.size < 5 || en.tip != "yok" || desteKalan < aviMinDeste) return Karar.Yerlestir(en)
        return Karar.Degistir(puansizdaAtilacak(kartlar))
    }
}
