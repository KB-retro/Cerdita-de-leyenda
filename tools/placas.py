# Placas anchas de JUGAR y Seguir con el marco de los iconos de @Cerebrosolido estirado a lo ancho.
from PIL import Image, ImageDraw, ImageFont
import numpy as np, sys
D = sys.argv[1] if len(sys.argv) > 1 else 'ic2'
OUT = sys.argv[2] if len(sys.argv) > 2 else D
src = np.asarray(Image.open(f'{D}/opciones.png').convert('RGBA')).astype(int)
x0, y0, x1, y1 = 35, 18, 221, 212          # dentro del marco (azul)
L, R = 56, 200
azul = (src[:, :, 2] > src[:, :, 0] + 60) & (src[:, :, 2] > 110)
rng = np.random.default_rng(5)
def placa(W):
    extra = W - 256; izq = extra // 2; der = extra - izq
    out = np.zeros((256, W, 4), int)
    out[:, :L] = src[:, :L]
    out[:, L + izq:L + izq + (R - L)] = src[:, L:R]
    out[:, W - (256 - R):] = src[:, R:]
    out[243:, :L] = 0; out[243:, W - (256 - R):] = 0   # puntas de las alas, que quedarían sueltas
    for xs, n in ((L, izq), (L + izq + (R - L), der)):
        out[:, xs:xs + n] = src[:, 58:59]            # el perfil del marco (arriba, dentro, abajo)
        out[243:, xs:xs + n] = 0                     # sin el trozo de ala de debajo
    # dentro: el azul de cada fila, con su grano, sin el engranaje
    for y in range(y0, y1):
        pool = [src[y, x, :3] for x in range(36, 56) if azul[y, x]] + [src[y, x, :3] for x in range(200, 220) if azul[y, x]]
        if len(pool) < 3:
            out[y, x0:W - (256 - x1)] = src[y, 58]
            continue
        pool = np.array(pool)
        for x in range(x0, W - (256 - x1)):
            out[y, x, :3] = pool[rng.integers(len(pool))]; out[y, x, 3] = 255
    return out
font = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf', 70)
for n, texto in (('jugar', 'Jugar'), ('seguir', 'Seguir')):
    W = 600
    img = Image.fromarray(placa(W).astype(np.uint8), 'RGBA')
    dib = Image.open(f'{D}/{n}.png').convert('RGBA').crop((x0, y0, x1, y1))
    h = y1 - y0
    dib = dib.resize((int(dib.width * h / dib.height), h), Image.LANCZOS)
    a = np.asarray(dib).copy(); H, Wd = a.shape[:2]; f = int(Wd * 0.08)
    m = np.ones((H, Wd))
    for i in range(f):
        t = (i + 0.5) / f; m[:, i] = np.minimum(m[:, i], t); m[:, Wd-1-i] = np.minimum(m[:, Wd-1-i], t)
        m[i, :] = np.minimum(m[i, :], t); m[H-1-i, :] = np.minimum(m[H-1-i, :], t)
    a[:, :, 3] = (a[:, :, 3] * m).astype(np.uint8)
    img.alpha_composite(Image.fromarray(a), (x0 + 4, y0))
    d = ImageDraw.Draw(img)
    cx = (x0 + 4 + Wd + (W - x0)) // 2
    d.text((cx, (y0 + y1) // 2), texto, font=font, fill=(0xFF, 0xE0, 0x70), anchor='mm', stroke_width=5, stroke_fill=(20, 10, 0))
    img.save(f'{OUT}/placa_{n}.png', optimize=True)
