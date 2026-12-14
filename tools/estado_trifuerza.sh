#!/bin/sh
# Estado de prueba justo antes de la sala de la Trifuerza (para el fallo gráfico de esa sala).
# Uso: sh tools/estado_trifuerza.sh <zelda3_assets.dat> <salida.zip>
# Compila Zelda3 HD para Linux con -DCERDITA_REPLAY_TOOL (main.c, parche), reproduce sin ventana la
# grabación de referencia «Chapter 13 - After Ganon's Tower» (saves/ref) y se queda con el estado
# guardado ~10-15 s antes de que empiece la sala (módulo 0x19). Lo deja como estado normal (sin la
# grabación) en saves/save17.sav dentro del ZIP: Backup → Restaurar copia y luego Guardados → ranura 18.
# Necesita libsdl2-dev. No versionar el resultado (sale de la ROM).
set -eu
ASSETS=$(realpath "$1")
OUT=$(realpath -m "$2")
cd "$(dirname "$0")/.."
[ -f third_party/zelda3/src/main.c ] || sh tools/fetch_deps.sh
B=work/trifuerza
rm -rf "$B"
mkdir -p "$B"
(cd third_party/zelda3 && tar --exclude=.git -cf - .) | tar -xf - -C "$B"
find "$B" -name '*.o' -delete
(cd "$B" && CFLAGS="-O2 -DCERDITA_REPLAY_TOOL" make -j"$(nproc)" zelda3)
cp "$ASSETS" "$B/zelda3_assets.dat"
# Sin mejoras ni sonido, con la salida por software de SDL (sin GPU) y en inglés: la grabación se hizo
# en inglés y con otro idioma los textos duran distinto y se desincroniza (Link acaba dando vueltas)
sed -i -e 's/^Language *=.*/# Language =/' -e 's/^OutputMethod *=.*/OutputMethod = SDL-Software/' -e 's/^EnableAudio *=.*/EnableAudio = 0/' \
  -e 's/^ExtendedAspectRatio *=.*/ExtendedAspectRatio = 4:3/' "$B/zelda3.ini"
rm -f "$B/zelda3.user.ini" "$B"/saves/save*.sav "$B/saves/elegido.txt"
mkdir -p "$B/saves"
(cd "$B" && SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy timeout 3000 ./zelda3)
cat "$B/saves/elegido.txt"
set -- $(cat "$B/saves/elegido.txt")
python3 - "$B/saves/$1" "$B/save17.sav" <<'EOF'
import struct, sys
d = open(sys.argv[1], 'rb').read()
h = struct.unpack('<8I', d[:32])
assert h[0] == 1
# fuera la grabación y la imagen base: queda el estado (y lo de HD detrás) con cabecera de estado normal
p = 32 + h[2] + (h[6] if h[5] & 1 else 0)
open(sys.argv[2], 'wb').write(struct.pack('<8I', 1, 0, 0, 0, 0, 0, h[6], 0) + d[p:])
print('save17.sav', len(d) - p, 'bytes de estado')
EOF
mkdir -p "$B/zip/saves"
mv "$B/save17.sav" "$B/zip/saves/"
rm -f "$OUT"
(cd "$B/zip" && python3 -c "import zipfile; z = zipfile.ZipFile('$OUT', 'w', zipfile.ZIP_DEFLATED); z.write('saves/save17.sav'); z.close()")
ls -l "$OUT"
