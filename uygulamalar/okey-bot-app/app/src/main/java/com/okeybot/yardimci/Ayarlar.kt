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
            degistir = sp.getBoolean("degistir", false),
            bitirBas = sp.getBoolean("bitir", true),
            agirlik = ag,
            hedefPuan = sp.getInt("hedef", 50).coerceIn(0, 100000),
        )
    }

    fun kaydet(ctx: Context, tur: Int, hiz: Float, degistir: Boolean, bitir: Boolean, ag: Map<String, Float>, hedef: Int) {
        val e = ctx.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit()
        e.putInt("tur", tur).putFloat("hiz", hiz).putBoolean("degistir", degistir).putBoolean("bitir", bitir).putInt("hedef", hedef)
        for ((k, v) in ag) e.putFloat("ag_$k", v)
        e.apply()
    }
}
