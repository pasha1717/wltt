package com.okeybot.yardimci

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * Ekran kaydı (MediaProjection) ve yüzen Başlat/Durdur düğmesi. Bot ayrı bir iş parçacığında çalışır.
 */
class BotService : Service() {
    companion object {
        const val EK_KOD = "kod"
        const val EK_VERI = "veri"
        private const val KANAL = "okey_bot"
    }

    private val ana = Handler(Looper.getMainLooper())
    private var yakalamaThread: HandlerThread? = null
    private var yakalamaHandler: Handler? = null
    private var projeksiyon: MediaProjection? = null
    private var sanalEkran: VirtualDisplay? = null
    private var okuyucu: ImageReader? = null
    private var boyut = Point(0, 0)
    private var dpi = 320

    @Volatile
    private var sonKare: Frame? = null

    @Volatile
    private var kareIstegi = false
    private val kilit = ReentrantLock()
    private val yeniKare = kilit.newCondition()

    @Volatile
    private var durdurIstendi = false

    @Volatile
    private var botCalisiyor = false

    private var kaplama: LinearLayout? = null
    private var durumYazisi: TextView? = null
    private var dugme: Button? = null
    private var sablon: List<Sablon> = emptyList()
    private var puanSablon: List<Sablon> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (projeksiyon != null) return START_NOT_STICKY
        val kod = intent?.getIntExtra(EK_KOD, 0) ?: 0
        val veri = intent?.getParcelableExtra<Intent>(EK_VERI)
        if (veri == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        bildirimle()
        sablon = assets.open("sablon.txt").bufferedReader().use { Vision.sablonlariOku(it.readText()) }
        puanSablon = assets.open("puan_sablon.txt").bufferedReader().use { Vision.sablonlariOku(it.readText()) }
        try {
            projeksiyon = getSystemService(MediaProjectionManager::class.java).getMediaProjection(kod, veri)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        yakalamaThread = HandlerThread("yakalama").also { it.start() }
        yakalamaHandler = Handler(yakalamaThread!!.looper)
        projeksiyon!!.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                ana.post { kapat() }
            }
        }, yakalamaHandler)
        ekraniHazirla()
        kaplamaEkle()
        return START_NOT_STICKY
    }

    private fun bildirimle() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAL, "Okey yardımcısı", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, KANAL)
            .setContentTitle("Okey yardımcısı hazır")
            .setContentText("Oyunda yüzen Başlat düğmesine bas")
            .setSmallIcon(R.drawable.ic_launcher)
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    // ------------------------------------------------------------ ekran görüntüsü

    @Suppress("DEPRECATION")
    private fun gercekBoyut(): Point {
        val d = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val m = DisplayMetrics()
        d.getRealMetrics(m)
        dpi = m.densityDpi
        return Point(m.widthPixels, m.heightPixels)
    }

    private fun yeniOkuyucu(p: Point): ImageReader {
        val oku = ImageReader.newInstance(p.x, p.y, PixelFormat.RGBA_8888, 2)
        oku.setOnImageAvailableListener({ r -> kareGeldi(r) }, yakalamaHandler)
        return oku
    }

    private fun ekraniHazirla() {
        val p = gercekBoyut()
        val oku = yeniOkuyucu(p)
        okuyucu = oku
        boyut = p
        sanalEkran = projeksiyon!!.createVirtualDisplay(
            "okey", p.x, p.y, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, oku.surface, null, yakalamaHandler,
        )
    }

    /** Servis dikey ekranda başlar, oyun yataydır: başlatırken boyutu güncelle. */
    private fun boyutuGuncelle() {
        val p = gercekBoyut()
        if (p.x == boyut.x && p.y == boyut.y) return
        val oku = yeniOkuyucu(p)
        val eski = okuyucu
        sanalEkran?.resize(p.x, p.y, dpi)
        sanalEkran?.surface = oku.surface
        okuyucu = oku
        boyut = p
        sonKare = null
        eski?.close()
    }

    private fun kareGeldi(r: ImageReader) {
        val img = try {
            r.acquireLatestImage()
        } catch (e: Exception) {
            null
        } ?: return
        try {
            if (kareIstegi) {
                val f = donustur(img)
                kilit.withLock {
                    sonKare = f
                    kareIstegi = false
                    yeniKare.signalAll()
                }
            }
        } finally {
            img.close()
        }
    }

    private fun donustur(img: Image): Frame {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        val satir = ByteArray(rs)
        val px = IntArray(w * h)
        for (y in 0 until h) {
            buf.position(y * rs)
            buf.get(satir, 0, minOf(rs, buf.remaining()))
            var o = 0
            val taban = y * w
            for (x in 0 until w) {
                val r = satir[o].toInt() and 0xFF
                val g = satir[o + 1].toInt() and 0xFF
                val b = satir[o + 2].toInt() and 0xFF
                px[taban + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                o += ps
            }
        }
        return Frame(w, h, px)
    }

    /** Bir sonraki ekran karesini bekler (en çok 1,2 sn). Ekran durağansa son kareyi verir. */
    private fun kareAl(): Frame {
        val t0 = System.currentTimeMillis()
        kilit.withLock {
            val onceki = sonKare
            kareIstegi = true
            while (sonKare === onceki && System.currentTimeMillis() - t0 < 1200) {
                yeniKare.await(250, TimeUnit.MILLISECONDS)
            }
            kareIstegi = false
        }
        return sonKare ?: throw Durdur("Ekran görüntüsü alınamadı. Ekran kaydı izni verildi mi?")
    }

    // ------------------------------------------------------------ yüzen düğme

    private fun kaplamaEkle() {
        val wm = getSystemService(WindowManager::class.java)
        val d = resources.displayMetrics.density
        val kutu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(215, 14, 21, 17))
            val p = (6 * d).toInt()
            setPadding(p, p, p, p)
        }
        val yazi = TextView(this).apply {
            text = "Hazır. Oyunda Okey penceresini aç."
            setTextColor(Color.WHITE)
            textSize = 11f
            maxWidth = (140 * d).toInt()
        }
        val dgm = Button(this).apply {
            text = "▶ Başlat"
            textSize = 12f
            setOnClickListener { baslatDurdur() }
        }
        val kpt = Button(this).apply {
            text = "Kapat"
            textSize = 11f
            setOnClickListener { kapat() }
        }
        kutu.addView(yazi)
        kutu.addView(dgm)
        kutu.addView(kpt)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Sol üst köşe: Okey penceresinden ve dokunulan yerlerden uzak.
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (88 * d).toInt()
        }
        wm.addView(kutu, lp)
        kaplama = kutu
        durumYazisi = yazi
        dugme = dgm
    }

    @Volatile private var sonDurum = ""

    private fun durum(metin: String) {
        if (!metin.startsWith("Durdur")) sonDurum = metin
        ana.post { durumYazisi?.text = metin }
    }

    private fun baslatDurdur() {
        if (botCalisiyor) {
            durdurIstendi = true
            durum("Durduruluyor... Son: $sonDurum")
        } else {
            botBaslat()
        }
    }

    private fun botBaslat() {
        val acc = BotAccessibilityService.instance
        if (acc == null) {
            durum("Erişilebilirlik hizmeti kapalı. Uygulamadan aç.")
            return
        }
        boyutuGuncelle()
        durdurIstendi = false
        botCalisiyor = true
        dugme?.text = "■ Durdur"
        if (Ayarlar.mod(this) == "metin") {
            metinBaslat(acc)
            return
        }
        val ayar = Ayarlar.yukle(this)
        thread(name = "okey-bot") {
            val bot = Bot(ServisCihaz(acc), ayar, sablon, puanSablon)
            try {
                val n = bot.oyna()
                durum("Bitti. $n hamle yapıldı.")
            } catch (e: Durdur) {
                durum(e.message ?: "Durdu")
            } catch (e: Exception) {
                durum("Hata: ${e.javaClass.simpleName} ${e.message}")
            } finally {
                try {
                    ozetKaydet(bot.kareler)
                } catch (e: Exception) {
                    durum("Özet kaydedilemedi: ${e.message}")
                }
                botCalisiyor = false
                ana.post { dugme?.text = "▶ Başlat" }
            }
        }
    }

    private fun metinBaslat(acc: BotAccessibilityService) {
        val ayar = Ayarlar.metinYukle(this)
        val yukseklik = boyut.y
        thread(name = "metin-bot") {
            try {
                val sab = MetinSablon.uret(this, ayar.ad, yukseklik)
                val bot = MetinBot(ServisCihaz(acc), ayar, sab)
                try {
                    val n = bot.calis()
                    durum("Bitti. $n taş kesildi.")
                } catch (e: Durdur) {
                    durum("${e.message} Kesilen: ${bot.kesilen}")
                }
            } catch (e: Exception) {
                durum("Hata: ${e.javaClass.simpleName} ${e.message}")
            } finally {
                botCalisiyor = false
                ana.post { dugme?.text = "▶ Başlat" }
            }
        }
    }

    private inner class ServisCihaz(val acc: BotAccessibilityService) : Cihaz {
        private fun kontrol() {
            if (durdurIstendi) throw Durdur("Durduruldu. Son: $sonDurum")
        }

        override fun ekran(): Frame {
            kontrol()
            return kareAl()
        }

        override fun dokun(refX: Double, refY: Double) {
            kontrol()
            val f = sonKare ?: throw Durdur("Ekran görüntüsü yok.")
            val ok = acc.dokun((refX / REF_W * f.w).toFloat(), (refY / REF_H * f.h).toFloat())
            if (!ok) throw Durdur("Dokunma gönderilemedi. Erişilebilirlik hizmeti açık mı?")
        }

        override fun bekle(ms: Long) {
            var kalan = ms
            while (kalan > 0) {
                kontrol()
                val s = minOf(100L, kalan)
                Thread.sleep(s)
                kalan -= s
            }
            kontrol()
        }

        override fun durum(metin: String) = this@BotService.durum(metin)

        override fun kaydet(kare: Frame, ad: String) {
            galeriyeKaydet(bitmapOlustur(kare), "okey_${ad}_${System.currentTimeMillis() / 1000}")
        }
    }

    // ------------------------------------------------------------ kayıt

    private fun bitmapOlustur(f: Frame): Bitmap = Bitmap.createBitmap(f.px, f.w, f.h, Bitmap.Config.ARGB_8888)

    private fun ozetKaydet(kareler: List<Frame>) {
        if (kareler.isEmpty()) return
        val w2 = kareler[0].w / 2
        val h2 = kareler[0].h / 2
        val sutun = 2
        val satir = (kareler.size + sutun - 1) / sutun
        val sayfa = Bitmap.createBitmap(w2 * sutun, h2 * satir, Bitmap.Config.ARGB_8888)
        val tuval = Canvas(sayfa)
        tuval.drawColor(Color.BLACK)
        kareler.forEachIndexed { i, k ->
            val kucuk = Bitmap.createScaledBitmap(bitmapOlustur(k), w2, h2, true)
            tuval.drawBitmap(kucuk, ((i % sutun) * w2).toFloat(), ((i / sutun) * h2).toFloat(), null)
        }
        galeriyeKaydet(sayfa, "okey_ozet_${System.currentTimeMillis() / 1000}")
    }

    private fun galeriyeKaydet(bmp: Bitmap, ad: String) {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$ad.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OkeyYardimci")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return
        contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------------------ kapatma

    private fun kapat() {
        durdurIstendi = true
        try {
            kaplama?.let { getSystemService(WindowManager::class.java).removeView(it) }
        } catch (e: Exception) {
        }
        kaplama = null
        try {
            sanalEkran?.release()
        } catch (e: Exception) {
        }
        sanalEkran = null
        okuyucu?.close()
        okuyucu = null
        try {
            projeksiyon?.stop()
        } catch (e: Exception) {
        }
        projeksiyon = null
        yakalamaThread?.quitSafely()
        yakalamaThread = null
        stopSelf()
    }

    override fun onDestroy() {
        if (projeksiyon != null || kaplama != null) kapat()
        super.onDestroy()
    }
}
