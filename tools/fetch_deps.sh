#!/bin/sh
# Descarga las fuentes de terceros en commits fijos y aplica los parches del port.
#   zelda3 HD (MIT): reimplementación en C del juego (snesrev/zelda3) con las mejoras HD de
#   ghost19880 y la rama linux-hd de arcadematicas (español, shaders, menú Esc). Sin datos del juego.
#   SDL2 (zlib): ventana, audio, mandos y táctil en Android.
set -eu
cd "$(dirname "$0")/.."
ZELDA3_URL=https://github.com/arcadematicas/zelda3.git
ZELDA3_REV=ee703ae6157de6c41fc55cecd6980a10cc11ac8f   # rama linux-hd
SDL_URL=https://github.com/libsdl-org/SDL.git
SDL_REV=release-2.32.8

mkdir -p third_party

fetch() { # dir url rev
  if [ ! -d "third_party/$1/.git" ]; then
    git init -q "third_party/$1"
    git -C "third_party/$1" remote add origin "$2"
  fi
  if [ "$(git -C "third_party/$1" rev-parse -q --verify HEAD 2>/dev/null)" != "$(git -C "third_party/$1" rev-parse -q --verify "$3^{commit}" 2>/dev/null || echo x)" ]; then
    git -C "third_party/$1" fetch -q --depth 1 origin "$3"
    git -C "third_party/$1" checkout -q -f FETCH_HEAD
  fi
  git -C "third_party/$1" reset -q --hard
  git -C "third_party/$1" clean -qfdx
}

fetch zelda3 "$ZELDA3_URL" "$ZELDA3_REV"
fetch SDL "$SDL_URL" "$SDL_REV"

git -C third_party/zelda3 apply "$PWD/tools/patches/zelda3-android.patch"
echo "Dependencias listas: zelda3 $ZELDA3_REV, SDL $SDL_REV"
