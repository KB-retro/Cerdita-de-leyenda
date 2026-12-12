package es.kbretro.cerdita;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;

/**
 * Mapa en la segunda pantalla de las consolas de dos pantallas (AYN Thor…): si hay otra pantalla además
 * de la del juego, se abre en ella el mapa del mundo con Link en vivo, hecho con los datos de tu ROM
 * (port_main.c). Dentro de casas, cuevas y mazmorras se ve dónde está la entrada. La ventana no coge el
 * foco: el mando sigue yendo al juego. Idea de samyost1/zelda3-android (código propio).
 */
final class Mapa {
    private Mapa() {}

    static native boolean nativeImagen(int oscuro, int[] pixeles);
    static native void nativeEstado(int[] estado);

    private static final String TAG = "cerdita-mapa";

    /** Lo que Juego crea y destruye con su ciclo de vida. */
    static final class Control implements DisplayManager.DisplayListener {
        private final Activity act;
        private final DisplayManager dm;
        private Ventana ventana;
        private boolean activo;

        Control(Activity a) {
            act = a;
            dm = (DisplayManager) a.getSystemService(Context.DISPLAY_SERVICE);
        }

        void empezar() {
            activo = true;
            if (dm == null) return;
            dm.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
            mostrar();
        }

        void parar() {
            activo = false;
            if (dm != null) dm.unregisterDisplayListener(this);
            cerrar();
        }

        private void mostrar() {
            if (!activo || ventana != null || dm == null) return;
            int propia = act.getWindowManager().getDefaultDisplay().getDisplayId();
            for (Display d : dm.getDisplays()) {
                // la del juego no; la principal tampoco (Android no deja una Presentation en ella)
                if (d.getDisplayId() == propia || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
                // ni pantallas privadas (grabadores de pantalla, capturas de otras apps)
                if ((d.getFlags() & Display.FLAG_PRIVATE) != 0) continue;
                try {
                    Ventana v = new Ventana(act, d);
                    v.setOnDismissListener(x -> {
                        if (ventana == x) {
                            ventana = null;
                            // si el sistema la cierra (cambio de pantalla…), se vuelve a abrir
                            if (activo && !act.isFinishing()) act.getWindow().getDecorView().post(this::mostrar);
                        }
                    });
                    v.show();
                    ventana = v;
                    Log.i(TAG, "mapa en la pantalla " + d.getDisplayId() + " (" + d.getName() + ")");
                    return;
                } catch (RuntimeException e) {
                    Log.w(TAG, "la pantalla " + d.getDisplayId() + " no admite el mapa", e);
                }
            }
        }

        private void cerrar() {
            Ventana v = ventana;
            ventana = null;
            if (v != null) try { v.dismiss(); } catch (RuntimeException ignored) { }
        }

        @Override public void onDisplayAdded(int id) { mostrar(); }
        @Override public void onDisplayRemoved(int id) {
            if (ventana != null && ventana.getDisplay().getDisplayId() == id) cerrar();
        }
        @Override public void onDisplayChanged(int id) { }
    }

    /** La ventana de la segunda pantalla. */
    static final class Ventana extends Presentation {
        Ventana(Context c, Display d) { super(c, d); }

        @Override protected void onCreate(Bundle b) {
            super.onCreate(b);
            if (getWindow() != null) {
                getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
                getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                // sin foco: el mando sigue en el juego (B no cierra esto como si fuera Atrás)
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            setCancelable(false);
            setContentView(new Vista(getContext()));
        }
    }

    /** El mapa: marco del juego, nombre del mundo, mapa ampliado sin suavizar y Link latiendo. */
    static final class Vista extends View {
        private final int[] estado = new int[10];
        private final Bitmap[] mundo = new Bitmap[2];   // 0 luz, 1 oscuro (256x256, el mundo sin el mar de alrededor)
        private final Paint pixel = new Paint();        // sin filtro: píxeles nítidos
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable marco;
        private int ultX = -1, ultY = -1, ultOscuro;
        private final Rect src = new Rect(), dst = new Rect();

        Vista(Context c) {
            super(c);
            marco = Ui.marco(c, 0xF0101C44, 12);
            p.setTypeface(Ui.serif());
        }

