#!/usr/bin/env python3
"""Astra2 Okey Kart Oyunu yardımcısı.

Telefonun ekran görüntüsünü alır, eldeki 5 kartı (renk ve rakam) okur, en iyi
üç kartı seçip ekrana dokunur. Oyunun içine girmez; yalnızca ekranı okuyup
adb ile dokunur.

Kullanım:
  python okey_bot.py --dene ekran.png          # ekran görüntüsünü oku, dokunma
  python okey_bot.py --kuru                    # telefondan oku, dokunmadan ne yapacağını yaz
  python okey_bot.py                           # oyna: 3 tur, her turun sonunda Bitir + Evet
  python okey_bot.py --sablon-ekle ekran.png --kart 2 --rakam 9
"""
import argparse
import csv
import io
import itertools
import json
import os
import subprocess
import sys
import time
from collections import namedtuple

import numpy as np
from PIL import Image

KLASOR = os.path.dirname(os.path.abspath(__file__))
SABLON_KLASORU = os.path.join(KLASOR, "sablon")
KAYIT_KLASORU = os.path.join(KLASOR, "kayit")
REF_W, REF_H = 2000, 923  # koordinatlar bu boyuttaki ekran görüntüsüne göre; her çözünürlüğe ölçeklenir

AYAR = {
    "el_x": [783, 884, 985, 1086, 1187], "el_y": 300,
    "orta_x": [910, 985, 1058], "orta_y": 452,
    "deste": [800, 598], "bitir": [988, 796], "kart_at": [1160, 712],
    "evet": [919, 531], "hayir": [1055, 531],
    "pencere": [700, 215, 1280, 690],
    # Kombinasyon değerleri tahmindir: 3-4-5 karışık renk = 30 puan biliniyor, aynı renk daha yüksek.
    # kayit/ozet.png'deki gerçek puanlara bakıp buradan düzelt (ayar.json ile).
    "agirlik": {"renkli_seri": 100, "renk": 55, "ayni_sayi_uclu": 45, "seri": 30, "cift": 10, "yok": 2},
    "bekle_cek": 0.8, "bekle_dokun": 0.5, "bekle_hamle": 2.2,
    "en_fazla_hamle": 40, "tur": 3, "deste_boyutu": 24,
}
ayar_dosyasi = os.path.join(KLASOR, "ayar.json")
if os.path.exists(ayar_dosyasi):
    with open(ayar_dosyasi, encoding="utf-8") as f:
        AYAR.update(json.load(f))

Kart = namedtuple("Kart", "sayi renk")


class Durdur(Exception):
    pass


# ---------------------------------------------------------------- görüntü

def otsu(deger):
    hist, _ = np.histogram(deger, bins=256, range=(0, 256))
    toplam = deger.size
    en_iyi, esik = -1.0, 128
    s_toplam = float(np.dot(np.arange(256), hist))
    w0 = s0 = 0.0
    for t in range(256):
        w0 += hist[t]
        if w0 == 0:
            continue
        w1 = toplam - w0
        if w1 == 0:
            break
        s0 += t * hist[t]
        m0, m1 = s0 / w0, (s_toplam - s0) / w1
        varyans = w0 * w1 * (m0 - m1) ** 2
        if varyans > en_iyi:
            en_iyi, esik = varyans, t
    return esik


def renk_adi(ton):
    """PIL HSV tonu (0-255) -> renk adı."""
    if ton < 12 or ton > 235:
        return "kirmizi"
    if ton < 30:
        return "turuncu"
    if ton < 62:
        return "sari"
    if ton < 115:
        return "yesil"
    if ton < 178:
        return "mavi"
    return "mor"


def bolge_hsv(img, kutu):
    sx, sy = img.width / REF_W, img.height / REF_H
    k = img.crop((int(kutu[0] * sx), int(kutu[1] * sy), int(kutu[2] * sx), int(kutu[3] * sy))).convert("HSV")
    a = np.asarray(k).astype(np.float32)
    return float(a[..., 1].mean()), float(a[..., 2].mean())


def diyalog_turu(img):
    """Evet/Hayır penceresi açık mı? None, 'bitir' (turu bitir) ya da 'at' (kartı at)."""
    s_orta, _ = bolge_hsv(img, (740, 430, 1260, 500))
    _, v_evet = bolge_hsv(img, (872, 518, 966, 544))
    if s_orta > 80 or v_evet < 65:
        return None
    s_sol, _ = bolge_hsv(img, (545, 440, 690, 520))
    return "bitir" if s_sol < 70 else "at"


