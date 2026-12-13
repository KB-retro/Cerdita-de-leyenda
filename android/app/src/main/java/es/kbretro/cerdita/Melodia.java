package es.kbretro.cerdita;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * Melodía del lanzador: la Fuente de las hadas del pack MSU que trae el APK (assets/arte/melodia.flac y
 * melodia.txt con el punto de bucle en muestras, de tools/melodia.sh; no se versiona). Suena en el lanzador
 * y en las opciones y se calla al jugar o al salir. Se descodifica entera y la toca un AudioTrack propio que,
 * al llegar al final, sigue por el punto de bucle en la misma muestra: sin el parón de MediaPlayer al volver.
 * Sin melodía en el APK no hace nada.
 */
final class Melodia {
    private Melodia() {}

    /** Volumen elegido en el lanzador (botón del altavoz): 0 apagada … 3 alta. */
    static final float[] VOLUMENES = { 0f, 0.3f, 0.6f, 1f };
    static int nivel(Context c) { return Ajustes.prefs(c).getInt("melodia_nivel", 2); }

    static void setNivel(Context c, int n) {
        Ajustes.prefs(c).edit().putInt("melodia_nivel", n).apply();
        if (hilo != null) hilo.volumen(VOLUMENES[n]);
        if (n == 0) soltar(); else sonar(c);
    }
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static Hilo hilo;
    private static final Runnable callar = () -> { if (hilo != null) hilo.pausar(true); };

    static void sonar(Context c) {
        h.removeCallbacks(callar);
        if (nivel(c) == 0) return;   // apagada: ni se descodifica
        if (hilo == null) {
            hilo = new Hilo(c.getApplicationContext());
            hilo.start();
        }
        hilo.pausar(false);
    }

    /** Al salir de una pantalla: se calla enseguida, salvo que entre otra del lanzador (Opciones ↔ inicio). */
    static void pausar() { h.postDelayed(callar, 400); }

    /** Al empezar la partida o salir: se calla y libera todo. */
    static void soltar() {
        h.removeCallbacks(callar);
        if (hilo != null) { hilo.acabar(); hilo = null; }
    }

    private static final class Hilo extends Thread {
        private final Context c;
        private boolean pausado, fin;
        private AudioTrack pista;

        private float vol;

        Hilo(Context c) { super("melodia"); this.c = c; vol = VOLUMENES[nivel(c)]; }

        synchronized void volumen(float v) {
            vol = v;
            if (pista != null) try { pista.setVolume(v); } catch (IllegalStateException ignored) { }
        }

        synchronized void pausar(boolean si) {
            pausado = si;
            if (pista != null) try { if (si) pista.pause(); else pista.play(); } catch (IllegalStateException ignored) { }
            notifyAll();
        }

        synchronized void acabar() {
            fin = true;
            // desbloquea un write() que espera con la pista en pausa
            if (pista != null) try { pista.pause(); pista.flush(); pista.stop(); } catch (IllegalStateException ignored) { }
            notifyAll();
        }

        @Override public void run() {
            try {
                int[] fmt = new int[2];
                short[] pcm = descodificar(fmt);
                if (pcm == null || pcm.length == 0) return;
                int canales = fmt[1], hz = fmt[0];
                int bucle = leerBucle();
                if (bucle < 0 || bucle * canales >= pcm.length) bucle = 0;
                int mascara = canales == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                int min = AudioTrack.getMinBufferSize(hz, mascara, AudioFormat.ENCODING_PCM_16BIT);
                AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(hz).setChannelMask(mascara)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(min, hz * canales))   // ~0,5 s
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
                synchronized (this) {
                    t.setVolume(vol);
                    if (fin) { t.release(); return; }
                    pista = t;
                    if (!pausado) t.play();
                }
                int pos = 0, inicioBucle = bucle * canales, trozo = 2048 * canales;
                while (true) {
                    synchronized (this) {
                        while (pausado && !fin) wait();
                        if (fin) break;
                    }
                    int n = Math.min(trozo, pcm.length - pos);
                    int escritas = t.write(pcm, pos, n);   // bloquea hasta que hay sitio
                    if (escritas < 0) break;
                    pos += escritas;
                    if (pos >= pcm.length) pos = inicioBucle;   // vuelta sin hueco
                }
            } catch (Exception e) {
                // sin melodía en el APK (o no se puede reproducir): el lanzador sigue en silencio
            } finally {
                synchronized (this) {
                    if (pista != null) { try { pista.stop(); } catch (Exception ignored) { } pista.release(); pista = null; }
                }
            }
        }

        private int leerBucle() {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("arte/melodia.txt")))) {
                return Integer.parseInt(r.readLine().trim());
            } catch (Exception e) { return 0; }
        }

        /** FLAC del APK → PCM 16 bits entrelazado. fmt = {hercios, canales}. */
        private short[] descodificar(int[] fmt) throws Exception {
            MediaExtractor ex = new MediaExtractor();
            MediaCodec cod = null;
            try (AssetFileDescriptor fd = c.getAssets().openFd("arte/melodia.flac")) {
                ex.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            }
            try {
                ex.selectTrack(0);
                MediaFormat f = ex.getTrackFormat(0);
                fmt[0] = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                fmt[1] = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                long us = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 120_000_000L;
                ShortBuffer sal = ShortBuffer.allocate((int) (us * fmt[0] / 1_000_000L + fmt[0]) * fmt[1]);
                cod = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
                cod.configure(f, null, null, 0);
                cod.start();
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean finEntrada = false;
                while (true) {
                    synchronized (this) { if (fin) return null; }
                    if (!finEntrada) {
                        int i = cod.dequeueInputBuffer(10_000);
                        if (i >= 0) {
                            int n = ex.readSampleData(cod.getInputBuffer(i), 0);
                            if (n < 0) {
                                cod.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                finEntrada = true;
                            } else {
                                cod.queueInputBuffer(i, 0, n, ex.getSampleTime(), 0);
                                ex.advance();
                            }
                        }
                    }
                    int o = cod.dequeueOutputBuffer(info, 10_000);
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat of = cod.getOutputFormat();
                        fmt[0] = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        fmt[1] = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    } else if (o >= 0) {
                        ByteBuffer b = cod.getOutputBuffer(o);
                        if (b != null && info.size > 0) {
                            b.position(info.offset).limit(info.offset + info.size);
                            ShortBuffer s = b.order(ByteOrder.nativeOrder()).asShortBuffer();
                            if (s.remaining() > sal.remaining()) {   // más larga de lo que decía: agrandar
                                ShortBuffer mayor = ShortBuffer.allocate(Math.max(sal.capacity() * 2, sal.position() + s.remaining()));
                                sal.flip();
                                mayor.put(sal);
                                sal = mayor;
                            }
                            sal.put(s);
                        }
                        cod.releaseOutputBuffer(o, false);
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                    }
                }
                short[] r = new short[sal.position()];
                sal.flip();
                sal.get(r);
                return r;
            } finally {
                if (cod != null) { try { cod.stop(); } catch (Exception ignored) { } cod.release(); }
                ex.release();
            }
        }
    }
}
