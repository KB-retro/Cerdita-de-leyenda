# Placas anchas de JUGAR y SEGUIR: el marco del icono de ajustes estirado a lo ancho, con el dibujo y el nombre.
# Uso: python3 tools/placas.py tools/iconos android/app/src/main/res/drawable-nodpi (opciones/jugar/seguir/texto_*.png: recortes de la hoja de @Cerebrosolido)
from PIL import Image, ImageDraw, ImageFont
import numpy as np, sys
D = sys.argv[1] if len(sys.argv) > 1 else '.'
OUT = sys.argv[2] if len(sys.argv) > 2 else D
src = np.asarray(Image.open(f'{D}/opciones.png').convert('RGBA')).astype(int)
S = src.shape[1]
L, R = 64, S - 64                      # extremos con las esquinas del marco
C = int(sys.argv[3]) if len(sys.argv) > 3 else 66   # columna lisa del marco que se repite
x0, y0, x1, y1 = 20, 17, S - 20, 222   # dentro del marco
azul = (src[:, :, 2] > src[:, :, 0] + 50) & (src[:, :, 2] > 90)
rng = np.random.default_rng(5)
def lado(y, xs):
    c = [src[y, x, :3] for x in xs if azul[y, x]]
    return np.median(np.array(c), 0) if len(c) >= 3 else None
fila = {}
ant = (None, None)
for y in range(y0, y1):
    l = lado(y, range(x0, x0 + 16)); r = lado(y, range(x1 - 16, x1))
    if l is None: l = ant[0] if ant[0] is not None else r
    if r is None: r = ant[1] if ant[1] is not None else l
    ant = (l, r); fila[y] = (l, r)
buenos = [y for y in fila if fila[y][0] is not None]
for y in fila:
    if fila[y][0] is None: fila[y] = fila[min(buenos, key=lambda b: abs(b - y))]
def placa(W):
    extra = W - S; izq = extra // 2; der = extra - izq
    out = np.zeros((256, W, 4), int)
    out[:, :L] = src[:, :L]
    out[:, L + izq:L + izq + (R - L)] = src[:, L:R]
    out[:, W - (S - R):] = src[:, R:]
    for xs, n in ((L, izq), (L + izq + (R - L), der)):
        out[:, xs:xs + n] = src[:, C:C + 1]
    xa, xb = x0, W - (S - x1)                # todo el interior menos los adornos de las esquinas
    for y in range(y0, y1):
        l, r = fila[y]
        if l is None: continue
        for x in range(xa, xb):
            if y > 214 and abs(x - W / 2) < 22: continue   # la punta de la Trifuerza de abajo
            if (x - x0 < 40 or xb - x <= 40) and (y < 60 or y > 182): continue   # adornos de las esquinas
            t = (x - xa) / (xb - xa); c = (1 - t) * l + t * r
            c = c * (1 + 0.10 * np.sin(np.pi * t))         # algo más claro en medio, como el icono
            out[y, x, :3] = np.clip(c + rng.normal(0, 2.5, 3), 0, 255); out[y, x, 3] = 255
    # junta suave con las esquinas
    return out
font = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf', 66)
for n, texto in (('jugar', 'JUGAR'), ('seguir', 'SEGUIR')):
    W = 600
    img = Image.fromarray(placa(W).astype(np.uint8), 'RGBA')
    ic = np.asarray(Image.open(f'{D}/{n}.png').convert('RGBA')).astype(int)
    cx0, cx1, cy0, cy1 = 34, ic.shape[1] - 34, 30, 212
    a = ic[cy0:cy1, cx0:cx1].copy(); H, Wd = a.shape[:2]
    # fuera el fondo azul del icono: solo queda el dibujo
    fondo = np.array([np.median(ic[y, 22:34, :3], 0) for y in range(cy0, cy1)])[:, None, :]
    dist = np.sqrt(((a[:, :, :3] - fondo) ** 2).sum(2))
    al = np.clip((dist - 28) / 30, 0, 1)
    from PIL import ImageFilter
    al = np.asarray(Image.fromarray((al * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.GaussianBlur(1))).astype(float) / 255
    f = 8; m = np.ones((H, Wd))
    for i in range(f):
        t = (i + 0.5) / f; m[:, i] = np.minimum(m[:, i], t); m[:, Wd-1-i] = np.minimum(m[:, Wd-1-i], t)
        m[i, :] = np.minimum(m[i, :], t); m[H-1-i, :] = np.minimum(m[H-1-i, :], t)
    a[:, :, 3] = (255 * al * m).astype(int)
    img.alpha_composite(Image.fromarray(a.astype(np.uint8)), (cx0 + 2, cy0))
    # el nombre, con las letras doradas de la hoja de iconos, en una cartela hundida con filete de oro
    px0, px1 = cx0 + Wd + 6, W - x0 - 14
    py0, py1 = 58, 172
    cart = Image.new('RGBA', (W, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(cart)
    d.rounded_rectangle((px0 - 2, py0 - 2, px1 + 2, py1 + 2), 16, fill=(40, 20, 5, 255))           # borde oscuro
    d.rounded_rectangle((px0, py0, px1, py1), 14, fill=(214, 160, 64, 255))                        # filete de oro
    d.rounded_rectangle((px0 + 3, py0 + 3, px1 - 3, py1 - 3), 12, fill=(250, 214, 120, 255))       # brillo
    d.rounded_rectangle((px0 + 5, py0 + 5, px1 - 5, py1 - 5), 10, fill=(60, 32, 8, 255))
    d.rounded_rectangle((px0 + 7, py0 + 7, px1 - 7, py1 - 7), 9, fill=(14, 30, 72, 255))           # fondo hundido
    for k in range(10):                                                                            # sombra interior
        d.rounded_rectangle((px0 + 7, py0 + 7 + k, px1 - 7, py0 + 8 + k), 0, fill=(8, 16, 42, 160 - 16 * k))
    img.alpha_composite(cart)
    t = Image.open(f'{D}/texto_{n}.png').convert('RGBA')
    th = int((py1 - py0 - 14) * 0.72); t = t.resize((round(t.width * th / t.height), th), Image.LANCZOS)
    if t.width > px1 - px0 - 30:
        tw = px1 - px0 - 30; t = t.resize((tw, round(t.height * tw / t.width)), Image.LANCZOS)
    img.alpha_composite(t, ((px0 + px1 - t.width) // 2, (py0 + py1 - t.height) // 2 + 1))
    img.save(f'{OUT}/placa_{n}.png', optimize=True)
