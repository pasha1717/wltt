# Okey Yardımcısı (Android uygulaması): Okey botu ve Metin kesici

Astra2 "Okey Kart Oyunu" etkinliğini telefondan oynar. Bilgisayar, Termux ya da adb gerekmez.

- **Okuma:** Ekran kaydı izniyle ekran görüntüsü alır, eldeki 5 kartın rengini ve rakamını okur.
- **Dokunma:** Erişilebilirlik hizmetiyle ekrana dokunur (üç kartı sırayla, yeşil desteyi, Bitir ve Evet).
- **Akış:** Desteden çeker, en değerli üçlüyü ortaya koyar, deste bitince Bitir'e basıp Evet'ler ve yeni tura geçer.

`okey-yardimcisi.apk` hazır dosyadır (debug imzalı). Yüklerken "bilinmeyen kaynak" iznini ver.

## Metin kesme modu

Ana ekranda "Seçtiğim isimdeki Metin taşlarını kes"i seç ve taşın adını oyundaki gibi yaz (örneğin `Karanlık Metini`).

1. Bot ekranda isim yazılarını arar. Oyun isimleri Roboto yazı tipiyle çiziyor; bot aranan ismi aynı yazı tipiyle çizip ekrandaki beyaz yazılarla karşılaştırır. Başka isimli taşlar (örneğin Ochao Metini) eşleşmez.
2. Karaktere en yakın taşın yazısının biraz altına dokunur. Üstte hedef paneli (isim ve can çubuğu) çıkarsa taş hedeflenmiştir; çıkmazsa başka bir noktaya dener, üç denemede de çıkmazsa o taşı 30 saniye atlar.
3. Hedef paneli kaybolunca (iki taramada üst üste) taşı kesilmiş sayar. Panel hiç görünmüyorsa yazı takibine geçer: etiketlerin hepsinin birlikte kaymasını hesaplayıp izlediği taşın yazısı kaybolunca kesildi sayar.
4. Sıradaki en yakın taşa geçer. Taş görünmezse ayarlanan süre kadar bekler (taşlar yeniden doğsun), sonra durur.

Arayüz düğmelerinin, joystick'in, minimap'in ve hedef panelinin üstüne dokunmaz; ama düğmelerin yanında kalan taşlara dokunur.

Ayarlar: bir taşa en çok kaç saniye vurulsun (varsayılan 90), taş görünmezse kaç saniye beklensin (120), kaç taş kesilsin (0: sınırsız), dokunduktan sonra saldırı tuşuna da bas (karakter kendiliğinden vurmuyorsa aç).

Bot durunca ya da taş bulamayınca ekran görüntüsünü Galeri > OkeyYardimci'a `okey_metin_yok_*.png` olarak kaydeder.

Roboto yazı tipi (`Roboto-Regular.ttf`) Apache 2.0 lisanslıdır.

## Kurulum

1. APK'yı yükle ve aç.
2. **Erişilebilirlik ayarlarını aç** düğmesiyle Okey Yardımcısı'nı aç. Düğme gri ve "Kısıtlanmış ayar" yazıyorsa: Ayarlar > Uygulamalar > Okey Yardımcısı > sağ üstteki ⋮ > Kısıtlanmış ayarlara izin ver, sonra tekrar dene.
3. **Üstte gösterme iznini ver.**
4. **Ekran kaydını başlat**'a bas. Paylaşım sorulunca **Tüm ekran**'ı seç (tek uygulama seçersen oyun görünmez).
5. Oyunu aç, Okey penceresini aç. Sol üstteki **▶ Başlat** düğmesine bas. **■ Durdur** ile durdurursun, **Kapat** ile servisi kapatırsın.

## Pencere konumu

Oyun arayüzü telefonun çentik tarafına göre yatay kayabiliyor (telefonu ters yatay çevirince pencere ~26 birim kayar). Bot her ekran görüntüsünde pencerenin başlık çubuğunu bulup konumu ayarlar. Başlık çubuğu bulunamazsa "Okey penceresi bulunamadı" der ve durur.

## Ayarlar

