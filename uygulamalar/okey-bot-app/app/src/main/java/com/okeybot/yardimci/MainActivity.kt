package com.okeybot.yardimci

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val izinKodu = 1001
    private lateinit var izinYazisi: TextView
    private lateinit var turAlani: EditText
    private lateinit var hizAlani: EditText
    private lateinit var hedefAlani: EditText
    private lateinit var aviKutusu: CheckBox
    private lateinit var metinRadyo: RadioButton
    private lateinit var okeyRadyo: RadioButton
    private lateinit var metinAdAlani: EditText
    private lateinit var metinSureAlani: EditText
    private lateinit var metinBekleAlani: EditText
    private lateinit var metinEnFazlaAlani: EditText
    private lateinit var metinSaldiriKutusu: CheckBox
    private lateinit var aviMinAlani: EditText
    private lateinit var bitirKutusu: CheckBox
    private val agAlanlari = LinkedHashMap<String, EditText>()

    private val etiketler = linkedMapOf(
        "renkli_seri" to "Aynı renk ardışık üçlü",
        "renk" to "Aynı renk üçlü",
        "ayni_sayi_uclu" to "Aynı sayı üçlü",
        "seri" to "Ardışık üçlü (karışık renk)",
        "cift" to "Çift",
        "yok" to "Hiçbiri",
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun yazi(metin: String, boyut: Float, renk: Int, kalin: Boolean = false) = TextView(this).apply {
        text = metin
        textSize = boyut
        setTextColor(renk)
        if (kalin) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun dugme(metin: String, tikla: () -> Unit) = Button(this).apply {
        text = metin
        isAllCaps = false
        setOnClickListener { tikla() }
    }

    private fun sayiAlani(deger: String, ondalik: Boolean) = EditText(this).apply {
        setText(deger)
        setTextColor(Color.WHITE)
        inputType = InputType.TYPE_CLASS_NUMBER or if (ondalik) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
        minWidth = dp(70)
        gravity = Gravity.END
    }

    private fun satir(etiket: String, alan: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(context).apply {
            text = etiket
            setTextColor(Color.rgb(200, 210, 200))
            textSize = 14f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(alan)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ayar = Ayarlar.yukle(this)
        val soluk = Color.rgb(150, 165, 150)
        val kok = ScrollView(this).apply { setBackgroundColor(Color.rgb(14, 21, 17)) }
        val kolon = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(28), dp(18), dp(28))
        }
        kok.addView(kolon)

        kolon.addView(yazi("Okey Yardımcısı", 24f, Color.rgb(233, 185, 73), true))
        kolon.addView(yazi("Astra2 Okey Kart Oyunu'nu senin yerine oynar: ekranı okur, en iyi üç kartı seçer, dokunur, tur bitince Bitir'e basar.", 14f, soluk))

        izinYazisi = yazi("", 14f, Color.WHITE)
        kolon.addView(izinYazisi)

        kolon.addView(yazi("1. Erişilebilirlik", 16f, Color.WHITE, true))
        kolon.addView(yazi("Listeden Okey Yardımcısı'nı aç. Düğme gri ve 'Kısıtlanmış ayar' yazıyorsa: Ayarlar > Uygulamalar > Okey Yardımcısı > sağ üstteki ⋮ > Kısıtlanmış ayarlara izin ver. Sonra tekrar dene.", 13f, soluk))
        kolon.addView(dugme("Erişilebilirlik ayarlarını aç") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })

        kolon.addView(yazi("2. Üstte gösterme", 16f, Color.WHITE, true))
        kolon.addView(yazi("Oyunun üzerinde Başlat/Durdur düğmesi göstermek için.", 13f, soluk))
        kolon.addView(dugme("Üstte gösterme iznini ver") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })

        val metin = Ayarlar.metinYukle(this)
        kolon.addView(yazi("Ne yapsın?", 16f, Color.WHITE, true))
        val grup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        okeyRadyo = RadioButton(this).apply { text = "Okey kart oyununu oyna"; setTextColor(Color.WHITE); id = View.generateViewId() }
        metinRadyo = RadioButton(this).apply { text = "Seçtiğim isimdeki Metin taşlarını kes"; setTextColor(Color.WHITE); id = View.generateViewId() }
        grup.addView(okeyRadyo)
        grup.addView(metinRadyo)
        (if (Ayarlar.mod(this) == "metin") metinRadyo else okeyRadyo).isChecked = true
        kolon.addView(grup)

        kolon.addView(yazi("Metin kesme", 16f, Color.WHITE, true))
        kolon.addView(yazi("Ekrandaki isim yazılarından aranan ismi bulur, karaktere en yakın taşa dokunur, taşın yazısı kaybolunca sıradakine geçer.", 13f, soluk))
        metinAdAlani = EditText(this).apply {
            setText(metin.ad)
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            minWidth = dp(180)
            gravity = Gravity.END
        }
        kolon.addView(satir("Taşın adı (oyundaki gibi yaz)", metinAdAlani))
        metinSureAlani = sayiAlani(metin.tasSuresiSn.toString(), false)
        kolon.addView(satir("Bir taşa en çok kaç saniye vurulsun", metinSureAlani))
        metinBekleAlani = sayiAlani(metin.bekleSn.toString(), false)
        kolon.addView(satir("Taş görünmezse kaç saniye beklensin", metinBekleAlani))
        metinEnFazlaAlani = sayiAlani(metin.enFazlaTas.toString(), false)
        kolon.addView(satir("Kaç taş kesilsin (0: sınırsız)", metinEnFazlaAlani))
        metinSaldiriKutusu = CheckBox(this).apply {
            text = "Dokunduktan sonra saldırı tuşuna da bas (karakter kendiliğinden vurmuyorsa)"
            setTextColor(Color.WHITE)
            isChecked = metin.saldiriTusu
        }
        kolon.addView(metinSaldiriKutusu)

        kolon.addView(yazi("Okey ayarları", 16f, Color.WHITE, true))
        turAlani = sayiAlani(ayar.tur.toString(), false)
        kolon.addView(satir("Kaç tur oynansın", turAlani))
        hedefAlani = sayiAlani(ayar.hedefPuan.toString(), false)
        kolon.addView(satir("Hedef puan: bu puana ulaşınca turu bitir (0: sonuna kadar oyna)", hedefAlani))
        hizAlani = sayiAlani(trim(ayar.hiz), true)
        kolon.addView(satir("Bekleme çarpanı (oyun yetişemiyorsa 1,5 yap)", hizAlani))
        bitirKutusu = CheckBox(this).apply {
            text = "Tur bitince Bitir'e bas (kazancı al)"
            setTextColor(Color.WHITE)
            isChecked = ayar.bitirBas
        }
        kolon.addView(bitirKutusu)
        aviKutusu = CheckBox(this).apply {
            text = "Aynı renk seri avı: seri yoksa gereksiz kartı at (Kart At), yeni kart çek"
            setTextColor(Color.WHITE)
            isChecked = ayar.renkliSeriAvi
        }
        kolon.addView(aviKutusu)
        aviMinAlani = sayiAlani(ayar.aviMinDeste.toString(), false)
        kolon.addView(satir("Destede bu kadar kart kalınca avı bırak, eldeki en iyiyi koy", aviMinAlani))

        kolon.addView(yazi("Kombinasyon değerleri", 16f, Color.WHITE, true))
        kolon.addView(yazi("Bot en yüksek değerli üçlüyü seçer. Bunlar tahmindir. Galeri > OkeyYardimci klasöründeki özetten gerçek puanlara bakıp düzelt.", 13f, soluk))
        for ((k, ad) in etiketler) {
            val a = sayiAlani(trim(ayar.agirlik.getValue(k)), true)
            agAlanlari[k] = a
            kolon.addView(satir(ad, a))
        }

        kolon.addView(yazi("3. Başlat", 16f, Color.WHITE, true))
        kolon.addView(yazi("Ekran paylaşımı sorulunca 'Tüm ekran'ı seç. Sonra oyunu aç, Okey penceresini aç ve ekrandaki ▶ Başlat düğmesine bas.", 13f, soluk))
        kolon.addView(dugme("Ekran kaydını başlat") { baslat() })

        kolon.addView(yazi("Oyunun kullanım koşulları otomatik oynamayı yasaklıyor olabilir. Kullanmak senin sorumluluğunda.", 12f, soluk))
        setContentView(kok)
    }

    override fun onResume() {
        super.onResume()
        izinleriGoster()
    }

    private fun erisilebilirlikAcik(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.contains(packageName)
    }

    private fun izinleriGoster() {
        val e = erisilebilirlik()
        val u = Settings.canDrawOverlays(this)
        izinYazisi.text = "Erişilebilirlik: ${if (e) "açık ✓" else "kapalı"}\nÜstte gösterme: ${if (u) "izinli ✓" else "izinsiz"}"
        izinYazisi.setTextColor(if (e && u) Color.rgb(111, 207, 134) else Color.rgb(240, 113, 95))
    }

    private fun erisilebilirlik() = erisilebilirlikAcik()

    private fun trim(d: Double): String = if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString()

    private fun sayi(a: EditText, varsayilan: Float): Float = a.text.toString().replace(',', '.').toFloatOrNull() ?: varsayilan

    private fun baslat() {
        if (!erisilebilirlikAcik()) {
            Toast.makeText(this, "Önce erişilebilirliği aç.", Toast.LENGTH_LONG).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Önce üstte gösterme iznini ver.", Toast.LENGTH_LONG).show()
            return
        }
        val ag = LinkedHashMap<String, Float>()
        for ((k, a) in agAlanlari) ag[k] = sayi(a, Strateji.VARSAYILAN.getValue(k).toFloat())
        Ayarlar.kaydet(
            this,
            tur = sayi(turAlani, 3f).toInt().coerceIn(1, 200),
            hiz = sayi(hizAlani, 1f).coerceIn(0.5f, 4f),
            avi = aviKutusu.isChecked,
            aviMin = sayi(aviMinAlani, 5f).toInt().coerceIn(0, 24),
            bitir = bitirKutusu.isChecked,
            ag = ag,
            hedef = sayi(hedefAlani, 50f).toInt().coerceIn(0, 100000),
        )
        Ayarlar.metinKaydet(
            this,
            mod = if (metinRadyo.isChecked) "metin" else "okey",
            ad = metinAdAlani.text.toString().trim().ifEmpty { "Karanlık Metini" },
            sure = sayi(metinSureAlani, 90f).toInt().coerceIn(10, 3600),
            saldiri = metinSaldiriKutusu.isChecked,
            bekle = sayi(metinBekleAlani, 120f).toInt().coerceIn(10, 7200),
            enFazla = sayi(metinEnFazlaAlani, 0f).toInt().coerceIn(0, 100000),
        )
        val mpm = getSystemService(MediaProjectionManager::class.java)
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), izinKodu)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == izinKodu && resultCode == RESULT_OK && data != null) {
            startForegroundService(
                Intent(this, BotService::class.java)
                    .putExtra(BotService.EK_KOD, resultCode)
                    .putExtra(BotService.EK_VERI, data),
            )
            Toast.makeText(this, "Hazır. Oyunu aç ve ▶ Başlat'a bas.", Toast.LENGTH_LONG).show()
            moveTaskToBack(true)
        } else if (requestCode == izinKodu) {
            Toast.makeText(this, "Ekran kaydı izni verilmedi.", Toast.LENGTH_LONG).show()
        }
    }
}
