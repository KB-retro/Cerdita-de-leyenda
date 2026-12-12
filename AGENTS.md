# Proyecto: Cerdita de Leyenda

Port Android (arm64) de A Link to the Past sobre Zelda3 HD (arcadematicas/zelda3 rama linux-hd ← ghost19880 ← snesrev) + SDL2.

## Frontera legal
- Nunca versionar ROMs, parches de traducción, pistas MSU, `zelda3_assets.dat`, `third_party/`, `work/`,
  `android/app/src/main/assets/` ni APKs (ver `.gitignore`).
- En Actions (repo público) nada del juego va a la caché; el APK sale en un ZIP cifrado.

## Piezas
- `tools/fetch_deps.sh`: arcadematicas/zelda3 `ee703ae` (linux-hd) + SDL `release-2.32.8`, aplica `tools/patches/zelda3-android.patch`.
  zelda3 usa CRLF: regenerar el parche con `git -C third_party/zelda3 diff > tools/patches/zelda3-android.patch`.
- Órdenes Java → juego: `Juego.nativeCommand` → `Zelda3Port_PostCommand` (1 pausa, 2 seguir, 3 reiniciar,
  4 salir, 0x100+n guardar estado, 0x200+n cargar estado).
- Los botones en pantalla mandan teclas a SDL (`SDLActivity.onNativeKeyDown`) según el `[KeyMap]` que fija
  `Ajustes.prepararIni` (MENÚ = Escape = HdMenu, ⟲ = m = Rewind).
- zelda3.ini lo comparten el lanzador y el menú del juego de Zelda3 HD: editar con `Ini` (por clave), nunca
  reescribirlo entero. La plantilla y `shaders/` salen de third_party/zelda3 (tarea Gradle `copiarZelda3Hd`).
- `tools/new_messages_es.txt`: mensajes 398-405 de Zelda3 HD en español (alfabeto de la ROM ES: sin X, w, ; - ').
- Datos: `tools/make_assets.sh <roms> [msu] [opuz|pcm]` → `android/app/src/main/assets/`.
- APK: `cd android && ./gradlew assembleRelease` (firma con `CERDITA_KEYSTORE*` si está).
