package es.kbretro.cerdita;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Melodía del lanzador: la Fuente de las hadas del pack MSU que trae el APK (assets/arte/melodia.ogg, de
 * tools/melodia.sh; no se versiona). Suena en el lanzador y en las opciones, en bucle desde su punto de
 * bucle MSU, y se calla al jugar o al salir. Sin melodía en el APK no hace nada.
 */
final class Melodia {
    private Melodia() {}

    private static MediaPlayer mp;
    private static int bucleMs;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final Runnable callar = () -> { if (mp != null && mp.isPlaying()) mp.pause(); };

    static void sonar(Context c) {
        h.removeCallbacks(callar);
        try {
            if (mp == null) {
                AssetFileDescriptor fd = c.getApplicationContext().getAssets().openFd("arte/melodia.ogg");
                mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                fd.close();
                mp.prepare();
                mp.setVolume(0.6f, 0.6f);
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("arte/melodia.txt")))) {
                    bucleMs = Integer.parseInt(r.readLine().trim());
                } catch (Exception e) { bucleMs = 0; }
                mp.setOnCompletionListener(m -> { m.seekTo(bucleMs); m.start(); });
            }
            if (!mp.isPlaying()) mp.start();
        } catch (Exception e) {
            // sin melodía en el APK (o no se puede reproducir): el lanzador sigue en silencio
            soltar();
        }
    }

    /** Al salir de una pantalla: se calla enseguida, salvo que entre otra del lanzador (Opciones ↔ inicio). */
    static void pausar() { h.postDelayed(callar, 400); }

    /** Al empezar la partida o salir: se calla y libera el reproductor. */
    static void soltar() {
        h.removeCallbacks(callar);
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
    }
}