- **Hedef puan (varsayılan 50):** Puan bu değere ulaşınca bot turu bitirir (Bitir, Evet) ve yeni tura geçer. 0 yazarsan deste bitene kadar oynar. Puan her hamleden sonra ekrandan okunur; okunamazsa durum yazısında "Puan okunamadı" görünür ve oyun deste bitene kadar sürer.
- Kaç tur oynansın, bekleme çarpanı (oyun yetişemiyorsa 1,5 yap), tur bitince Bitir'e bas.
- Kombinasyon değerleri: bot en yüksek değerli üçlüyü seçer. Bu değerler tahmindir (karışık renkli 3-4-5 = 30 puan, aynı renk daha yüksek biliniyor). Çalıştıktan sonra Galeri > OkeyYardimci klasöründe `okey_ozet_*.png` oluşur, her hamleden sonraki oyun penceresi görünür. Gerçek puanlara göre düzelt.
- **Aynı renk seri avı (varsayılan açık):** Elde aynı renk ardışık üçlü (örneğin mavi 3-4-5) varsa hemen koyar. Yoksa gereksiz kartı atar (Kart At, kart, Evet), yeşil desteden yeni kart çeker ve seriye yaklaşır. Deste 24 kart (1-8 rakamları, 3 renk, her kart bir tane) olduğu için hangi kartların destede kaldığını bilir ve artık tamamlanamayacak serilerin peşinden gitmez. Destedeki kart sayısını ekrandaki "X 19" kutusundan okur; sayı artarsa yeni oyun başladığını anlayıp kart takibini sıfırlar (oyunun Auto Restart'ı kendiliğinden yeni oyun başlattığında önceki oyunun görülen kartları avı kapatmasın diye). Desteden art arda çekilemezse ve sayaç 0 değilse durur. Destede belirlenen sayıdan az kart kalınca (varsayılan 5) avı bırakıp eldeki en iyi üçlüyü koyar. Simülasyonda 19 kartlık destede ortalama yaklaşık 6 kart atarak bir renkli seri yakalıyor. Kart At sırası "Kart At, kart, Evet" olarak varsayıldı; beklenen pencere çıkmazsa ya da kart gitmezse bot durur.

## Bot ne zaman durur

Tanımadığı kart, beklenmedik Evet/Hayır penceresi, dokunma ya da ekran alınamaması. Durum yazısı düğmenin üstündedir. Tanımadığı kart olunca ekran görüntüsünü Galeri > OkeyYardimci'a kaydeder.

## Derleme

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ANDROID_HOME=$HOME/android-sdk
./gradlew testDebugUnitTest assembleDebug   # APK: app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` içinde `sdk.dir` olmalı. Puan rakamlarının şablonları `araclar/puan_sablon_uret.py` ile Roboto yazı tipinden üretilir (oyun arayüzü Roboto kullanıyor). Testler gerçek ekran görüntüleriyle kart okumayı, pencere tanımayı ve sahte bir telefonla iki turluk tam akışı dener.

## Dikkat

Oyunun kullanım koşulları otomatik oynamayı yasaklıyor olabilir. Kullanmak senin sorumluluğunda.

## PC sürümü (Windows / Mac / Linux)

Telefondakiyle aynı okuma ve karar kodu. Ekranı okur, fareyle tıklar. Java 17+ gerekir.

1. `okey-yardimcisi-pc.jar` ve `baslat-pc.bat` dosyalarını aynı klasöre koy, `baslat-pc.bat`'a çift tıkla.
2. Oyunu aç, Okey penceresini getir. Önce **Eli oku (test)** düğmesine bas: pencere kayması, el, puan ve deste doğru okunuyorsa hazırdır. Görüntü `kayitlar` klasörüne kaydedilir.
3. **Başlat**. 5 sn sonra başlar. Acil durdurma: fareyi ekranın sol üst köşesine götür.

Oyun tam ekran değilse "Oyun bölgesi" kutusuna `x,y,genişlik,yükseklik` yaz. Düzen yüksekliğe göre ölçeklenir ve yatayda ortalanır. Derleme: `./gradlew :pc:jar`.
