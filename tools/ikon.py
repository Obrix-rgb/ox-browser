#!/usr/bin/env python3
"""OX Browser simgeleri: koyu zemin + turuncu 'OX' yazısı."""
from PIL import Image, ImageDraw, ImageFont
import os, glob

KOK = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOYUTLAR = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
TURUNCU = (255, 106, 0, 255)
KOYU = (14, 15, 18, 255)

def yazi_bul(boyut):
    for y in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"):
        if os.path.exists(y):
            return ImageFont.truetype(y, int(boyut))
    return ImageFont.load_default()

def simge(boyut):
    b = boyut * 4
    im = Image.new("RGBA", (b, b), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    r = int(b * 0.22)
    d.rounded_rectangle([0, 0, b - 1, b - 1], radius=r, fill=KOYU)
    # turuncu halka (O harfi vurgusu)
    d.ellipse([b * 0.14, b * 0.30, b * 0.46, b * 0.70], outline=TURUNCU, width=int(b * 0.055))
    f = yazi_bul(b * 0.40)
    d.text((b * 0.50, b * 0.355), "X", font=f, fill=(255, 255, 255, 255))
    return im.resize((boyut, boyut), Image.LANCZOS)

for yogunluk, boyut in BOYUTLAR.items():
    simge(boyut).save(os.path.join(KOK, "app/res/mipmap-%s/ikon.png" % yogunluk))

# bildirim simgesi: beyaz O
def bildirim(boyut=96):
    b = boyut * 4
    im = Image.new("RGBA", (b, b), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse([b * 0.16, b * 0.16, b * 0.84, b * 0.84], outline=(255, 255, 255, 255), width=int(b * 0.12))
    return im.resize((boyut, boyut), Image.LANCZOS)
bildirim().save(os.path.join(KOK, "app/res/drawable/ikon_bildirim.png"))

# README için 512 px önizleme
simge(512).save(os.path.join(KOK, "simge.png"))
print("simgeler hazır")
