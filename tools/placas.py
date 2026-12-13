# Placas de JUGAR y SEGUIR: el icono entero de la hoja y, saliendo de él, una barra (el marco del icono de ajustes
# estirado a lo ancho) con el nombre en las letras doradas de la hoja.
# Uso: python3 tools/placas.py tools/iconos android/app/src/main/res/drawable-nodpi (opciones/jugar/seguir/texto_*.png: recortes de la hoja de @Cerebrosolido)
from PIL import Image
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
for n in ('jugar', 'seguir'):
    ic = Image.open(f'{D}/{n}.png').convert('RGBA')
    bw, bh = 420, 170                       # la barra, algo más baja que el icono
    barra = Image.fromarray(placa(bw * 256 // bh).astype(np.uint8), 'RGBA').resize((bw, bh), Image.LANCZOS)
    img = Image.new('RGBA', (ic.width - 30 + bw, 256), (0, 0, 0, 0))
    img.alpha_composite(barra, (ic.width - 30, (256 - bh) // 2 - 6))
    img.alpha_composite(ic, (0, 0))
    t = Image.open(f'{D}/texto_{n}.png').convert('RGBA')
    h = min(72, t.height * (bw - 90) // t.width); t = t.resize((round(t.width * h / t.height), h), Image.LANCZOS)
    img.alpha_composite(t, (ic.width - 30 + (bw + 20 - t.width) // 2, (256 - t.height) // 2 - 8))
    img.save(f'{OUT}/placa_{n}.png', optimize=True)
