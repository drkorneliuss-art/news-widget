#!/usr/bin/env python3
"""Макет виджета «Новости ТГ» по реальным распарсенным постам (app/build/live_posts.json → docs/widget_preview.png).
Повторяет разметку widget_news_*.xml / widget_item_*.xml: шапка, список карточек (канал · время, заголовок, 2 строки текста)."""
import json, time, datetime, sys
from zoneinfo import ZoneInfo
from PIL import Image, ImageDraw, ImageFont

S = 3  # масштаб: 1dp = 3px (xxhdpi)
R = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
B = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
def f(path, sp): return ImageFont.truetype(path, int(sp * S))
Z = ZoneInfo("Asia/Dushanbe")
posts = json.load(open(sys.argv[1] if len(sys.argv) > 1 else "app/build/live_posts.json"))
now = time.time() * 1000
order = {}
for p in posts: order.setdefault(p["u"].lower(), len(order))
order = {"proofzzz": 0, "asupersharij": 1, **{k: v for k, v in order.items() if k not in ("proofzzz", "asupersharij")}}

TH = {
  "light": dict(bg=(245,247,250), item=(255,255,255), fg=(21,32,43), sub=(91,107,122), body=(61,74,87), btn=(225,234,247), ch=[(30,111,217),(217,72,15)]),
  "dark":  dict(bg=(20,26,33), item=(30,38,48), fg=(241,244,248), sub=(154,168,182), body=(196,205,214), btn=(38,52,70), ch=[(116,180,255),(255,169,77)]),
}

def rel(t):
    d = now - t
    if d < 60_000: return "только что"
    if d < 3_600_000: return f"{int(d // 60_000)} мин назад"
    dt = datetime.datetime.fromtimestamp(t / 1000, Z); today = datetime.datetime.fromtimestamp(now / 1000, Z).date()
    if dt.date() == today: return dt.strftime("%H:%M")
    if dt.date() == today - datetime.timedelta(days=1): return "вчера " + dt.strftime("%H:%M")
    return dt.strftime("%d.%m %H:%M")

def wrap(d, text, font, width, maxlines):
    words, lines, cur = text.replace("\n", " ").split(), [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if d.textlength(t, font=font) <= width: cur = t
        else:
            lines.append(cur); cur = w
            if len(lines) == maxlines: break
    if len(lines) < maxlines and cur: lines.append(cur)
    if len(lines) == maxlines and " ".join(lines) != " ".join(words):
        while d.textlength(lines[-1] + "…", font=font) > width: lines[-1] = lines[-1][:-1]
        lines[-1] = lines[-1].rstrip() + "…"
    return lines

def widget(theme, w_dp=330, h_dp=430):
    c = TH[theme]; W, H = w_dp * S, h_dp * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, W - 1, H - 1], 20 * S, fill=c["bg"] + (245,))
    pad = 8 * S
    d.text((pad + 6 * S, pad + 9 * S), "Новости ТГ", font=f(B, 15), fill=c["fg"])
    upd = "обновлено " + datetime.datetime.fromtimestamp(now / 1000, Z).strftime("%H:%M")
    fs = f(R, 11); bx = W - pad - 34 * S
    d.text((bx - 6 * S - d.textlength(upd, font=fs), pad + 12 * S), upd, font=fs, fill=c["sub"])
    d.ellipse([bx, pad, bx + 34 * S, pad + 34 * S], fill=c["btn"])
    d.text((bx + 17 * S, pad + 17 * S), "↻", font=f(B, 20), fill=c["fg"], anchor="mm")
    y = pad + 40 * S; iw = W - 2 * pad
    for p in posts:
        if y > H - pad - 20 * S: break
        tf, bf, mf = f(B, 14), f(R, 12), f(B, 11)
        tl = wrap(d, p["title"], tf, iw - 20 * S, 3)
        bl = wrap(d, p["body"], bf, iw - 20 * S, 2) if p["body"].strip() else []
        ih = 8 * S + 15 * S + 2 * S + len(tl) * 18 * S + (2 * S + len(bl) * 16 * S if bl else 0) + 8 * S
        bottom = min(y + ih, H - pad)
        d.rounded_rectangle([pad, y, pad + iw, bottom], 12 * S, fill=c["item"])
        cx = pad + 10 * S; cy = y + 8 * S
        col = c["ch"][order.get(p["u"].lower(), 0) % 2]
        d.text((cx, cy), p["ch"].replace("\ufe0f", ""), font=mf, fill=col)
        tm = rel(p["t"]); d.text((pad + iw - 10 * S - d.textlength(tm, font=f(R, 11)), cy), tm, font=f(R, 11), fill=c["sub"])
        cy += 17 * S
        for l in tl: d.text((cx, cy), l, font=tf, fill=c["fg"]); cy += 18 * S
        cy += 2 * S
        for l in bl: d.text((cx, cy), l, font=bf, fill=c["body"]); cy += 16 * S
        y += ih + 6 * S
    # обрезка списка по рамке (как ListView)
    mask = Image.new("L", (W, H), 0); ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, H - 1], 20 * S, fill=255)
    img.putalpha(Image.composite(img.getchannel("A"), Image.new("L", (W, H), 0), mask))
    return img

a, b = widget("light"), widget("dark")
gap = 24 * S
canvas = Image.new("RGB", (a.width + b.width + 3 * gap, a.height + 2 * gap + 30 * S), (64, 92, 128))
grad = ImageDraw.Draw(canvas)
for i in range(canvas.height):
    k = i / canvas.height; grad.line([(0, i), (canvas.width, i)], fill=(int(40 + 60 * k), int(70 + 40 * k), int(120 - 20 * k)))
canvas.paste(a, (gap, gap), a); canvas.paste(b, (2 * gap + a.width, gap), b)
cap = "Макет по реальным постам t.me/s/proofzzz и t.me/s/ASupersharij · светлая и тёмная тема"
grad.text((canvas.width // 2, canvas.height - 18 * S), cap, font=f(R, 12), fill=(235, 240, 248), anchor="mm")
canvas.save("docs/widget_preview.png")
print("docs/widget_preview.png", canvas.size)