def kart_parcasi(img, cx, cy, yari_x=32, yari_y=44):
    sx, sy = img.width / REF_W, img.height / REF_H
    kutu = (int((cx - yari_x) * sx), int((cy - yari_y) * sy), int((cx + yari_x) * sx), int((cy + yari_y) * sy))
    return img.crop(kutu).convert("RGB")


def rakam_imzasi(parca):
    """Kartın ortasındaki koyu rakamı 16x24'lük bir imzaya çevirir. Bulamazsa None."""
    hsv = np.asarray(parca.convert("HSV")).astype(np.int16)
    v = hsv[..., 2]
    h, w = v.shape
    orta = v[int(0.18 * h):int(0.82 * h), int(0.2 * w):int(0.8 * w)]
    maske = orta < otsu(orta)
    yer = np.argwhere(maske)
    if len(yer) < 30:
        return None
    (y0, x0), (y1, x1) = yer.min(axis=0), yer.max(axis=0)
    if (y1 - y0) < 0.25 * h:
        return None
    kes = Image.fromarray((maske[y0:y1 + 1, x0:x1 + 1] * 255).astype(np.uint8)).resize((16, 24), Image.BILINEAR)
    return np.asarray(kes).astype(np.float32) / 255.0, (x1 - x0 + 1) / (y1 - y0 + 1)


def sablonlari_yukle():
    sablon = {}
    if os.path.isdir(SABLON_KLASORU):
        for ad in os.listdir(SABLON_KLASORU):
            if ad.endswith(".png") and ad.startswith("rakam_"):
                sayi = int(ad.split("_")[1].split(".")[0])
                im = np.asarray(Image.open(os.path.join(SABLON_KLASORU, ad)).convert("L")).astype(np.float32) / 255.0
                # genişlik/yükseklik oranı dosya adının sonunda: rakam_3_0.62.png
                oran = float(ad[:-4].split("_")[2]) if ad.count("_") >= 2 else 0.6
                sablon.setdefault(sayi, []).append((im, oran))
    return sablon


def sablon_kaydet(sayi, imza):
    os.makedirs(SABLON_KLASORU, exist_ok=True)
    im, oran = imza
    n = len([a for a in os.listdir(SABLON_KLASORU) if a.startswith(f"rakam_{sayi}_")])
    Image.fromarray((im * 255).astype(np.uint8)).save(os.path.join(SABLON_KLASORU, f"rakam_{sayi}_{oran:.2f}_{n}.png"))


def rakam_tani(imza, sablon):
    if imza is None or not sablon:
        return None, 9.9
    im, oran = imza
    en_iyi, uzaklik = None, 9.9
    for sayi, liste in sablon.items():
        for s_im, s_oran in liste:
            d = float(np.abs(im - s_im).mean()) + 0.6 * abs(oran - s_oran)
            if d < uzaklik:
                en_iyi, uzaklik = sayi, d
    if uzaklik > 0.22 and oran < 0.60 and 1 not in sablon:
        return 1, 0.0  # 1 şablonu yokken: tanınmayan dar rakam 1'dir (2-8'in hepsi 0.66'dan geniş)
    return en_iyi, uzaklik


def kart_oku(img, cx, cy, sablon):
    """None: boş yuva. dict: kart (sayi None ise rakam tanınamadı)."""
    parca = kart_parcasi(img, cx, cy)
    hsv = np.asarray(parca.convert("HSV")).astype(np.int16)
    h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]
    canli = (s > 110) & (v > 110)
    oran = float(canli.mean())
    if oran < 0.12:
        return None if v.mean() < 110 else {"renk": "?", "sayi": None, "parca": parca}
    if oran < 0.35:
        return {"renk": "?", "sayi": None, "parca": parca}
    renk = renk_adi(float(np.median(h[canli])))
    imza = rakam_imzasi(parca)
    sayi, uzaklik = rakam_tani(imza, sablon)
    if uzaklik > 0.22:
        sayi = None
    return {"renk": renk, "sayi": sayi, "parca": parca, "imza": imza}


def el_oku(img, sablon):
    return [kart_oku(img, x, AYAR["el_y"], sablon) for x in AYAR["el_x"]]


def el_yaz(el):
    parcalar = []
    for k in el:
        if k is None:
            parcalar.append(" - ")
        elif k["sayi"] is None or k["renk"] == "?":
            parcalar.append(" ? ")
        else:
            parcalar.append(f"{k['sayi']}{k['renk'][0]}")
    return " ".join(parcalar)


# ---------------------------------------------------------------- strateji

