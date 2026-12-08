package com.okeybot.yardimci

import android.content.Context

object Ayarlar {
    private const val DOSYA = "ayar"

    fun yukle(ctx: Context): BotAyar {
        val sp = ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
        val ag = LinkedHashMap<String, Double>()
        for ((k, v) in Strateji.VARSAYILAN) ag[k] = sp.getFloat("ag_$k", v.toFloat()).toDouble()
        return BotAyar(
            tur = sp.getInt("tur", 3).coerceIn(1, 200),
            hiz = sp.getFloat("hiz", 1f).toDouble().coerceIn(0.5, 4.0),
            renkliSeriAvi = true, // seri avı hep açık (kutu kapalı kalıp boş üçlü koyuyordu)
            aviMinDeste = sp.getInt("avi_min", 5).coerceIn(0, 24),
            bitirBas = sp.getBoolean("bitir", true),
            agirlik = ag,
            hedefPuan = sp.getInt("hedef", 50).coerceIn(0, 100000),
        )
    }

    fun mod(ctx: Context): String = ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).getString("mod", "okey") ?: "okey"

    fun metinYukle(ctx: Context): MetinAyar {
        val sp = ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
        return MetinAyar(
            ad = (sp.getString("metin_ad", "Karanlık Metini") ?: "Karanlık Metini").trim().ifEmpty { "Karanlık Metini" },
            tasSuresiSn = sp.getInt("metin_sure", 90).coerceIn(10, 3600),
            saldiriTusu = sp.getBoolean("metin_saldiri", false),
            bekleSn = sp.getInt("metin_bekle", 120).coerceIn(10, 7200),
            hiz = sp.getFloat("hiz", 1f).toDouble().coerceIn(0.5, 4.0),
            enFazlaTas = sp.getInt("metin_en_fazla", 0).coerceIn(0, 100000),
        )
    }

    fun metinKaydet(ctx: Context, mod: String, ad: String, sure: Int, saldiri: Boolean, bekle: Int, enFazla: Int) {
        ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit()
            .putString("mod", mod).putString("metin_ad", ad).putInt("metin_sure", sure)
            .putBoolean("metin_saldiri", saldiri).putInt("metin_bekle", bekle).putInt("metin_en_fazla", enFazla).apply()
    }

    fun kaydet(ctx: Context, tur: Int, hiz: Float, avi: Boolean, aviMin: Int, bitir: Boolean, ag: Map<String, Float>, hedef: Int) {
        val e = ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit()
        e.putInt("tur", tur).putFloat("hiz", hiz).putBoolean("avi2", avi).putInt("avi_min", aviMin).putBoolean("bitir", bitir).putInt("hedef", hedef)
        for ((k, v) in ag) e.putFloat("ag_$k", v)
        e.apply()
    }
}
