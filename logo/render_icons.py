"""Render PNG fallback ikon ExSAMP (Varian 1 - X Crossbar) dari geometri master.

Menggambar monogram EX identik dengan logo/exsamp_logo_v1.svg:
  - batang E vertikal di kiri, lengan atas & bawah
  - dua diagonal X bersilang di tengah (menjadi lengan tengah E)
Latar solid biru laut gelap #0B4A63, garis putih #FFFFFF.
"""
from PIL import Image, ImageDraw
import os

BG = (11, 74, 99, 255)      # #0B4A63
FG = (255, 255, 255, 255)   # #FFFFFF

RES = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")


def render(size, round_mask=False):
    img = Image.new("RGBA", (size, size), BG)
    d = ImageDraw.Draw(img)
    # Koordinat master 108 -> skala ke size. Konten master x:30-84, y:24-84.
    s = size / 108.0
    sw = max(1, int(round(11 * s)))          # stroke width
    x_left = 38 * s
    x_right = 74 * s
    y_top = 30 * s
    y_bot = 78 * s
    cap = sw // 2
    def line(a, b, c, dd):
        d.line([(a, b), (c, dd)], fill=FG, width=sw)
        # square cap: gambar kotak kecil di tiap ujung agar ujung rata
        for (px, py) in [(a, b), (c, dd)]:
            d.rectangle([px - cap, py - cap, px + cap, py + cap], fill=FG)
    # batang E
    line(x_left, y_top, x_left, y_bot)
    # lengan atas & bawah
    line(x_left, y_top, x_right, y_top)
    line(x_left, y_bot, x_right, y_bot)
    # diagonal X
    line(x_left, y_top, x_right, y_bot)
    line(x_right, y_top, x_left, y_bot)

    if round_mask:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(img, (0, 0), mask)
        return out
    return img


densities = {
    "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192,
}
for dpi, px in densities.items():
    folder = os.path.join(RES, f"mipmap-{dpi}")
    os.makedirs(folder, exist_ok=True)
    render(px, round_mask=False).save(os.path.join(folder, "ic_launcher.png"))
    render(px, round_mask=True).save(os.path.join(folder, "ic_launcher_round.png"))
    print(f"mipmap-{dpi}: {px}px ok")

# Master 512 untuk Play Store / splash
render(512, round_mask=False).save(os.path.join(os.path.dirname(__file__), "exsamp_logo_512.png"))
print("exsamp_logo_512.png ok")