def uclu_tipi(k3):
    s = sorted(k.sayi for k in k3)
    ayni_renk = len({k.renk for k in k3}) == 1
    seri = s[1] == s[0] + 1 and s[2] == s[1] + 1
    if seri and ayni_renk:
        return "renkli_seri"
    if s[0] == s[2]:
        return "ayni_sayi_uclu"
    if ayni_renk:
        return "renk"
    if seri:
        return "seri"
    if len(set(s)) == 2:
        return "cift"
    return "yok"


def kalan_bonusu(kalan):
    """Elde kalan iki kartın sonraki turda işe yarama ihtimali için küçük bir ek değer."""
    a, b = kalan
    bonus = 0.0
    if a.renk == b.renk:
        bonus += 6
    fark = abs(a.sayi - b.sayi)
    bonus += {0: 4, 1: 6, 2: 3}.get(fark, 0)
    return bonus


def en_iyi_uclu(kartlar):
    """kartlar: {yuva: Kart}. (yuvalar sırası, tip, değer) döndürür."""
    en_iyi = None
    yuvalar = sorted(kartlar)
    for uc in itertools.combinations(yuvalar, 3):
        tip = uclu_tipi([kartlar[i] for i in uc])
        deger = AYAR["agirlik"][tip]
        kalan = [kartlar[i] for i in yuvalar if i not in uc]
        if len(kalan) == 2:
            deger += kalan_bonusu(kalan)
        if en_iyi is None or deger > en_iyi[2]:
            en_iyi = (uc, tip, deger)
    uc, tip, deger = en_iyi
    return sorted(uc, key=lambda i: kartlar[i].sayi), tip, deger


# ---------------------------------------------------------------- telefon

class Telefon:
    def __init__(self, cihaz=None, kuru=False):
        self.adb = ["adb"] + (["-s", cihaz] if cihaz else [])
        self.kuru = kuru
        self.boyut = None

    def ekran(self):
        sonuc = subprocess.run(self.adb + ["exec-out", "screencap", "-p"], capture_output=True, timeout=30)
        if sonuc.returncode != 0 or not sonuc.stdout:
            raise Durdur("Ekran alınamadı. adb bağlı mı? (adb devices)  " + sonuc.stderr.decode(errors="ignore")[:200])
        img = Image.open(io.BytesIO(sonuc.stdout)).convert("RGB")
        self.boyut = img.size
        return img

    def dokun(self, x, y):
        if self.boyut is None:
            self.ekran()
        px, py = int(x / REF_W * self.boyut[0]), int(y / REF_H * self.boyut[1])
        if self.kuru:
            print(f"   [kuru] dokun ({px},{py})")
            return
        subprocess.run(self.adb + ["shell", "input", "tap", str(px), str(py)], check=True, timeout=15)


def kararli_el(tel, sablon, deneme=6):
    """Animasyon bitip iki okuma aynı olana kadar bekler."""
    onceki = None
    for _ in range(deneme):
        img = tel.ekran()
        el = el_oku(img, sablon)
        imza = el_yaz(el)
        if imza == onceki:
            return img, el
        onceki = imza
        time.sleep(0.35)
    return img, el


def bilinmeyeni_kaydet(el, img, no):
    os.makedirs(KAYIT_KLASORU, exist_ok=True)
    for i, k in enumerate(el):
        if k is not None and (k["sayi"] is None or k["renk"] == "?"):
            yol = os.path.join(KAYIT_KLASORU, f"bilinmeyen_{no}_yuva{i + 1}.png")
            k["parca"].resize((k["parca"].width * 3, k["parca"].height * 3)).save(yol)
            print(f"   bilinmeyen kart kaydedildi: {yol}")
    yol = os.path.join("kayit", f"bilinmeyen_{no}_ekran.jpg")
    img.save(os.path.join(KLASOR, yol), quality=90)
    for i, k in enumerate(el):
        if k is not None and (k["sayi"] is None or k["renk"] == "?"):
            print(f"   öğretmek için: python okey_bot.py --sablon-ekle {yol} --kart {i + 1} --rakam <kartın rakamı>")


def pencere_kes(img):
    sx, sy = img.width / REF_W, img.height / REF_H
    x0, y0, x1, y1 = AYAR["pencere"]
    return img.crop((int(x0 * sx), int(y0 * sy), int(x1 * sx), int(y1 * sy)))


