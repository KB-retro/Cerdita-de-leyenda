#!/usr/bin/env python3
"""Icono y fondos del APK a partir de TUS imágenes (no se versionan: el repositorio es público).

  tools/preparar_arte.py <carpeta> <res> [<assets>]

Busca en <carpeta> (recursivo):
  icono.* (o icon*; si no hay, la imagen cuadrada más grande) → en <res> mipmap-*/icono_juego*.png y
      mipmap-anydpi-v26/icono_juego.xml: icono adaptable (Android 8+: círculo, squircle, gota…), con capa
      monocroma para los iconos temáticos de Android 13, y el icono redondeado clásico para Android 7.
  fondo*.* → en <assets>/arte/: fondo_cuadrado.jpg (la más estrecha, p. ej. 4:3) y fondo_panoramico.jpg
      (la más ancha, p. ej. 16:9). El lanzador usa la que mejor encaja con la pantalla; sin ellas dibuja
      su escena en pixel art (Fondo.java).
"""
import os
import sys

from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter

EXT = (".png", ".jpg", ".jpeg", ".webp", ".bmp", ".gif")
DENSIDADES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}


def buscar(carpeta):
    imgs = []
    for raiz, _, archivos in os.walk(carpeta):
        for a in archivos:
            if a.lower().endswith(EXT) and not a.startswith("."):
                imgs.append(os.path.join(raiz, a))
    icono = None
    fondos = [p for p in imgs if os.path.basename(p).lower().startswith(("fondo", "wallpaper", "background"))]
    imgs = [p for p in imgs if p not in fondos]
    for p in imgs:
        if os.path.basename(p).lower().startswith(("icono", "icon")):
            if icono is None or not os.path.basename(icono).lower().startswith("icono_emblema"):
                icono = p
    resto = []
    for p in imgs:
        if p == icono:
            continue
        try:
            with Image.open(p) as im:
                resto.append((im.width / im.height, im.width * im.height, p))
        except OSError:
            pass
    if icono is None:
        cuadradas = [r for r in resto if 0.85 < r[0] < 1.18 and r[1] >= 256 * 256]
        if cuadradas:
            icono = max(cuadradas, key=lambda r: r[1])[2]
    return icono, fondos


def preparar_fondos(fondos, assets):
    """La imagen más estrecha → fondo_cuadrado, la más ancha → fondo_panoramico (como mucho 1920 de ancho)."""
    lista = []
    for p in fondos:
        try:
            im = Image.open(p).convert("RGB")
        except OSError:
            continue
        lista.append((im.width / im.height, im, p))
    if not lista:
        return
    lista.sort(key=lambda r: r[0])
    destino = os.path.join(assets, "arte")
    os.makedirs(destino, exist_ok=True)
    elegidos = {"fondo_cuadrado": lista[0]} if lista[0][0] < 1.55 else {}
    if lista[-1][0] >= 1.55 or not elegidos:
        elegidos["fondo_panoramico"] = lista[-1]
    for nombre, (prop, im, p) in elegidos.items():
        if im.width > 1920:
            im = im.resize((1920, round(im.height * 1920 / im.width)), Image.LANCZOS)
        im.save(os.path.join(destino, nombre + ".jpg"), quality=92, optimize=True)
        print("Fondo:", os.path.basename(p), "→", nombre + ".jpg", "(%dx%d)" % im.size)


def recortar_cuadro(im):
    """Quita el margen blanco y las esquinas redondeadas que traiga la imagen del icono."""
    im = im.convert("RGB")
    fondo_blanco = Image.new("RGB", im.size, (255, 255, 255))
    caja = ImageChops.difference(im, fondo_blanco).convert("L").point(lambda v: 255 if v > 24 else 0).getbbox()
    if caja:
        im = im.crop(caja)
    lado = min(im.size)
    x, y = (im.width - lado) // 2, (im.height - lado) // 2
    return im.crop((x, y, x + lado, y + lado))


def esquinas_rellenas(im):
    """Esquinas blancas (imagen redondeada) → la propia imagen ampliada y desenfocada."""
    lado = im.width
    mascara = Image.new("L", im.size, 0)
    gris = im.convert("RGB").convert("L")
    # blanco casi puro en las esquinas = fuera del dibujo
    px = gris.load()
    m = mascara.load()
    r = lado // 4
    for (cx, cy) in ((0, 0), (lado - r, 0), (0, lado - r), (lado - r, lado - r)):
        for y in range(cy, cy + r):
            for x in range(cx, cx + r):
                if px[x, y] > 232:
                    m[x, y] = 255
    mascara = mascara.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2))
    relleno = im.resize((int(lado * 1.3),) * 2, Image.LANCZOS).crop(
        (int(lado * 0.15), int(lado * 0.15), int(lado * 0.15) + lado, int(lado * 0.15) + lado)).filter(ImageFilter.GaussianBlur(lado / 60))
    return Image.composite(relleno, im, mascara)


