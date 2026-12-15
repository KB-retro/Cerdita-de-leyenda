# Proyecto: Cerdita de Leyenda

Port Android (arm64) de A Link to the Past sobre Zelda3 HD (arcadematicas/zelda3 rama linux-hd ← ghost19880 ← snesrev) + SDL2.

## Frontera legal
- Nunca versionar ROMs, parches de traducción, pistas MSU, `zelda3_assets.dat`, `third_party/`, `work/`,
  `android/app/src/main/assets/` ni APKs (ver `.gitignore`).
- En Actions (repo público) nada del juego va a la caché; el APK sale en un ZIP cifrado como artefacto de la
  ejecución (`ZeldaHD-<versión>-cifrado`, 14 días). Nada en Releases (petición del usuario).

## Piezas
- `tools/fetch_deps.sh`: arcadematicas/zelda3 `ee703ae` (linux-hd) + SDL `release-2.32.8`, aplica `tools/patches/zelda3-android.patch`.
  zelda3 usa CRLF: regenerar el parche con `git -C third_party/zelda3 diff > tools/patches/zelda3-android.patch`.
- Órdenes Java → juego (en cola: la pausa manda dos seguidas): `Juego.nativeCommand` → `Zelda3Port_PostCommand` (1 pausa, 2 seguir, 3 reiniciar,
  4 salir, 0x100+n guardar estado, 0x200+n cargar estado).
- Los botones en pantalla mandan teclas a SDL (`SDLActivity.onNativeKeyDown`) según el `[KeyMap]` que fija
  `Ajustes.prepararIni` (⟲ = m = Rewind; el ☰ flotante manda Escape = HdMenu).
- zelda3.ini lo comparten el lanzador y el menú del juego de Zelda3 HD: editar con `Ini` (por clave), nunca
  reescribirlo entero. La plantilla y `shaders/` salen de third_party/zelda3 (tarea Gradle `copiarZelda3Hd`).
