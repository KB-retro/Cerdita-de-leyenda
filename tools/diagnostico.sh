#!/bin/sh
# Diagnóstico de dibujo (Link invisible tras Ganon): carga un estado y dice si las piezas de Link llegan a la imagen.
# Uso: sh tools/diagnostico.sh <zelda3_assets.dat> <estado.sav>
# Compila Zelda3 HD para Linux con -DCERDITA_RENDER_TOOL (main.c, parche), sin ventana ni sonido. Solo texto.
set -eu
ASSETS=$(realpath "$1")
ESTADO=$(realpath "$2")
cd "$(dirname "$0")/.."
[ -f third_party/zelda3/src/main.c ] || sh tools/fetch_deps.sh
B=work/diagnostico
rm -rf "$B"
mkdir -p "$B"
(cd third_party/zelda3 && tar --exclude=.git -cf - .) | tar -xf - -C "$B"
find "$B" -name '*.o' -delete
(cd "$B" && CFLAGS="-O2 -DCERDITA_RENDER_TOOL" make -j"$(nproc)" zelda3)
cp "$ASSETS" "$B/zelda3_assets.dat"
sed -i -e 's/^Language *=.*/# Language =/' -e 's/^OutputMethod *=.*/OutputMethod = SDL-Software/' -e 's/^EnableAudio *=.*/EnableAudio = 0/' "$B/zelda3.ini"
rm -f "$B/zelda3.user.ini"
mkdir -p "$B/saves"
# Con los anchos de Android (en esta compilación «4:3» es el de Android: 298x224, 320x240 con extend_y)
for r in "4:3" "4:3, extend_y" "4:3, unchanged_sprites, extend_y" "18:9, unchanged_sprites, extend_y" "16:9, extend_y"; do
  echo "===== ExtendedAspectRatio = $r"
  sed -i "s/^ExtendedAspectRatio *=.*/ExtendedAspectRatio = $r/" "$B/zelda3.ini"
  cp "$ESTADO" "$B/saves/save18.sav"
  (cd "$B" && SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy timeout 600 ./zelda3) | grep -v "^  link oam" || true
done