MONO = """<?xml version="1.0" encoding="utf-8"?>
<!-- Silueta para los iconos temáticos de Android 13: espada con guarda alada -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFFFF"
        android:pathData="M54,24 L57,28 L56.5,30 L56,41 L58,42 L58,44 L66,40 L72,38 L69,43 L64,47 L58,49 L57,51 L57.5,53
            L58.5,55 L58.5,74 L54,82 L49.5,74 L49.5,55 L50.5,53 L51,51 L50,49 L44,47 L39,43 L36,38 L42,40 L50,44 L50,42 L52,41
            L51.5,30 L51,28 Z" />
</vector>
"""

MONO_TRIFUERZA = """<?xml version="1.0" encoding="utf-8"?>
<!-- Silueta para los iconos temáticos de Android 13: la Trifuerza -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFFFF"
        android:pathData="M54,32 L65,51 L43,51 Z M43,51 L54,70 L32,70 Z M65,51 L76,70 L54,70 Z" />
</vector>
"""

ADAPTABLE = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/icono_juego_fondo" />
    <foreground android:drawable="@drawable/icono_juego_frente" />
    <monochrome android:drawable="@drawable/icono_juego_mono" />
</adaptive-icon>
"""

FRENTE = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#00000000" />
</shape>
"""


def icono(origen, res):
    im = esquinas_rellenas(recortar_cuadro(Image.open(origen)))
    lado = im.width
    emblema = os.path.basename(origen).lower().startswith("icono_emblema")
    if emblema:
        # Emblema sobre fondo liso (icono_emblema.*): el dibujo ocupa el 64 % de la capa de 108 dp, para que
        # en redondo (72 dp visibles) quepan las alas y en cuadrado se vea entero; los bordes se funden con
        # el color del fondo, que llena el resto
        # el color del fondo: el de dentro del emblema (píxeles oscuros, sin el oro)
        px = im.convert("RGB").load()
        oscuros = [px[x, y] for x in range(lado // 6, lado * 5 // 6, 6) for y in range(lado // 6, lado * 5 // 6, 6)
                   if sum(px[x, y]) < 200 and px[x, y][2] >= px[x, y][0]]
        color = tuple(sorted(c[i] for c in oscuros)[len(oscuros) // 2] for i in range(3))
        total = int(lado / 0.64)
        capa = Image.new("RGB", (total, total), color)
        m = Image.new("L", (lado, lado), 0)
        f = lado // 16
        ImageDraw.Draw(m).rounded_rectangle((f, f, lado - 1 - f, lado - 1 - f), radius=f * 2, fill=255)
        capa.paste(im, ((total - lado) // 2, (total - lado) // 2), m.filter(ImageFilter.GaussianBlur(f / 2)))
    else:
        # Capa de fondo del icono adaptable (108 dp): el dibujo ocupa el 80 % y baja un poco (la espada está
        # arriba del centro), sobre una copia ampliada y desenfocada. Android recorta la forma (círculo,
        # squircle…) y siempre deja ver el 66 % central.
        total = int(lado / 0.80)
        capa = im.resize((total, total), Image.LANCZOS).filter(ImageFilter.GaussianBlur(total / 50))
        capa = ImageEnhance.Brightness(capa).enhance(0.8)
        capa.paste(im, ((total - lado) // 2, (total - lado) // 2 + total // 20))
    for nombre, f in DENSIDADES.items():
        d = os.path.join(res, "mipmap-" + nombre)
        os.makedirs(d, exist_ok=True)
        capa.resize((round(108 * f),) * 2, Image.LANCZOS).save(os.path.join(d, "icono_juego_fondo.png"), optimize=True)
        # icono clásico (Android 7): cuadrado redondeado con transparencia
        n = round(48 * f)
        base = capa.crop((total * 18 // 108, total * 18 // 108, total * 90 // 108, total * 90 // 108)) if emblema else im
        cl = base.resize((n, n), Image.LANCZOS).convert("RGBA")
        m = Image.new("L", (n * 4, n * 4), 0)
        ImageDraw.Draw(m).rounded_rectangle((0, 0, n * 4 - 1, n * 4 - 1), radius=n * 4 // 5, fill=255)
        cl.putalpha(m.resize((n, n), Image.LANCZOS))
        cl.save(os.path.join(d, "icono_juego.png"), optimize=True)
    os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
    with open(os.path.join(res, "mipmap-anydpi-v26", "icono_juego.xml"), "w") as f:
        f.write(ADAPTABLE)
    os.makedirs(os.path.join(res, "drawable"), exist_ok=True)
    with open(os.path.join(res, "drawable", "icono_juego_mono.xml"), "w") as f:
        f.write(MONO_TRIFUERZA if emblema else MONO)
    with open(os.path.join(res, "drawable", "icono_juego_frente.xml"), "w") as f:
        f.write(FRENTE)


def main():
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    carpeta, res = sys.argv[1:3]
    ico, fondos = buscar(carpeta)
    if len(sys.argv) == 4:
        if fondos:
            preparar_fondos(fondos, sys.argv[3])
        else:
            print("Sin fondos: el lanzador dibuja su escena en pixel art")
    if ico:
        icono(ico, res)
        print("Icono:", os.path.basename(ico), "→ icono adaptable")
    else:
        print("Sin imagen de icono: se usa el icono por defecto")


if __name__ == "__main__":
    main()
