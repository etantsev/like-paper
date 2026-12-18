#!/usr/bin/env python3
"""Render synthetic before/after previews of the like-paper reading screen.

This is a reproducible illustration for README/audit, not a device screenshot:
it reproduces Grain.java's bilinear lattice noise and tint compositing over a
sample reading page.  Run from the repo root: python3 test/preview.py
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "docs")
W, H = 720, 1280

SERIF = "/usr/share/fonts/TTF/DejaVuSerifCondensed.ttf"
SANS = "/usr/share/fonts/TTF/DejaVuSans.ttf"


def font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except OSError:
        return ImageFont.load_default()


def wrap(draw, text, fnt, max_width):
    lines, cur = [], ""
    for word in text.split():
        cand = (cur + " " + word).strip()
        if draw.textlength(cand, font=fnt) <= max_width:
            cur = cand
        else:
            lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def grain_layer(width, height, grain, size, warmth, tint, color):
    """Mirror of src/Grain.java pixels()/blend() for the Classic preset."""
    ga = max(0, min(grain, 64))
    ta = (max(0, min(tint, 100)) * 110 + 50) // 100
    amount = max(0, min(warmth, 100))
    r0, g0, b0 = (color >> 16) & 255, (color >> 8) & 255, color & 255
    tr, tg, tb = 255, 0xD8, 0xA0
    tr = r0 + (tr - r0) * amount // 100
    tg = g0 + (tg - g0) * amount // 100
    tb = b0 + (tb - b0) * amount // 100
    lw, lh = width // size + 2, height // size + 2
    rnd = random.Random((0x9E3779B97F4A7C15 ^ (size * 0x10001)) & 0xFFFFFFFFFFFFFFFF)
    lattice = [rnd.randrange(256) for _ in range(lw * lh)]
    n_weight = ga * (255 - ta) // 255
    a = ta + n_weight
    out = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = out.load()
    for y in range(height):
        cy, fy = divmod(y, size)
        for x in range(width):
            cx, fx = divmod(x, size)
            v00 = lattice[cy * lw + cx]
            v10 = lattice[cy * lw + cx + 1]
            v01 = lattice[(cy + 1) * lw + cx]
            v11 = lattice[(cy + 1) * lw + cx + 1]
            top = v00 + (v10 - v00) * fx // size
            bottom = v01 + (v11 - v01) * fx // size
            n = top + (bottom - top) * fy // size
            if a:
                r = (tr * ta + n * n_weight) // a
                g = (tg * ta + n * n_weight) // a
                b = (tb * ta + n * n_weight) // a
                px[x, y] = (r, g, b, a)
    return out


def page(title, subtitle, body, fg="#203932", bg="#ffffff", accent="#185847"):
    img = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(img)
    f_title = font(SERIF, 44)
    f_sub = font(SANS, 22)
    f_body = font(SERIF, 30)
    f_small = font(SANS, 18)
    d.text((56, 72), title, font=f_title, fill=fg)
    d.text((56, 138), subtitle, font=f_sub, fill=accent)
    d.line((56, 184, W - 56, 184), fill=accent, width=2)
    y = 224
    for para in body:
        for line in wrap(d, para, f_body, W - 112):
            d.text((56, y), line, font=f_body, fill=fg)
            y += 48
        y += 26
    d.text((56, H - 70), "like-paper · предпросмотр (не снимок экрана)", font=f_small, fill=accent)
    return img


def composite(base, overlay):
    out = base.convert("RGBA")
    out.alpha_composite(overlay)
    return out.convert("RGB")


def main():
    os.makedirs(OUT, exist_ok=True)
    title = "Тихая страница"
    subtitle = "Профиль «Классика» · 24 / размер 1 · настройки по умолчанию"
    body = [
        "Утро начинается с листа. Свет ложится на бумагу ровно, без резких "
        "бликов, и текст перестаёт быть просто пикселями на стекле.",
        "like-paper накладывает процедурное зерно и тёплый оттенок поверх "
        "любого приложения. Сдвиньте ползунок интенсивности — шум станет "
        "заметнее или почти исчезнет, а чтение останется комфортным.",
        "В профилях можно менять размер зерна, теплоту, насыщенность "
        "оттенка и его цвет. Таймер вернёт настройки через 5–60 минут, "
        "а автоматизация выберет профиль для каждого приложения.",
    ]
    before = page(title, "До: белый фон без наложения", body, fg="#111111", accent="#444444")
    # Classic preset: grain=24, size=1, warmth=0, tint=0, tint color #FFF8E9
    base = page(title, "После: профиль «Классика», зерно 24", body, fg="#111111", accent="#444444")
    overlay = grain_layer(W, H, 24, 1, 0, 0, 0xFFF8E9)
    after = composite(base, overlay)
    before.save(os.path.join(OUT, "preview-before.png"))
    after.save(os.path.join(OUT, "preview-after.png"))
    gap = 40
    sheet = Image.new("RGB", (W * 2 + gap, H), "#111111")
    sheet.paste(before, (0, 0))
    sheet.paste(after, (W + gap, 0))
    sheet.save(os.path.join(OUT, "preview-comparison.png"))
    print("wrote", OUT)


if __name__ == "__main__":
    main()
