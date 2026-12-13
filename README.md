# Cerdita de Leyenda – el clásico de la túnica verde, para Android (compílalo tú mismo)

Port para Android (arm64) de **la gran aventura de 16 bits de Super Nintendo (1991)**: un héroe de
túnica verde, tres colgantes, una espada legendaria, un mago que abre la puerta al Mundo Oscuro y una
princesa a la que rescatar. Si tienes el cartucho, ya sabes cuál es. El port se basa en
**Zelda3 HD** en la versión de [arcadematicas/zelda3](https://github.com/arcadematicas/zelda3) (rama
`linux-hd`). Esta versión parte del fork HD de [ghost19880/zelda3](https://github.com/ghost19880/zelda3),
que a su vez se basa en [snesrev/zelda3](https://github.com/snesrev/zelda3), una reimplementación en C
del juego de SNES que funciona de forma nativa, sin emulador. Es el mismo código que la versión de Linux,
compilado para Android:

- **Mejoras HD**: transiciones rápidas, mundo continuo, iluminación dinámica, efectos (lluvia, agua,
  fuego, niebla…), HUD y menús modernos, mejoras de GBA y de *Four Swords*, rebobinar, vibración del
  mando, trucos.
- **Shaders**: Four Swords y CRT MIT; en Android, además, propios: líneas de escaneo, escalado nítido,
  pantalla LCD, pixel art suave y color de tele.
- **Menú de opciones** dentro del juego, en español.

Además: traducción al español y música **MSU-1** opcionales, un lanzador en español, botones en
pantalla, mando y un menú rápido.

**Aquí no hay APK precompilado ni nada del juego.** Los gráficos, mapas, textos y música salen de **tu
propia ROM**, que se usa al compilar el APK. El APK que compiles lleva esos datos, así que es para ti,
no para compartir. El juego original, sus personajes y sus marcas pertenecen a Nintendo; este proyecto
no está afiliado ni respaldado por Nintendo ni por los autores de zelda3 o de Zelda3 HD.

## Qué necesitas

| Archivo | ¿Hace falta? | Cómo se reconoce |
|---|---|---|
| ROM **USA** del juego (`.sfc` / `.smc`, con o sin cabecera) | Sí | SHA-1 `6D4F10A8B10E10DBE624CB23CF03B88BB8252973` (sin cabecera, 1 MB) |
| Traducción al español: la ROM ya traducida **o** el parche `.ips` / `.bps` | No | ROM traducida con SHA-1 `461FCBD700D1332009C0E85A7A136E2A8E4B111E` ([romhacking.net, traducción 2195](https://www.romhacking.net/translations/2195/)) |
| Pack **MSU-1** del juego en `.pcm` (normal o *Deluxe*) | No | Pistas `<lo-que-sea>-N.pcm`, p. ej. `pista-1.pcm` |

- Los nombres de los archivos dan igual: se identifican por el hash.
- Si pones el parche, se aplica a tu ROM USA y se comprueba que el resultado sea la traducción
  admitida. Si da otro hash, el juego se compila solo en inglés y el registro lo avisa.
- Del pack MSU solo hacen falta los `.pcm`: el `.msu` y el parche MSU de la consola no se usan.

## Compilar con GitHub Actions (recomendado)

1. Sube tus archivos a **Dropbox**, en dos carpetas:
   - `Cerdita`: la ROM USA y la traducción (ROM o parche). El icono y los fondos del lanzador ya van en
     `arte/` del repositorio (arte de @Cerebrosolido); si pones aquí `icono.jpg`, `fondo_panoramico.jpg`
     (16:9) o `fondo_cuadrado.jpg` (4:3), mandan los tuyos.
   - `Cerdita-MSU` (opcional): las pistas `.pcm` del pack MSU-1.
2. Copia el enlace para compartir de cada carpeta (Compartir → Copiar enlace). Vale el enlace normal.
   **O con Google Drive**: sube cada carpeta como un **.zip** (Drive no descarga carpetas por enlace),
   compártelo como «Cualquier persona con el enlace» y copia el enlace del archivo; el workflow se
   salta el aviso de los archivos grandes.
3. En GitHub: **Settings → Secrets and variables → Actions → New repository secret**, crea:

   | Secreto | Valor |
   |---|---|
   | `CERDITA_ROMS_URL` | enlace de la carpeta `Cerdita` |
   | `CERDITA_MSU_URL` | enlace de la carpeta `Cerdita-MSU` (opcional) |
   | `CERDITA_SIGN_PASSWORD` | contraseña de la clave de firma (`android/signing/cerdita.jks.enc`) |
   | `CERDITA_ZIP_PASSWORD` | una contraseña que elijas tú para el ZIP del APK |

   Opcional, en la pestaña **Variables**: `CERDITA_MSU_FORMATO` = `opuz` (por defecto; el pack ocupa
   ~10 %) o `pcm` (el pack tal cual; el APK pasa de 1 GB).
4. **Actions → APK → Run workflow**. Solo se compila a mano (o al crear una etiqueta `v*`): cada vez
   baja de Dropbox el pack MSU, y los enlaces compartidos de Dropbox tienen un límite de descarga al día.
5. Al terminar, en esa ejecución (**Actions → APK →** la ejecución), abajo en **Artifacts**, está
   `ZeldaHD-<versión>-cifrado`: descárgalo, ábrelo con tu `CERDITA_ZIP_PASSWORD` e instala el APK.
   Se guarda 14 días. No se publica en Releases.

Todas las compilaciones se firman con la misma clave, así que cada APK nuevo **se instala encima del
anterior** y conserva tus partidas y opciones.

El repositorio es público: cualquiera puede descargar los artefactos de Actions. Por eso el APK va
dentro de un ZIP cifrado (AES-256) y no se guarda nada del juego en la caché de Actions. Tus enlaces de
Dropbox solo están en los secretos.

## Compilar en tu ordenador (Linux)

Necesitas el SDK de Android con el NDK 27.3.13750724 y CMake 3.31.6, JDK 17, Python 3 y `libopus0`.

```sh
sh tools/fetch_deps.sh                                  # zelda3 y SDL2, en versiones fijas
sh tools/make_assets.sh /ruta/a/roms [/ruta/a/msu] [opuz|pcm]
cd android && echo "sdk.dir=$ANDROID_HOME" > local.properties && ./gradlew assembleRelease
```

Sin `CERDITA_KEYSTORE` el APK se firma con la clave de depuración del SDK: se instala bien, pero no
puede actualizar a uno firmado con la clave del repositorio (ni al revés).

## En el móvil

- **Pantalla de inicio** («Zelda HD»): tu fondo (o uno en pixel art dibujado en código) con el aura de la
  espada, hojas y luciérnagas; **▶** (jugar) y los iconos de abajo: **⏩ Seguir** (botón verde: último estado guardado), Opciones,
  **🎨 Gráficos** (estilo **HD**, de serie: Mundo continuo, HUD de GBA y todas las mejoras gráficas de Zelda3 HD;
  o **Clásico**: el aspecto original con ligeros retoques de calidad de vida, paso de zona clásico y HUD clásico),
  **Backup** (ver tus partidas y hacer o restaurar una copia de seguridad en `.zip`) y Salir. Para dejar
  todo como viene de serie: Opciones → General → «Restaurar todos los ajustes de serie». Suena la Fuente de las hadas de tu pack MSU (pista 11), si lo pones. Todo se maneja con el
  mando (cruceta, A, B; START = jugar). La primera vez (y tras cada actualización) copia los datos y la
  música del APK a `Android/data/es.kbretro.cerdita/files/`.
- **Opciones del juego** (menú de Zelda3 HD, como Esc en el port de PC): solo con el botón o gesto
  **Atrás**; en el móvil sin mando, también con el botón flotante **☰** (arriba a la izquierda).
- **Opciones del lanzador**: solo las del menú del juego, con sus secciones y textos (General,
  Gráficos, Interfaz, Juego, Objetos, Audio, Controles), cada sección con **Restablecer esta sección**,
  y **Créditos**. Lo que en Android no tiene sentido (modo de ventana, rendimiento en el título) no sale. Leen y escriben el mismo
  `zelda3.ini`, así que lo que cambias en un sitio aparece en el otro. Con mando funcionan como el
  menú del juego: arriba/abajo elige, izquierda/derecha o A cambia, **L/R** cambia de sección, B vuelve.
- **Doble pantalla** (AYN Thor y otras con segunda pantalla): el mapa del mundo (Luz u Oscuro) sale
  en la pantalla de abajo con la posición de Link; dentro de casas y mazmorras marca la entrada.
  En una mazmorra sale su plano por pisos (salas vistas; con el mapa, las que faltan; con la brújula,
  cofres y jefe; toca un piso para verlo) y en el mundo, los colgantes y cristales que faltan.
  El mando sigue en el juego. Idea de samyost1/zelda3-android (código propio); mazmorras y objetivos
  adaptados de [Dj0-ops/Zelda3-3dsport](https://github.com/Dj0-ops/Zelda3-3dsport) (MIT, © snesrev
  y colaboradores; el aviso MIT es el mismo de zelda3).
- **Consolas Android** (AYN Odin 2 Portal, Anbernic RG477M, Retroid…): detecta el mando integrado
  (oculta los botones en pantalla), el formato de la pantalla (4:3, 16:9…; se ajusta solo en cada
  partida) y los hercios (120 Hz), y
  funciona igual con **Snapdragon/Adreno** que con **MediaTek/Mali** (el parche ajusta los shaders y las
  texturas de OpenGL ES a lo que exige Mali).
- **Controles**: cruceta (8 direcciones) a la izquierda; A, B, X, Y a la derecha; L y R arriba; Select y
  Start abajo; **⟲** (mantener para rebobinar; actívalo en las opciones del juego) arriba en el centro. Con un mando conectado los botones en pantalla se ocultan; tocar la pantalla los vuelve a
  mostrar.
- **Todo en el menú del juego** (Atrás), cada cosa en su sección: **Gráficos** → intensidad del shader, escalado entero, brillo y
  contraste; **Interfaz → Mapas** → mapa de la segunda pantalla (consolas dobles); **Controles** →
  mostrar u ocultar los botones en pantalla y colocarlos (arrastrar, tamaño, opacidad, vibración);
  **Guardados** → los 20 estados del juego; en el inicio del menú, **reiniciar la partida**.
- **Lanzador**: botón de la música (apagada, baja, media, alta).
- **Batería baja**: al 15 % y al 5 % (sin cargar) avisa y guarda el estado en la ranura 1.
- **Imagen** (Gráficos): intensidad de los shaders propios (suave / media / fuerte), escalado entero (píxeles
  exactos) y brillo y contraste (OpenGL; valen con cualquier shader).
- **Tiempo de juego**, **muertes** y **% completado** (corazones, colgantes, cristales, objetos) de cada
  partida en «Backup» (el tiempo cuenta desde la 0.7.0).
- **Resumen de la sesión** al volver al lanzador: lo jugado, muertes, lo conseguido y lo jugado hoy.
- **Vibración** del menú del juego también en Android (de serie en «Media»): al mando si tiene motor; si no, al dispositivo.
- **Seguir** en el lanzador: entra con el estado guardado más reciente (se carga tras las primeras imágenes).
- **Mapa de la 2.ª pantalla**: marca los trozos de corazón que faltan en el exterior y las casas o cuevas
  (de una sala con salida) con cofres o corazones sin coger, en el mundo en el que estás.
- **Aviso de temperatura alta**: pausa la partida y avisa (Android 10+ o batería a 45 °C).
- **Partidas**: se guardan como en la consola, en `files/saves/`.

Requisitos: Android 7.0 o superior, arm64. Para los efectos HD y los shaders hace falta OpenGL ES 3.0
(lo tienen casi todos los móviles desde 2014).

## Cómo está hecho

| Ruta | Qué es |
|---|---|
| `tools/fetch_deps.sh` | Descarga Zelda3 HD (arcadematicas/zelda3, rama `linux-hd`) y SDL2 en commits fijos y aplica `tools/patches/zelda3-android.patch` |
| `tools/patches/zelda3-android.patch` | Órdenes desde Android (pausa, reiniciar, guardar y cargar estado, salir), autoguardado al pasar a segundo plano (si activas «Continuar donde lo dejaste», que viene apagado) y OpenGL ES válido en Adreno y Mali |
| `tools/preparar_roms.py` | Busca tus ROMs por SHA-1 en una carpeta o ZIP y aplica el parche de traducción |
| `tools/aplicar_parche.py` | Aplica parches IPS y BPS |
| `tools/make_assets.sh` | Genera `zelda3_assets.dat` (con español si está) y el pack MSU para el APK |
| `tools/preparar_arte.py` | Icono adaptable y fondos del lanzador a partir de tus imágenes `icono.*` y `fondo*.*` (no se versionan) |
| `tools/new_messages_es.txt` | Mensajes nuevos de Zelda3 HD (poción dorada, objetos de Four Swords) en español |
| `tools/msu_to_opuz.py` | Convierte el pack MSU-1 `.pcm` a OPUZ con el codificador de zelda3 |
| `android/app/src/main/cpp` | `libmain.so`: Zelda3 HD y el arranque en Android; `libSDL2.so` |
| `android/app/src/main/java/es/kbretro/cerdita` | Lanzador, opciones, partida, botones en pantalla y gestión de datos |
| `.github/workflows/apk.yml` | Compilación en GitHub Actions desde Dropbox |

## Créditos

- [zelda3](https://github.com/snesrev/zelda3) de snesrev y colaboradores (MIT): la reimplementación del
  juego, la extracción de datos de la ROM, MSU-1 y OPUZ.
- [Zelda3 HD](https://github.com/ghost19880/zelda3) de ghost19880 (MIT): las mejoras HD, el menú de
  opciones y los shaders.
- [arcadematicas/zelda3](https://github.com/arcadematicas/zelda3), rama `linux-hd` (MIT): versión de
  Linux, mejoras en español, selector de shaders y CRT MIT.
- [SDL2](https://libsdl.org) (zlib).
- La traducción al español es obra de sus autores (romhacking.net, traducción 2195).
