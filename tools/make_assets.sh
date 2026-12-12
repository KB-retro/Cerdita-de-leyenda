#!/bin/sh
# Genera los datos del juego para el APK a partir de TUS archivos.
#   tools/make_assets.sh <carpeta_o_zip_con_roms> [carpeta_o_zip_con_msu] [pcm|opuz]
# Escribe android/app/src/main/assets/: zelda3_assets.dat, idiomas.txt y msu/ (si das un pack MSU);
# arte/ con tus fondos (fondo*.*) y work/arte/res/ con el icono (icono.*), si los pones junto a las ROMs.
# Necesita python3 con Pillow y PyYAML (y opuslib, samplerate, numpy + libopus para convertir el MSU).
set -eu
cd "$(dirname "$0")/.."
ROMS=${1:?Uso: tools/make_assets.sh <roms> [msu] [pcm|opuz]}
MSU=${2:-}
MSU_FORMATO=${3:-opuz}
[ -f third_party/zelda3/assets/restool.py ] || sh tools/fetch_deps.sh
W=$PWD/work/assets
[ -n "${PIP_EXTRA+x}" ] || export PIP_EXTRA=""
OUT=$PWD/android/app/src/main/assets
rm -rf "$W" "$OUT"
mkdir -p "$W" "$OUT"
sh tools/instalar_python.sh

python3 tools/extraer.py "$ROMS" "$W/roms_in"
python3 tools/preparar_roms.py "$W/roms_in" "$W/roms"
# Tus imágenes junto a las ROMs: icono.* → icono adaptable (work/arte/res); fondo*.* → fondos del lanzador
rm -rf work/arte
# Arte del repositorio (arte/: icono y fondos de @Cerebrosolido); los de Dropbox mandan si se repiten
for f in arte/*; do
  if [ -f "$f" ] && [ ! -e "$W/roms_in/$(basename "$f")" ]; then cp "$f" "$W/roms_in/"; fi
done
python3 tools/preparar_arte.py "$W/roms_in" work/arte/res "$OUT"

Z3=third_party/zelda3
rm -f $Z3/zelda3_assets.dat
python3 $Z3/assets/restool.py --extract-from-rom --no-build -r "$W/roms/us.sfc"
echo us > "$OUT/idiomas.txt"
if [ -f "$W/roms/es.sfc" ]; then
  python3 $Z3/assets/restool.py --extract-dialogue -r "$W/roms/es.sfc"
  # Mensajes nuevos de Zelda3 HD en español (poción dorada, objetos de Four Swords)
  cp tools/new_messages_es.txt $Z3/assets/new_messages_es.txt
  # Anchura de las líneas (el comprobador saca el idioma del nombre: dialogue_<idioma>_part….txt)
  grep -v '^#' tools/new_messages_es.txt | grep . > $Z3/assets/dialogue_es_part_nuevos.txt
  (cd $Z3/assets && python3 check_dialogue_width.py dialogue_es_part_nuevos.txt) || echo "AVISO: no se pudo comprobar la anchura de los mensajes nuevos"
  rm -f $Z3/assets/dialogue_es_part_nuevos.txt
  python3 $Z3/assets/restool.py --languages=es -r "$W/roms/us.sfc"
  echo es >> "$OUT/idiomas.txt"
else
  python3 $Z3/assets/restool.py -r "$W/roms/us.sfc"
fi
mv $Z3/zelda3_assets.dat "$OUT/"
ls -l "$OUT/zelda3_assets.dat"

if [ -n "$MSU" ]; then
  mkdir -p "$OUT/msu"
  python3 tools/extraer.py "$MSU" "$W/msu_in"
  src=$W/msu_in
  # Las pistas pueden estar en una subcarpeta
  dir=$(find "$src" -iname '*.pcm' -printf '%h\n' | sort | uniq -c | sort -rn | head -1 | awk '{ $1=""; sub(/^ /,""); print }')
  [ -n "$dir" ] || { echo "ERROR: el pack MSU no tiene archivos .pcm"; exit 1; }
  if [ "$MSU_FORMATO" = pcm ]; then
    for f in "$dir"/*.pcm "$dir"/*.PCM; do
      [ -f "$f" ] || continue
      n=$(basename "$f" | sed -E 's/.*[^0-9]([0-9]+)\.[pP][cC][mM]$/\1/; s/^0+([0-9])/\1/')
      cp "$f" "$OUT/msu/alttp_msu-$n.pcm"
    done
  else
    python3 tools/msu_to_opuz.py "$dir" "$OUT/msu"
  fi
  du -sh "$OUT/msu"
  # Melodía del lanzador: la Fuente de las hadas (pista 11) de tu pack
  sh tools/melodia.sh "$dir" "$OUT/arte" 11
fi
echo "Datos listos en $OUT"
