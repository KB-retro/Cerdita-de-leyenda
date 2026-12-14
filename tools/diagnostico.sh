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
sed -i -e 's/^Language *=.*/# Language =/' -e 's/^OutputMethod *=.*/OutputMethod = SDL-Software/' -e 's/^EnableAudio *=.*/EnableAudio = 0/' \
  -e 's/^ExtendedAspectRatio *=.*/ExtendedAspectRatio = 4:3/' "$B/zelda3.ini"
rm -f "$B/zelda3.user.ini"
mkdir -p "$B/saves"
cp "$ESTADO" "$B/saves/save18.sav"
(cd "$B" && SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy timeout 600 ./zelda3)