def ozet_olustur(kareler):
    if not kareler:
        return
    w, h = kareler[0].size
    w2, h2 = w // 2, h // 2
    sutun = 2
    satir = (len(kareler) + sutun - 1) // sutun
    sayfa = Image.new("RGB", (w2 * sutun, h2 * satir), "black")
    for i, k in enumerate(kareler):
        sayfa.paste(k.resize((w2, h2)), ((i % sutun) * w2, (i // sutun) * h2))
    yol = os.path.join(KAYIT_KLASORU, "ozet.png")
    sayfa.save(yol)
    print(f"Özet görüntü: {yol}")


def yuva_dokun(tel, yuva):
    tel.dokun(AYAR["el_x"][yuva], AYAR["el_y"])
    time.sleep(AYAR["bekle_dokun"])


def diyalog_bekle(tel, tur, deneme=6):
    for _ in range(deneme):
        time.sleep(0.5)
        img = tel.ekran()
        if diyalog_turu(img) == tur:
            return img
    return None


def kart_degistir(tel, yuva):
    """Kart At -> kart -> Evet. Beklediğim pencere çıkmazsa durur."""
    tel.dokun(*AYAR["kart_at"])
    time.sleep(0.5)
    yuva_dokun(tel, yuva)
    if diyalog_bekle(tel, "at") is None:
        raise Durdur("Kart At sonrası 'kartı at' penceresi çıkmadı. Sırayı farklı yapıyor olabilirsin; ekran kaydı gönder.")
    tel.dokun(*AYAR["evet"])
    time.sleep(AYAR["bekle_cek"])


def degistirilecek(kartlar):
    """Elde en az işe yarayan kartın yuvasını seçer."""
    def potansiyel(a, b):
        p = 0.0
        if a.renk == b.renk:
            p += 2
        p += {0: 2, 1: 3, 2: 1.5}.get(abs(a.sayi - b.sayi), 0)
        return p
    return min(kartlar, key=lambda i: sum(potansiyel(kartlar[i], kartlar[j]) for j in kartlar if j != i))


def tur_bitir(tel):
    tel.dokun(*AYAR["bitir"])
    img = diyalog_bekle(tel, "bitir")
    if img is None:
        raise Durdur("Bitir sonrası 'turu bitir' penceresi çıkmadı.")
    tel.dokun(*AYAR["evet"])
    time.sleep(2.0)
    os.makedirs(KAYIT_KLASORU, exist_ok=True)
    tel.ekran().save(os.path.join(KAYIT_KLASORU, "tur_sonu.jpg"), quality=75)


def tur_oyna(tel, sablon, yaz, kareler, degistir):
    deste_bitti = False
    cek_basarisiz = 0
    belirsiz = 0
    hamle = 0
    deste_kalan = AYAR["deste_boyutu"]
    while hamle < AYAR["en_fazla_hamle"]:
        img, el = kararli_el(tel, sablon)
        print("El:", el_yaz(el))
        if diyalog_turu(img):
            raise Durdur("Beklemediğim bir Evet/Hayır penceresi açık, dokunmadım.")
        if any(k is not None and (k["sayi"] is None or k["renk"] == "?") for k in el):
            belirsiz += 1
            if belirsiz >= 2:
                bilinmeyeni_kaydet(el, img, int(time.time()))
                raise Durdur("Tanımadığım bir kart var. Kaydedilen resmi gönder ya da --sablon-ekle ile öğret.")
            time.sleep(0.8)
            continue
        belirsiz = 0
        kartlar = {i: Kart(k["sayi"], k["renk"]) for i, k in enumerate(el) if k is not None}
        if not kartlar and deste_bitti:
            return hamle
        if len(kartlar) < len(el) and not deste_bitti:
            once = el_yaz(el)
            tel.dokun(*AYAR["deste"])
            time.sleep(AYAR["bekle_cek"])
            _, el2 = kararli_el(tel, sablon)
            if el_yaz(el2) == once:
                cek_basarisiz += 1
                if cek_basarisiz >= 2:
                    deste_bitti = True
                    print("   deste bitmiş görünüyor")
            else:
                cek_basarisiz = 0
                deste_kalan -= 1
            continue
        if len(kartlar) < 3:
            print("Elde 3'ten az kart var ve deste boş: tur bitti.")
            kareler.append(pencere_kes(tel.ekran()))
            return hamle
        yuvalar, tip, deger = en_iyi_uclu(kartlar)
        if degistir and len(kartlar) == 5 and deste_kalan >= 6 and tip in ("yok", "cift"):
            yuva = degistirilecek(kartlar)
            print(f"   {kartlar[yuva].sayi}{kartlar[yuva].renk[0]} kartı değiştiriliyor")
            kart_degistir(tel, yuva)
            continue
        ad = " + ".join(f"{kartlar[i].sayi}{kartlar[i].renk[0]}" for i in yuvalar)
        print(f"   seçilen: {ad}  ({tip}, değer {deger:.0f})")
        for i in yuvalar:
            yuva_dokun(tel, i)
        time.sleep(AYAR["bekle_hamle"])
        kareler.append(pencere_kes(tel.ekran()))
        yaz.writerow([time.strftime("%H:%M:%S"), el_yaz(el), ad, tip])
        hamle += 1
    return hamle


def oyna(tel, sablon, bitir_bas=True, degistir=False):
    os.makedirs(KAYIT_KLASORU, exist_ok=True)
    gunluk = os.path.join(KAYIT_KLASORU, "hamleler.csv")
    yeni = not os.path.exists(gunluk)
    kareler = []
    toplam = 0
    with open(gunluk, "a", newline="", encoding="utf-8") as dosya:
        yaz = csv.writer(dosya)
        if yeni:
            yaz.writerow(["zaman", "el", "secilen", "tip"])
        for tur in range(1, AYAR["tur"] + 1):
            print(f"=== Tur {tur}/{AYAR['tur']} ===")
            hamle = tur_oyna(tel, sablon, yaz, kareler, degistir)
            dosya.flush()
            toplam += hamle
            print(f"Tur {tur}: {hamle} hamle.")
            if not bitir_bas:
                break
            tur_bitir(tel)
            print("Tur bitirildi, kazanç alındı.")
    ozet_olustur(kareler)
    print(f"Toplam {toplam} hamle.")


def main():
    ap = argparse.ArgumentParser(description="Astra2 Okey Kart Oyunu yardımcısı")
    ap.add_argument("--dene", metavar="PNG", help="Bir ekran görüntüsünü oku, dokunma")
    ap.add_argument("--kuru", action="store_true", help="Telefondan oku, dokunmadan ne yapacağını yaz")
    ap.add_argument("--cihaz", help="adb cihaz adı (adb devices'taki)")
    ap.add_argument("--bitirme", action="store_true", help="Tur bitince Bitir'e basma, orada dur")
    ap.add_argument("--degistir", action="store_true", help="(deneysel) Kötü ellerde kart değiştir")
    ap.add_argument("--tur", type=int, help="Kaç tur oynansın (varsayılan 3)")
    ap.add_argument("--hamle", type=int, help="En fazla hamle sayısı")
    ap.add_argument("--sablon-ekle", metavar="PNG", help="Bir ekran görüntüsündeki karttan rakam şablonu ekle")
    ap.add_argument("--kart", type=int, help="--sablon-ekle için el yuvası (1-5)")
    ap.add_argument("--rakam", type=int, help="--sablon-ekle için kartın rakamı")
    a = ap.parse_args()
    if a.hamle:
        AYAR["en_fazla_hamle"] = a.hamle
    if a.tur:
        AYAR["tur"] = a.tur
    sablon = sablonlari_yukle()

    if a.sablon_ekle:
        img = Image.open(a.sablon_ekle).convert("RGB")
        parca = kart_parcasi(img, AYAR["el_x"][a.kart - 1], AYAR["el_y"])
        imza = rakam_imzasi(parca)
        if imza is None:
            sys.exit("Bu yuvada rakam bulunamadı.")
        sablon_kaydet(a.rakam, imza)
        print(f"Rakam {a.rakam} şablonu eklendi.")
        return

    if a.dene:
        img = Image.open(a.dene).convert("RGB")
        el = el_oku(img, sablon)
        print("Şablonlar:", sorted(sablon))
        print("Pencere:", diyalog_turu(img) or "yok")
        print("El:", el_yaz(el))
        kartlar = {i: Kart(k["sayi"], k["renk"]) for i, k in enumerate(el) if k is not None and k["sayi"] is not None}
        if len(kartlar) >= 3:
            yuvalar, tip, deger = en_iyi_uclu(kartlar)
            print("Seçilecek:", [f"{kartlar[i].sayi}{kartlar[i].renk}" for i in yuvalar], tip, deger)
        return

    tel = Telefon(a.cihaz, kuru=a.kuru)
    try:
        oyna(tel, sablon, bitir_bas=not a.bitirme, degistir=a.degistir)
    except Durdur as e:
        print("DURDU:", e)
        sys.exit(1)
    except KeyboardInterrupt:
        print("\nElle durduruldu.")


if __name__ == "__main__":
    main()
