# Proyecto: Cerdita de Leyenda

Port Android (arm64) de A Link to the Past sobre zelda3 (snesrev, reimplementación en C) + SDL2.

## Frontera legal
- Nunca versionar ROMs, parches de traducción, pistas MSU, `zelda3_assets.dat`, `third_party/`, `work/`,
  `android/app/src/main/assets/` ni APKs (ver `.gitignore`).
- En Actions (repo público) nada del juego va a la caché; el APK sale en un ZIP cifrado.

## Piezas
- `tools/fetch_deps.sh`: zelda3 `45a149d` + SDL `release-2.32.8`, aplica `tools/patches/zelda3-android.patch`.
  zelda3 usa CRLF: regenerar el parche con `git -C third_party/zelda3 diff > tools/patches/zelda3-android.patch`.
- Órdenes Java → juego: `Juego.nativeCommand` → `Zelda3Port_PostCommand` (1 pausa, 2 seguir, 3 reiniciar,
  4 salir, 0x100+n guardar estado, 0x200+n cargar estado).
- Los botones en pantalla mandan teclas a SDL (`SDLActivity.onNativeKeyDown`) según el `[KeyMap]` que escribe
  `Ajustes.escribirIni`.
- Datos: `tools/make_assets.sh <roms> [msu] [opuz|pcm]` → `android/app/src/main/assets/`.
- APK: `cd android && ./gradlew assembleRelease` (firma con `CERDITA_KEYSTORE*` si está).
