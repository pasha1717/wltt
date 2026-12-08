# Okey kart oyunu yardımcısı

Astra2 "Okey Kart Oyunu" etkinliğini telefondan oynar. Ekran görüntüsünü alıp eldeki 5 kartı okur, en iyi üç kartı seçer ve dokunur. Oyunun içine girmez, yalnızca ekranı okuyup `adb` ile dokunur.

Oyun kuralları (senin anlattıklarına göre):
- Deste 24 kart: 1-8 rakamları, kırmızı, sarı ve mavi.
- Yeşil deste resmine dokununca boş yuvaya kart gelir.
- Üç karta tek tek dokununca ortaya geçer ve puan yazılır. 3-4-5 (karışık renk) 30 puan, aynı renk daha yüksek.
- Kart At: kartı siler, onay ister. Bot bunu yalnızca `--degistir` ile kullanır (deneysel).
- Bitir: "puanların ve kalan kartların sıfırlanır" onayıyla turu bitirip kazancı verir.

## Kurulum (bir kez, yalnızca telefonda)

1. Termux'u F-Droid'den kur (Play Store sürümü eski).
2. Termux'ta:
   ```bash
   pkg update && pkg install -y python python-numpy python-pillow android-tools git
   ```
3. Ayarlar > Geliştirici seçenekleri > **Kablosuz hata ayıklama**'yı aç (Wi-Fi'ye bağlı olmalısın). "Eşleştirme koduyla eşleştir"e bas, pencereyi kapatma. Termux'u bölünmüş ekranda yanına aç:
   ```bash
   adb pair IP:EŞLEŞTİRME_PORTU      # kodu gir
   adb connect IP:PORT               # Kablosuz hata ayıklama ana ekranındaki IP ve port
   adb devices                       # cihaz "device" görünmeli
   ```
4. Dosyaları indir:
   ```bash
   git clone -b ccr-7c4ca015-xrly2c --depth 1 https://github.com/pasha1717/wltt
   cd wltt/uygulamalar/okey-bot
   termux-wake-lock
   ```
   Pil ayarlarında Termux'u "kısıtlama yok" yap, yoksa arka planda kapanır.

## Kullanım

Oyunda Okey penceresini aç, sonra Termux'ta:

```bash
python okey_bot.py --kuru --tur 1   # ne okuduğunu ve nereye dokunacağını yazar, dokunmaz
python okey_bot.py                  # oyna: 3 tur, her turun sonunda Bitir + Evet
python okey_bot.py --tur 10         # daha çok tur
python okey_bot.py --bitirme        # tur bitince Bitir'e basmadan dur
```

Durdurmak için Termux'a dönüp Ctrl+C. Bot şu durumlarda kendi durur: tanımadığı kart, beklemediği Evet/Hayır penceresi, ekran alınamaması.

## Çıktılar (`kayit/`)

- `hamleler.csv`: her hamlede el, seçilen üçlü ve tipi.
- `ozet.png`: her hamleden sonra oyun penceresinin görüntüsü. Gerçek puanlar burada. Telefona kopyalamak için `termux-setup-storage` sonra `cp kayit/ozet.png ~/storage/downloads/`.

## Puan ağırlıklarını ayarlama

Bot kombinasyonları `okey_bot.py` içindeki `agirlik` değerleriyle sıralar. Bu değerler tahmindir: renkli seri 100, renk 55, aynı sayı 45, seri 30. `ozet.png`'deki gerçek puanlara göre `ayar.json` oluşturup düzelt:

```json
{"agirlik": {"renkli_seri": 120, "renk": 40, "ayni_sayi_uclu": 60, "seri": 30, "cift": 5, "yok": 0}}
```

## Tanımadığı kart

Şablonlar 1-8 için hazır. Yine de tanımadığı bir kart çıkarsa bot durur ve komutu yazar. Öğretmek için:

```bash
python okey_bot.py --sablon-ekle kayit/bilinmeyen_XXXX_ekran.jpg --kart 2 --rakam 1
```

## Dikkat

Oyunun kullanım koşulları otomatik oynamayı yasaklıyor olabilir. Kullanmak senin sorumluluğunda.
