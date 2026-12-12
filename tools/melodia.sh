#!/bin/sh
# Melodía del lanzador: una pista del pack MSU (por defecto la 11, la Fuente de las hadas) → <salida>/melodia.flac
# (sin pérdida: el bucle cae justo en su muestra) y <salida>/melodia.txt (punto de bucle en muestras, del
# encabezado MSU1 del .pcm; Melodia.java lo toca sin cortes).
#   tools/melodia.sh <carpeta_con_los_pcm> <salida> [pista]
set -eu
DIR=$1; OUT=$2; N=${3:-11}
command -v ffmpeg > /dev/null || { echo "Sin ffmpeg: el lanzador va sin melodía"; exit 0; }
f=$(find "$DIR" -maxdepth 1 -type f | grep -iE "(^|[^0-9])0*$N\.pcm$" | head -1 || true)
[ -n "$f" ] || { echo "El pack no trae la pista $N: el lanzador va sin melodía"; exit 0; }
mkdir -p "$OUT"
python3 - "$f" "$OUT/melodia.txt" <<'PY'
import struct, sys
with open(sys.argv[1], 'rb') as f:
    cab = f.read(8)
bucle = struct.unpack('<I', cab[4:8])[0] if cab[:4] == b'MSU1' else 0
open(sys.argv[2], 'w').write(str(bucle) + '\n')
PY
tail -c +9 "$f" | ffmpeg -v error -f s16le -ar 44100 -ac 2 -i - -c:a flac -compression_level 8 -y "$OUT/melodia.flac"
rm -f "$OUT/melodia.ogg"
echo "Melodía del lanzador: $(basename "$f") → melodia.flac ($(du -k "$OUT/melodia.flac" | cut -f1) KB, bucle en la muestra $(cat "$OUT/melodia.txt"))"
