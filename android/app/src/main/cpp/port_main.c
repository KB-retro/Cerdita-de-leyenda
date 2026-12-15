// Punto de entrada en Android: se mueve a la carpeta de datos que manda el lanzador
// (zelda3_assets.dat, zelda3.ini, saves/, msu/) y arranca el main() de zelda3.
#include <SDL.h>
#include <jni.h>
#include <unistd.h>
#include <android/log.h>

#undef main
int main(int argc, char **argv);   // zelda3 (src/main.c)
void Zelda3Port_PostCommand(int cmd);

int SDL_main(int argc, char **argv) {
  if (argc < 2) {
    __android_log_print(ANDROID_LOG_ERROR, "cerdita", "falta la carpeta de datos");
    return 1;
  }
  if (chdir(argv[1]) != 0) {
    __android_log_print(ANDROID_LOG_ERROR, "cerdita", "no se puede entrar en %s", argv[1]);
    return 1;
  }
  __android_log_print(ANDROID_LOG_INFO, "cerdita", "datos en %s", argv[1]);
  SDL_SetHint(SDL_HINT_ORIENTATIONS, "LandscapeLeft LandscapeRight");
  SDL_SetHint(SDL_HINT_ANDROID_TRAP_BACK_BUTTON, "0");
  char *args[] = { "zelda3", "--config", "zelda3.ini", NULL };
  return main(3, args);
}

JNIEXPORT void JNICALL Java_es_kbretro_cerdita_Juego_nativeCommand(JNIEnv *env, jclass cls, jint cmd) {
  Zelda3Port_PostCommand(cmd);
}

// ---------------------------------------------------------------- segunda pantalla (mapa)
// Mapa para consolas de dos pantallas (AYN Thor…), hecho con los datos que salen de tu ROM.
// Idea de samyost1/zelda3-android (código propio); mazmorras y objetivos, de Dj0-ops/Zelda3-3dsport (MIT). Solo lee: la partida no se toca.
#include "src/types.h"
#include "src/variables.h"
#include "src/assets.h"

static bool MapaDatosListos(void) {
  return kOverworldMapGfx && kOverworldMapGfx_SIZE >= 0x4000 &&
         kLightOverworldTilemap && kLightOverworldTilemap_SIZE >= 4096 &&
         kDarkOverworldTilemap && kDarkOverworldTilemap_SIZE >= 1024 &&
         kOverworldMapPaletteData && kOverworldMapPaletteData_SIZE >= 512;
}

static bool MapaJugando(void) {
  uint8 m = main_module_index;
  return MapaDatosListos() && m >= 6 && m != 0x13 && m != 0x14 && m != 0x19 && m != 0x1a;
}

static uint32 Snes555(uint16 c) {
  uint32 r = c & 31, g = (c >> 5) & 31, b = (c >> 10) & 31;
  return 0xff000000u | ((r << 3 | r >> 2) << 16) | ((g << 3 | g >> 2) << 8) | (b << 3 | b >> 2);
}