- `tools/new_messages_es.txt`: mensajes 398-405 de Zelda3 HD en español (alfabeto de la ROM ES: sin X, w, ; - ').
- Datos: `tools/make_assets.sh <roms> [msu] [opuz|pcm]` → `android/app/src/main/assets/`; `icono.*` junto a las
  ROMs → `work/arte/res` (icono adaptable, `tools/preparar_arte.py`; Gradle lo usa si existe). Nombre de la app: Zelda HD.
- Fondo del lanzador: `fondo*.*` junto a las ROMs → assets/arte/fondo_{cuadrado,panoramico}.jpg (se elige por
  proporción); si no hay, pixel art en código (`Fondo.java`). Encima (sin texto): aura de la espada, hojas, luciérnagas.
- `arte/` (icono_emblema.png, fondo_*.jpg): arte propio de @Cerebrosolido, versionado; make_assets.sh lo copia junto a las
  ROMs (Dropbox manda si repite el nombre). El icono del APK es el emblema (Trifuerza con alas): preparar_arte.py lo
  prefiere a cualquier icono.* y lo pone al 64 % de la capa adaptable sobre su azul (cabe en redondo y en cuadrado),
  con silueta de la Trifuerza para los iconos temáticos.
- Opciones del lanzador = solo las de `src/hd_menu.c` (secciones/textos kTrEs), nada inventado; + Créditos.
  Lanzador: Jugar, Seguir, Opciones, Gráficos, Backup (hacer copia / restaurar), Salir. Gráficos, Backup y Salir son
  actividades sobre `Marco` (fondo, pestaña dorada, panel azul, tarjetas, pie); el pie (`Marco.pie`, también en Opciones):
  la ayuda de botones no coge el foco y «✕ Salir» sí (se baja a él con el mando). Al volver de una sección sigue
  marcado su icono (`Lanzador.ultimo`). «Por defecto» (Ajustes.restaurar) está en Opciones → General, «Restablecer los ajustes por defecto» (pedido por el usuario). Menú del juego SOLO con Atrás (= Escape/HdMenu;
  GamepadMap HdMenu vacío, sin R3) o, sin mando, con el botón flotante ☰. Ya no hay pausa propia (mantener Atrás sacaba a Android en algunas consolas). ExtendedAspectRatio se fija a la pantalla en cada `prepararIni`; en Android «4:3» es 4:3 real sin estirar (parche: 298x224 / 320x240 con extend_y; los suggerimenti solo con bandas >32 px). Pantallas 1:1 (proporción <1,22): «8:7» = 256x224 original (token del parche).
- De serie (`Ajustes.defectosPort`): «Continuar donde lo dejaste» (Autosave) APAGADO (al volver dejaba fallos gráficos; una vez también al actualizar, flag autosave_no), interfaz de GBA (GbaHud=1, ModernHud=0; una vez también al actualizar), Mundo continuo (sin bandas negras al cambiar de zona en panorámico) y el
  pack MSU del APK (Deluxe si trae pistas >61). En Android «Versión MSU» del juego solo alterna normal/Deluxe
  del formato de los archivos (parche, `MsuFilesAreOpuz`).
- Melodía del lanzador: `tools/melodia.sh` saca la pista 11 (Fuente de las hadas) del pack MSU → assets/arte/melodia.flac
  (+ melodia.txt, bucle en muestras; ffmpeg); `Melodia.java` la toca sin cortes (AudioTrack) en Lanzador/Opciones. No se versiona.
- Parche: sin Mundo continuo (puristas), en el paso clásico de zona (módulo 9, fases 1-8) todo lo que queda
  fuera de los 256x224 del juego (que el ajuste de borde puede descentrar) y, jugando, lo que queda fuera de la
  zona actual sale de las imágenes de zona de hd_world.c (`ClassicBands`).
- Parche: el círculo de entrar/salir (IrisSpotlight_ConfigureTable) cubre las 16 filas de extend_y (antes negras).
- GLES: arreglos Mali en el parche.
- Pantalla completa siempre: `Ui.pantallaCompleta` (también al recuperar el foco) y, en el parche, el modo
  «Ventana» del menú del juego pasa a pantalla completa en Android (SDL enseñaba reloj y batería).
- Shaders propios (MIT) en `shaders/` (líneas de escaneo, escalado nítido tipo FSR —código propio, no el de AMD—, LCD, pixel art suave, color de tele,
  tele de tubo `crt/` —curva, haz que engorda con el brillo, máscara RGB, estilo CRT-Geom pero código propio: el de RetroArch es GPL—,
  «Cerebro's Special» `fsuave/` —los pasos de ../foursword con valores más suaves + último paso propio con un toque suave del color de tele
  (FSS_SAT…, fijo) y líneas de escaneo siempre suaves (0,18); la intensidad solo cambia pinceladas y sombras, Fuerte 0,68/0,45—):
  Gradle los copia con los de Zelda3 HD; en el parche, `kShaders` de hd_menu.c y Opciones.java los listan.
  Textos del menú que salían en italiano: traducidos en kTrEs (parche).
- Sin Mundo continuo (todos los formatos tienen bandas en Android): se activan las transiciones rápidas (prepararIni y, en el menú, al quitar el
  Mundo continuo): sin ellas el paso clásico deja los lados en negro un momento.
- Doble pantalla: `Mapa.java` (Presentation en la 2.ª pantalla no privada, sin foco) + `Mapa_native*` en
  `port_main.c` (pinta el mapa modo 7 desde los assets del juego y lee la posición). Idea de samyost1/zelda3-android:
  su código no tiene licencia, no copiarlo. Mazmorras/objetivos: `CerditaMapa_*` en messaging.c (parche),
  adaptado de Dj0-ops/Zelda3-3dsport (MIT; mantener el crédito).
  En las mazmorras, la 2.ª pantalla enseña siempre el mapa moderno de Zelda3 HD (su página Mapa, la de X; pedido por el
  usuario: nuestro plano de mazmorras, la barra para cambiar y R3 ya no existen). Lo dibuja el hilo del juego (main.c
  `CerditaMapaJuego_*`, tras el present, cada 4 imágenes y solo si Mapa lo pide) con `HdInv_DrawMapPanel` (hd_inv.c,
  parche): la parte fija solo cuando cambia `HdInv_MapPanelKey` (~6 ms a 4x en PC) y lo que parpadea (Link, esquinas,
  calavera) encima de una copia. Tamaño: el mayor entero que quepa en el sitio que da Java (hasta 4x); Java escala el resto
  (4:3, 16:9…). Con lo de nuestro mapa: cofres cerrados con la brújula (`MapChests`, diseño pedido por el usuario: un
  cofre de pixel art (11x10) por sala, dorado si queda el cofre grande, plateado si alguno guarda una llave —0x24 pequeña,
  0x32 grande; bit 1 de salas[800]—, de madera si no; con varios, número en una placa oscura de 7x9 con el borde de su color; botón táctil redondo arriba a la derecha (solo con la brújula, como en el juego original) que los enseña u oculta (archivo sin_cofres, `HdInv_MapPanelChests`, g_mj_chests en main.c); datos de
  CerditaMapa_Mazmorra, también en -DCERDITA_RENDER_TOOL), en la sala del jefe la calavera original
  de Zelda3 HD, pequeña y parpadeando (pedido por el usuario; la grande y fija ya no está) y piso elegido tocando su botón (los botones vuelven a Java en pisos[41]; el de Link vuelve a
  seguirle).
- Créditos (Opciones, en este orden, pedido por el usuario): «The Legend of Zelda: A Link to the Past HD Android Edition»
  @Cerebrosolido, Zelda3, Zelda3 HD, Nintendo; sin sección de doble pantalla, solo una línea con el aviso MIT de Dj0-ops al final.
- Actions solo a mano (workflow_dispatch) o con etiqueta v*: no lanzar compilaciones sin que el usuario lo pida
  Caché de Actions: solo la de Gradle (setup-java `cache: gradle`, ~/.gradle); assembleRelease se reintenta 3 veces (Maven 429). La clave de la caché sale solo de
  gradle-wrapper.properties y settings.gradle.kts (`cache-dependency-path`: con build.gradle.kts cambiaba en cada versión
  y no se usaba nunca); Maven Central se pide antes a la copia de Google (settings.gradle.kts).
  (límite diario de descarga de los enlaces de Dropbox).
- APK: `cd android && ./gradlew assembleRelease` (firma con `CERDITA_KEYSTORE*` si está).
- Lo del port va en el menú del juego, cada cosa en su sección (parche, hd_menu.c, `#if __ANDROID__`): Gráficos → ShaderStrength (43), IntegerScale (40), Brightness/Contrast (41/42, -4..4), Interfaz →
  mapa de la 2.ª pantalla (121), Controles → botones en pantalla (122) y colocarlos (123), inicio → reiniciar (98).
  Las acciones van a Java por JNI: `Host_PortAction` → `Juego.accionPort`, `Host_PortState` → `Juego.estadoPort`.
  Guardar/cargar estados: la página Guardados del propio juego. Archivos y no preferencias: el
  juego va en otro proceso (:juego) y las SharedPreferences no se comparten bien entre procesos.
- Tiempo de juego por partida: el parche (main.c, `PlayTime_*`) lo cuenta jugando y lo guarda en
  saves/tiempo.txt; `Partidas.resumen` lo enseña en «Backup» (va en la copia de seguridad) con las muertes de la SRAM
  (+0x3e7 por mazmorra sin la 4, +0x403 contador, +0x405 total al acabar).
- «Backup»: `Partidas.fichas` lee de la SRAM muertes, corazones (+0x36c/+0x36b), colgantes, cristales y objetos
  (% propio, aproximado). `Sesion`: totales al pulsar Jugar y resumen (Toast) al volver; «hoy» en prefs.
- Intensidad de shaders propios: [Graphics] ShaderStrength 1-3; opengl.c (`ApplyShaderStrength`) fija sus
  parámetros tras cargarlos (los .glslp traen los de «media»).
- Vibración: SDL2 no hace vibrar mandos en Android; el parche (Host_Rumble → Port_Vibrate, JNI) llama a
  `Juego.vibrar` (mando en uso si tiene motor; si no, el del dispositivo salvo mando externo sin motor en un móvil:
  en las consolas, `Consola.esPortatil`, el mando integrado sale como externo y vibra la consola). Uso USAGE_GAME.
  En el motor del dispositivo la fuerza va de 0,4 a 1 (por debajo no se notaba). Como en FSA, solo vibran golpes
  recibidos, caídas/saltos, martillo, bombas, gancho y momentos de jefes: espada, escudo y menús no.
- Vibración de serie en «Media» ([Features] Rumble=2; una vez también al actualizar, flag vibracion_defecto).
- «Seguir» (lanzador): `Juego.EXTRA_ESTADO` = `Partidas.ultimoEstado`; el parche retrasa las cargas hasta 90
  imágenes jugadas (`g_port_pending_load`), por los fallos gráficos de cargar al empezar.
- Brillo/contraste: [Graphics] Brightness/Contrast (-4..4) → `DrawTone` (opengl.c: mezcla con una textura 1x1,
  sin shader propio). Solo OpenGL.
- Mapa: `CerditaMapa_Pendientes` (messaging.c): 0xEB/0xEA de las listas del exterior sin el bit 0x40 del área y
  salas con salida (kExitData*, sin las de mazmorras) con cofres o corazones sin coger → `Mapa.pendiente`.
- Calor: `Juego.calor` (estado térmico ≥ SEVERE en Android 10+, o batería ≥ 45 °C) pausa y avisa, una vez hasta enfriarse.
- Escalado entero: `[Graphics] IntegerScale` (parche, opengl.c/SDL_RenderSetIntegerScale, `Host_SetIntegerScale`).
- Opacidad de los botones: en el editor (botones.txt, 7.ª línea). Batería baja (≤15 % y ≤5 %, sin cargar): aviso y,
  solo jugando (`Mapa.nativeEstado`), estado en la ranura 1 (save0, la del autoguardado).
- Lanzador: altavoz arriba a la izquierda = volumen de la melodía (prefs melodia_nivel 0-3; 0 ni la descodifica).
  Sin capturas de pantalla (el usuario no las quiere). «Seguir» = mismo tamaño que JUGAR.
- Iconos del lanzador: arte de @Cerebrosolido (pixel art con marco azul y oro) en res/drawable-nodpi (versionados):
  icono_{opciones,graficos,backup,salir}.png, icono_musica0-3 (altavoz tachado y 1-3 ondas) y
  placa_{jugar,seguir}.png (el icono entero y una barra que sale de él —marco del icono de ajustes estirado— con el
  nombre en las letras doradas de la hoja: `tools/placas.py tools/iconos …/drawable-nodpi`).
  Una sola fila (Jugar/Seguir a la izquierda, el resto a la derecha), sin texto y de la misma altura (≤ 60 dp, 48 en estrechas, ≤ 13 % del alto, ~85 % del ancho como mucho); `Ui.iconoArte`. Selección:
  brillo dorado que sigue el reborde (`Ui.Brillo`, BlurMaskFilter OUTER del 9 % sobre el alfa, pintado 4 veces) y late
  (0,75-1); nada encima.
- «Gráficos» (lanzador, actividad `Graficos`, con el aspecto de Opciones; al tocar un estilo se aplica): `Ajustes.estilo(ini, modo)`,
  tres estilos (pedido por el usuario): Clásico («gama baja»), HD («gama media o MediaTek», a 60 FPS) y HD+ («gama alta,
  Snapdragon 8 Gen 2 o superior»: lo de HD + HighRefreshInterpolation; a 120 Hz el agua no cabía en la RG477M).
  HD y HD+ = ContinuousWorld, GbaHud y las 13 `MEJORAS` (iluminación, Modo 7, Trifuerza 3D, Fx*) a Sí, salvo FxWater
  en HD con gráfica MediaTek o inferior (`Consola.aguaLigera` = no Adreno; una vez al actualizar, flag agua_mediatek):
  a 60 FPS con mucha agua la RG477M bajaba a ~50 (el agua sola ~14 ms de 16,7); Clásico = todo eso a No, HUD clásico y transiciones rápidas. No toca calidad
  de vida ni Menos destellos; la fluidez >60 Hz solo en HD+. HD de serie (defectosPort; una vez al actualizar, flag
  estilo_hd_defecto). Si se cambió a mano sale «personalizado».
- Frecuencia al jugar: `Consola.frecuenciaJuego` pide 60 Hz (misma resolución) salvo con HighRefreshInterpolation o
  LinearFiltering 2/3 (entonces el máximo). [General] DisableFrameDelay=1 (a 60 Hz + VSync marca el paso el VSync; a
  más Hz main.c sigue esperando). Fluidez >60 Hz apagada de serie y en Clásico y HD, encendida en HD+ (flag fluidez_no): a 120 Hz
  la RG477M iba a ~43 FPS con tirones.
- Rendimiento: el parche (main.c, `PerfHint_Frame`, tras cada imagen) usa APerformanceHint (Android 13+, dlopen de
  libandroid.so): objetivo 1/frecuencia (60 Hz o la de la pantalla con fluidez/MotionClarity) y el tiempo real de
  trabajo (fin del present anterior → inicio de este; no el tiempo de CPU del hilo, que deja fuera las esperas al
  driver y hacía bajar los relojes); así el sistema no pasa el juego a núcleos lentos al verlo esperar al VSync (a 120 Hz la RG477M caía al
  azar a 65-80 y se quedaba). Manifiesto: appCategory=game, isGame. Sin bajadas automáticas de la fluidez (el usuario no las quiere).
- Contador de FPS: [Graphics] ShowFps (parche main.c: solo las imágenes mostradas por segundo, arriba a la izquierda;
  menú del juego Gráficos → Imagen (44) y Opciones → Gráficos; apagado de serie). Los tiempos de cada parte (`Diag_*`)
  y el registro rendimiento.txt ([Graphics] PerfLog, `PerfLog_Window`) siguen en main.c para diagnosticar, pero sin
  nada en los ajustes, el menú del juego ni Backup (pedido por el usuario): prepararIni pone PerfLog=0 siempre.
- Vibración de los botones en pantalla: No/Suave/Media/Fuerte en el editor (8.ª línea).
- Mundo continuo al cargar un estado: en Android el parche (hd_menu.c, `HdMenu_SetContinuousWorld`) no cambia el
  ajuste del jugador ni el ini ni avisa: usa el del estado solo hasta entrar o salir de un edificio/mazmorra
  (`HdMenu_ContinuousWorldTick`, cambia player_is_indoors) y luego vuelve al elegido.
- Botón flotante ☰: toque = menú; mantener 0,5 s y arrastrar = moverlo (posición en fracciones en menu.txt, `Juego`).
- Menú del juego abierto o pausa: el parche (main.c, `MenuFramePace`) espera solo lo que falta hasta 1/60 s (antes
  SDL_Delay(16) tras un dibujo que con VSync ya esperaba ~16,7 ms: el menú iba a 30 FPS).
- Foco: sin el resaltado gris-blanco de Android (tema, defaultFocusHighlightEnabled=false en v26+); los paneles
  desplazables no cogen el foco; el borde de foco de los botones (`Ui.foco`) es dorado.
- Rebobinado (zelda_rtl.c, parche): los registros van en un bloque de 128 MB reservado una vez y usado en círculo
  (`Rewind_Alloc`), no malloc/free por imagen: al llenarse el límite (~20 s andando) liberar y reservar cada imagen
  hundía la RG477M a ~55 FPS.
- Con >60 Hz y VSync el bucle interpolado no duerme tras dibujar (en Android solo sin VSync): dormir hacía
  parecer ocioso el juego y despertar tarde perdía refrescos.
- El aviso de rendimiento incluye los hilos de hd_par.c (`HdPar_ThreadIds`: agua, orillas…): el dibujo espera al
  más lento y en la RG477M el dibujo llegaba a 19 ms (lluvia y agua) con solo el hilo del juego en la sesión.
- hd_par.c (Android): ayudantes del dibujo solo en los núcleos rápidos (`FastCores`: cpuinfo_max_freq ≥ 75 % del
  máximo; uno por núcleo rápido menos el del juego, con sched_setaffinity). Con 7 ayudantes en 8 núcleos (4 lentos) la
  parte del agua en un núcleo lento frenaba toda la imagen: la RG477M bajaba de 120 a ~85 FPS con agua en pantalla
  (registro: dibujo 6 → 10 ms con el núcleo del juego a 2-3 GHz). El registro anota cada paso de HdWater_Apply
  (`g_hdw_ticks`, ms por imagen) y los ayudantes.
- Backup: primero las tarjetas que se eligen (Hacer copia…) y el resumen de partidas al final. Foco inicial en Backup,
  Gráficos y Salir con `Marco.enfocar`: lo pide otra vez ya colocado y sube el panel arriba (o al principio de la
  tarjeta): el ScrollView enseñaba la tarjeta larga entera (HD) y la sección empezaba abajo del todo.
- Agua (hd_water.c, Android, `Reuse*`): la misma imagen de juego dibujada otra vez (refrescos intermedios >60 Hz,
  menú del juego, pausa; `frame_ctr_dbg` igual y step 0) reutiliza el resultado del último cálculo entero: cada pixel
  toma el del mismo punto del fondo (desplazado por la interpolación) o, sprites y HUD, el del mismo punto de pantalla
  si la imagen sin luces (g_pre) coincide; los nuevos (fondo que destapa un sprite, borde) copian el vecino si es agua.
  Más de 1/16 nuevo → cálculo entero. A 120 Hz con mucha agua el agua costaba ~9 ms de 8,3 (RG477M: 70-90 FPS).
- Mando físico ([GamepadMap] Controls, `Ajustes.POR_LETRA`/`POR_POSICION`): Zelda3 HD asigna por posición de Xbox
  (abajo = B de SNES); en las consolas con botones de Super Nintendo que mandan la letra (RG477M) A daba espada.
  De serie «Por letra» (A acción, B espada, X mapa, Y objeto; una vez al actualizar si no se había cambiado, flag
  botones_letra; también tras restaurar teclas). «Disposición del mando» Nintendo (= por letra) / Xbox (= por posición) /
  personalizado en Opciones → Controles y en el menú del juego (Controles, 124, parche: `PadLayout`/`SetPadLayout`). ItemOnX: mantener X en el menú de objetos y elegir uno (nota en Opciones → Objetos).
- Trucos (pedido por el usuario): Opciones → General, tras Idioma, los de [Cheats] de Zelda3 HD que no piden tecla
  (OneHitKill, InfiniteLife/Magic/Rupees/Bombs/Arrows); los de tecla (NoClip, Refill…) no, sin teclado. Se leen al empezar.
  Escondidos (`Opciones.seguirCodigo`): se desbloquean con ↓ ↓ ↑ ↑ L R L R ↓ X en Opciones (código del usuario; la X
  del final no hace nada más) o tocando 7 veces la pestaña Créditos ya abierta; luego siempre (prefs «trucos»), o si alguno está puesto en el ini.
- Estado de prueba de la sala de la Trifuerza: workflow `estado.yml` (solo a mano, pedir permiso) →
  `tools/estado_trifuerza.sh`: Zelda3 HD para Linux con -DCERDITA_REPLAY_TOOL (main.c, parche; en Android no existe)
  reproduce sin ventana «Chapter 13 - After Ganon's Tower» y se queda el estado ~1 s antes del módulo 0x19,
  sin la grabación y en inglés (en español los textos duran distinto y se desincroniza), como saves/save17.sav (ranura 18) en un ZIP para Backup → Restaurar, dentro de otro cifrado
  (artefacto EstadoTrifuerza-cifrado, 14 días).
- Link invisible tras vencer a Ganon (y sprites fuera de sitio) con extend_y: al morir Ganon el límite de arriba de su
  sala (room_bounds_y) es -64 y Zelda3 HD lo leía sin signo (65472): la vista se iba 32728 filas (EdgeRoomTarget).
  Parche: (int16) en EdgeRoomTarget, RoomScrollBands y hd_light.c. Diagnóstico: workflow `diagnostico.yml` +
  `tools/diagnostico.sh` (-DCERDITA_RENDER_TOOL, main.c: dibuja con y sin las piezas de Link y cuenta los píxeles;
  en esa compilación «4:3» es el de Android) con un estado cifrado en tools/diag/estado.sav.enc (se borra al acabar).
  Además (de ghost19880, d83b8ddd / 2688e32 en arcadematicas): `Dungeon_KeepQuadrantAxis` no toca un a0 con byte bajo
  (el -64 que pone el juego al abrirse la escalera tras Ganon): lo tomaba por el fallo de cuadrante, lo movía y la vista
  se iba al vacío con Link atascado. Los dos arreglos se complementan.
- Shader Four Swords (de Zelda3 HD) en OpenGL ES: fsa_common.inc declaraba los uniform en mediump (16 bits en Mali):
  ScrollOffset (miles de píxeles del mundo) iba a saltos de 2-4 px y las pinceladas y nubes temblaban al moverse.
  Parche: COMPAT_PRECISION highp en los dos pasos (glsl_shader.c ya pone precision highp en los fragment de ES).
- CRT MIT de Zelda3 HD fuera del APK (pedido por el usuario, se veía feo): Gradle lo excluye, hd_menu.c no lo lista en
  Android, Opciones tampoco y prepararIni pasa a «Ninguno» a quien lo tenía puesto.
- Carpeta de datos (`Datos.carpeta`): Android/data/…/files si se puede escribir; si no (RG Rotate: EACCES al copiar
  shaders/LICENSE, carpeta que dejó otra instalación), la interna de la app, y se queda (marca usar_interna). Solo se prueba si allí no hay zelda3_assets.dat (a quien ya
  juega no le cambia nada). Un fallo
  copiando shaders ya no impide copiar los datos del juego; sin zelda3_assets.dat se vuelve a preparar.
