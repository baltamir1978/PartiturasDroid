#!/usr/bin/env python3
"""docs/icono.png (512 px, para el README) a partir del icono vectorial de la app.

Repite a mano las formas de app/src/main/res/drawable/ic_launcher_*.xml (pentagrama y corchea en
color papel sobre burdeos): si se cambia el icono, cambiar también esto. Necesita Pillow.
"""
from pathlib import Path
from PIL import Image, ImageDraw

S = 512
K = S / 108 * 4          # se dibuja a 4x y se reduce, para que los bordes salgan suaves
W = int(S * 4)
BURDEOS, PAPEL = (0x7A, 0x2E, 0x3B), (0xF8, 0xF5, 0xEE)

def p(x, y): return (x * K, y * K)

img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([0, 0, W - 1, W - 1], radius=W * 0.22, fill=BURDEOS)
lines = Image.new("RGBA", (W, W), (0, 0, 0, 0))
dl = ImageDraw.Draw(lines)
for y in (40, 47, 54, 61, 68):
    dl.rectangle([*p(24, y), *p(84, y + 1.6)], fill=PAPEL + (140,))
img = Image.alpha_composite(img, lines)
d = ImageDraw.Draw(img)
# La cabeza: una elipse de 18 x 12.8 centrada en (48, 72), girada -22 grados.
head = Image.new("RGBA", (W, W), (0, 0, 0, 0))
ImageDraw.Draw(head).ellipse([*p(39, 65.6), *p(57, 78.4)], fill=PAPEL)
head = head.rotate(22, center=p(48, 72), resample=Image.BICUBIC)
img = Image.alpha_composite(img, head)
d = ImageDraw.Draw(img)
d.rectangle([*p(54.6, 30), *p(58, 71)], fill=PAPEL)
# El corchete, aproximado con un polígono de la curva del vector.
flag = [(58, 30), (60, 35), (64, 39), (69, 43), (72.5, 48), (73.5, 52), (71.5, 57), (72, 52), (70, 48.5), (66.5, 45.5), (62, 43), (58, 41)]
d.polygon([p(x, y) for x, y in flag], fill=PAPEL)
out = Path(__file__).resolve().parent.parent / "docs" / "icono.png"
img.resize((S, S), Image.LANCZOS).save(out)
print(out)