// El mapa del mundo del juego (modo 7, 64x64 piezas de 8x8) en 512x512: el mundo (4096x4096) ocupa el
// centro, 256x256 (1 píxel = 16). En el Mundo Oscuro el centro es su propio mapa de 32x32 piezas.
JNIEXPORT jboolean JNICALL Java_es_kbretro_cerdita_Mapa_nativeImagen(JNIEnv *env, jclass cls, jint oscuro, jintArray salida) {
  if (!MapaDatosListos() || (*env)->GetArrayLength(env, salida) < 512 * 512)
    return JNI_FALSE;
  const uint8 *gfx = kOverworldMapGfx, *luz = kLightOverworldTilemap, *osc = kDarkOverworldTilemap;
  const uint16 *pal = kOverworldMapPaletteData + (oscuro ? 128 : 0);
  jint *px = (*env)->GetIntArrayElements(env, salida, NULL);
  if (!px)
    return JNI_FALSE;
  for (int ty = 0; ty < 64; ty++) {
    for (int tx = 0; tx < 64; tx++) {
      int q = (ty >= 32 ? 2 : 0) + (tx >= 32 ? 1 : 0);
      uint8 pieza = luz[q * 1024 + (ty & 31) * 32 + (tx & 31)];
      if (oscuro && ty >= 16 && ty < 48 && tx >= 16 && tx < 48)
        pieza = osc[(ty - 16) * 32 + (tx - 16)];
      const uint8 *t = gfx + pieza * 64;
      for (int y = 0; y < 8; y++)
        for (int x = 0; x < 8; x++)
          px[(ty * 8 + y) * 512 + tx * 8 + x] = (jint)Snes555(pal[t[y * 8 + x] & 0x7f]);
    }
  }
  (*env)->ReleaseIntArrayElements(env, salida, px, 0);
  return JNI_TRUE;
}

// Estado para el mapa: {modo, x, y, mundo oscuro, zona, sala, mazmorra, piso, salida x, salida y}
// modo: 0 sin partida (título, selección, final), 1 fuera, 2 dentro. Salida: dónde sale al exterior la
// casa o cueva en la que está Link (tabla de salidas del juego), -1 si no se sabe.
JNIEXPORT void JNICALL Java_es_kbretro_cerdita_Mapa_nativeEstado(JNIEnv *env, jclass cls, jintArray salida) {
  jint e[10] = { 0, 0, 0, 0, 0, 0, 0xff, 0, -1, -1 };
  if ((*env)->GetArrayLength(env, salida) < 10)
    return;
  if (MapaJugando()) {
    e[0] = player_is_indoors ? 2 : 1;
    e[1] = link_x_coord, e[2] = link_y_coord;
    e[3] = (overworld_screen_index & 0x40) != 0;
    e[4] = overworld_screen_index, e[5] = dungeon_room_index;
    uint8 pal = (uint8)cur_palace_index_x2;
    e[6] = pal == 0xff ? 0xff : pal >> 1;
    e[7] = (int8)dung_cur_floor;
    if (player_is_indoors && kExitDataRooms && kExitData_XCoord && kExitData_YCoord) {
      int sala = dungeon_room_index, n = (int)(kExitDataRooms_SIZE / sizeof(uint16));
      if (sala < 0x100 || sala == 0x104)
        for (int k = 0; k < n; k++)
          if (kExitDataRooms[k] == sala) { e[8] = kExitData_XCoord[k], e[9] = kExitData_YCoord[k]; break; }
    }
  }
  (*env)->SetIntArrayRegion(env, salida, 0, 10, e);
}

// Colgantes/cristales que el mapa del juego marcaría ahora y mapa de la mazmorra actual (messaging.c del
// parche; adaptado de Dj0-ops/Zelda3-3dsport, MIT).
int CerditaMapa_Objetivos(uint16 *xy, uint8 *kind, int max);
int CerditaMapa_Mazmorra(int *cab, uint8 *salas);
int CerditaMapa_Pendientes(int dark, uint16 *xy, uint8 *kind, int max);

// Lo que falta en el mundo indicado (0 luz, 1 oscuro): x, y, tipo (1 corazón, 2 casa o cueva) hasta 64.
JNIEXPORT jint JNICALL Java_es_kbretro_cerdita_Mapa_nativePendientes(JNIEnv *env, jclass cls, jint oscuro, jintArray salida) {
  if ((*env)->GetArrayLength(env, salida) < 64 * 3 || !MapaJugando())
    return 0;
  uint16 xy[128];
  uint8 tipo[64];
  int n = CerditaMapa_Pendientes(oscuro, xy, tipo, 64);
  jint o[64 * 3];
  for (int i = 0; i < n; i++)
    o[i * 3] = xy[i * 2], o[i * 3 + 1] = xy[i * 2 + 1], o[i * 3 + 2] = tipo[i];
  if (n > 0)
    (*env)->SetIntArrayRegion(env, salida, 0, n * 3, o);
  return n;
}

