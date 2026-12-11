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