        private Bitmap imagen(int oscuro) {
            if (mundo[oscuro] != null) return mundo[oscuro];
            int[] px = new int[512 * 512];
            try {
                if (!nativeImagen(oscuro, px)) return null;
            } catch (UnsatisfiedLinkError e) {
                return null;
            }
            // solo el mundo: el centro de 256x256 (y un borde de 8 píxeles de mar)
            int b = 8, lado = 256 + 2 * b;
            Bitmap bm = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888);
            bm.setPixels(px, (128 - b) * 512 + (128 - b), 512, 0, 0, lado, lado);
            mundo[oscuro] = bm;
            return bm;
        }

        @Override protected void onDraw(Canvas c) {
            try { nativeEstado(estado); } catch (UnsatisfiedLinkError e) { estado[0] = 0; }
            int w = getWidth(), h = getHeight();
            float d = getResources().getDisplayMetrics().density;
            c.drawColor(0xFF04060F);
            int modo = estado[0];
            if (modo == 1 && estado[4] < 0x80) {
                ultX = estado[1]; ultY = estado[2]; ultOscuro = estado[3];
            } else if (modo == 2 && estado[8] >= 0) {
                ultX = estado[8]; ultY = estado[9];
            }
            int oscuro = modo == 0 ? 0 : (modo == 1 ? estado[3] : ultOscuro);
            Bitmap bm = imagen(oscuro);

            // cabecera
            String titulo = modo == 0 ? "The Legend of Zelda" : oscuro == 1 ? "Mundo Oscuro" : "Mundo de la Luz";
            String sub = modo == 2 ? (estado[6] != 0xff ? "En una mazmorra · " + piso(estado[7]) : "Dentro · la entrada está marcada")
                : modo == 1 && estado[4] >= 0x80 ? "Zona especial" : "";
            float m = 12 * d, cab = 44 * d;
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Ui.ORO);
            p.setTextSize(20 * d);
            p.setShadowLayer(2 * d, 0, d, Color.BLACK);
            c.drawText(titulo, w / 2f, m + 20 * d, p);
            if (!sub.isEmpty()) {
                p.setColor(Ui.CREMA);
                p.setTextSize(13 * d);
                c.drawText(sub, w / 2f, m + 38 * d, p);
            }
            p.clearShadowLayer();

            // marco y mapa, cuadrado y lo más grande posible
            float disp = Math.min(w - 2 * m, h - cab - 2 * m);
            int lado = (int) disp;
            int x0 = (w - lado) / 2, y0 = (int) (cab + m + (h - cab - 2 * m - lado) / 2);
            marco.setBounds(x0 - (int) (6 * d), y0 - (int) (6 * d), x0 + lado + (int) (6 * d), y0 + lado + (int) (6 * d));
            marco.draw(c);
            if (bm != null) {
                src.set(0, 0, bm.getWidth(), bm.getHeight());
                dst.set(x0, y0, x0 + lado, y0 + lado);
                c.drawBitmap(bm, src, dst, pixel);
                if (modo == 0) {
                    p.setColor(0x99000000);
                    c.drawRect(dst, p);
                }
                // Link (o la entrada por la que entró)
                if (modo != 0 && ultX >= 0) {
                    float escala = lado / (float) bm.getWidth();
                    float lx = x0 + (8 + ultX / 16f) * escala, ly = y0 + (8 + ultY / 16f) * escala;
                    float t = (SystemClock.uptimeMillis() % 1200) / 1200f;
                    float lat = (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2));
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(3 * d);
                    p.setColor(Ui.ORO_CLARO);
                    p.setAlpha((int) (120 + 135 * lat));
                    c.drawCircle(lx, ly, (9 + 5 * lat) * d, p);
                    p.setStyle(Paint.Style.FILL);
                    p.setAlpha(255);
                    p.setColor(Color.BLACK);
                    c.drawCircle(lx, ly, 6.5f * d, p);
                    p.setColor(modo == 2 ? Ui.ORO : 0xFF3FBF4F);
                    c.drawCircle(lx, ly, 5 * d, p);
                }
            } else {
                p.setColor(Ui.GRIS);
                p.setTextSize(14 * d);
                c.drawText("Cargando el mapa…", w / 2f, y0 + lado / 2f, p);
            }
            postInvalidateDelayed(66);   // ~15 veces por segundo
        }

        private static String piso(int f) {
            return f >= 0 ? "piso " + (f + 1) : "sótano " + (-f);
        }
    }
}