// salida: x, y, tipo por objetivo (hasta 7). Devuelve cuántos hay.
JNIEXPORT jint JNICALL Java_es_kbretro_cerdita_Mapa_nativeObjetivos(JNIEnv *env, jclass cls, jintArray salida) {
  if ((*env)->GetArrayLength(env, salida) < 21 || !MapaJugando() || player_is_indoors)
    return 0;
  uint16 xy[14];
  uint8 tipo[7];
  int n = CerditaMapa_Objetivos(xy, tipo, 7);
  jint o[21];
  for (int i = 0; i < n; i++)
    o[i * 3] = xy[i * 2], o[i * 3 + 1] = xy[i * 2 + 1], o[i * 3 + 2] = tipo[i];
  if (n > 0)
    (*env)->SetIntArrayRegion(env, salida, 0, n * 3, o);
  return n;
}

// cab[12] y salas[1000]: ver CerditaMapa_Mazmorra. Falso si Link no está en una mazmorra.
JNIEXPORT jboolean JNICALL Java_es_kbretro_cerdita_Mapa_nativeMazmorra(JNIEnv *env, jclass cls, jintArray cab, jbyteArray salas) {
  if ((*env)->GetArrayLength(env, cab) < 12 || (*env)->GetArrayLength(env, salas) < 1000 || !MapaJugando())
    return JNI_FALSE;
  int c[12];
  uint8 s[1000];
  if (!CerditaMapa_Mazmorra(c, s))
    return JNI_FALSE;
  jint cj[12];
  for (int i = 0; i < 12; i++) cj[i] = c[i];
  (*env)->SetIntArrayRegion(env, cab, 0, 12, cj);
  (*env)->SetByteArrayRegion(env, salas, 0, 1000, (const jbyte *)s);
  return JNI_TRUE;
}

// Mapa moderno de mazmorra de Zelda3 HD (su página Mapa), dibujado por el hilo del juego
// (main.c, CerditaMapaJuego_*): pide que se siga dibujando y copia la última imagen (ARGB).
// sitio = píxeles que tiene la segunda pantalla para él (ancho | alto << 16): el juego lo dibuja al
// mayor tamaño entero que quepa (hasta 4 veces). Devuelve ancho | alto << 16, 0 si no hay (fuera de las
// mazmorras o aún sin dibujar). piso: el que se quiere ver (-128: el de Link); cofres: si se ven (botón de
// la segunda pantalla); pisos[41]: sus botones
// (cuántos y, por piso: piso, x0, y0, x1, y1 en la imagen).
int CerditaMapaJuego_Copy(uint32 *out, int max, int sitio, int piso, int cofres, int *pisos);

JNIEXPORT jint JNICALL Java_es_kbretro_cerdita_Mapa_nativeMapaJuego(JNIEnv *env, jclass cls, jintArray salida, jint sitio,
                                                                    jint piso, jboolean cofres, jintArray pisos) {
  if (!MapaJugando() || (*env)->GetArrayLength(env, pisos) < 41)
    return 0;
  jint n = (*env)->GetArrayLength(env, salida);
  jint *px = (*env)->GetIntArrayElements(env, salida, NULL);
  if (!px)
    return 0;
  int bot[41];
  int r = CerditaMapaJuego_Copy((uint32 *)px, n, sitio, piso, cofres ? 1 : 0, bot);
  (*env)->ReleaseIntArrayElements(env, salida, px, r ? 0 : JNI_ABORT);
  if (r) {
    jint b[41];
    for (int i = 0; i < 41; i++) b[i] = bot[i];
    (*env)->SetIntArrayRegion(env, pisos, 0, 41, b);
  }
  return r;
}
