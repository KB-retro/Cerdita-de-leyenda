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

import java.io.File;

/**
 * Mapa en la segunda pantalla de las consolas de dos pantallas (AYN Thor…): si hay otra pantalla además
 * de la del juego, se abre en ella el mapa del mundo con Link en vivo, hecho con los datos de tu ROM
 * (port_main.c). Dentro de casas, cuevas y mazmorras se ve dónde está la entrada. La ventana no coge el
 * foco: el mando sigue yendo al juego. En el mundo marca los colgantes y cristales que faltan; en una
 * mazmorra enseña su plano por pisos (salas vistas, con el mapa las que faltan, con la brújula cofres y
 * jefe); tocando la lista de pisos se cambia de piso. Idea de samyost1/zelda3-android (código propio);
 * los datos de mazmorras y objetivos, adaptados de Dj0-ops/Zelda3-3dsport (MIT).
 */
final class Mapa {
    private Mapa() {}

    static native boolean nativeImagen(int oscuro, int[] pixeles);
    static native void nativeEstado(int[] estado);
    static native int nativeObjetivos(int[] salida);
    static native int nativePendientes(int oscuro, int[] salida);
    static native boolean nativeMazmorra(int[] cab, byte[] salas);
    static native int nativeMapaJuego(int[] pixeles, int sitio, int piso, int[] pisos);

    /** Nombres de las mazmorras (cur_palace_index_x2 / 2). */
    private static final String[] MAZMORRA = {
        "Alcantarillas del castillo", "Castillo de Hyrule", "Palacio del Este", "Palacio del Desierto",
        "Torre de Agahnim", "Palacio del Pantano", "Palacio de la Oscuridad", "Ciénaga del Misterio",
        "Bosque de las Calaveras", "Palacio de Hielo", "Torre de Hera", "Pueblo de los Ladrones",
        "Roca Tortuga", "Torre de Ganon" };

    private static final String TAG = "cerdita-mapa";

    /** Se apaga desde la pausa del juego (archivo sin_mapa en la carpeta de datos). */
    static File sinMapa(Context c) { return new File(Datos.carpeta(c), "sin_mapa"); }
    static boolean activado(Context c) { return !sinMapa(c).exists(); }

    /**
     * En las mazmorras, el mapa moderno de Zelda3 HD (su página «Mapa», la del botón X) en lugar del
     * nuestro: archivo mapa_juego. Se cambia con R3 (Juego) o tocando la barra de abajo.
     */
    private static volatile int estiloJuego = -1;   // -1 sin leer
    static File archivoEstilo(Context c) { return new File(Datos.carpeta(c), "mapa_juego"); }
    static boolean estiloJuego(Context c) {
        if (estiloJuego < 0) estiloJuego = archivoEstilo(c).exists() ? 1 : 0;
        return estiloJuego == 1;
    }
    static void alternarEstilo(Context c) {
        boolean juego = !estiloJuego(c);
        estiloJuego = juego ? 1 : 0;
        File f = archivoEstilo(c);
        try { if (juego) f.createNewFile(); else f.delete(); } catch (java.io.IOException ignored) { }
    }

    /** Pantalla donde puede ir el mapa: otra que no sea la del juego, ni la principal, ni privada. */
    private static boolean valida(Display d, int propia) {
        return d.getDisplayId() != propia && d.getDisplayId() != Display.DEFAULT_DISPLAY
            && (d.getFlags() & Display.FLAG_PRIVATE) == 0;
    }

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

        /** ¿Hay una segunda pantalla para el mapa? (la opción de la pausa solo sale entonces) */
        boolean haySegunda() {
            if (dm == null) return false;
            int propia = act.getWindowManager().getDefaultDisplay().getDisplayId();
            for (Display d : dm.getDisplays()) if (valida(d, propia)) return true;
            return false;
        }

        /** ¿Se ve el mapa en la segunda pantalla? */
        boolean visible() { return ventana != null; }

        /** R3: nuestro mapa de mazmorra o el del juego. */
        void alternarEstilo() {
            Mapa.alternarEstilo(act);
            Ventana v = ventana;
            if (v != null && v.vista != null) v.vista.invalidate();
        }

        /** Tras cambiar la opción: abre o cierra el mapa. */
        void aplicar() {
            if (activado(act)) mostrar(); else cerrar();
        }

        private void mostrar() {
            if (!activo || ventana != null || dm == null || !activado(act)) return;
            int propia = act.getWindowManager().getDefaultDisplay().getDisplayId();
            for (Display d : dm.getDisplays()) {
                // la del juego no; la principal tampoco (Android no deja una Presentation en ella); ni
                // pantallas privadas (grabadores de pantalla, capturas de otras apps)
                if (!valida(d, propia)) continue;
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
        Vista vista;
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
            vista = new Vista(getContext());
            setContentView(vista);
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
        private final int[] objetivos = new int[21];
        private final int[] cab = new int[12];
        private final byte[] salas = new byte[1000];
        private int pisoVisto = -1, ultMazmorra = -1;   // piso elegido tocando (-1: el de Link)
        private final RectF[] botonPiso = new RectF[8];
        private final android.graphics.Path forma = new android.graphics.Path();
        private int[] juegoPx;                          // el mapa del juego (lo dibuja el hilo del juego)
        private Bitmap juegoBm;
        private final Paint suave = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF barra = new RectF();        // «Mapa Cerdita | Mapa del juego» (tocar = cambiar)
        private final int[] pisosJuego = new int[41];   // botones de los pisos en la imagen del juego
        private int pisoJuego = -128;                   // piso elegido tocando en el del juego (-128: el de Link)
        private float juegoEsc;                         // imagen del juego → pantalla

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
            boolean enMazmorra = false;
            if (modo == 2) {
                try { enMazmorra = nativeMazmorra(cab, salas); } catch (UnsatisfiedLinkError e) { enMazmorra = false; }
            }
            barra.setEmpty();
            if (enMazmorra) {
                float alto = 34 * d, m = 8 * d;
                boolean juego = estiloJuego(getContext()) && dibujarMapaJuego(c, w, (int) (h - alto - m), d);
                if (!juego) dibujarMazmorra(c, w, (int) (h - alto - m), d);
                dibujarBarra(c, w, h, alto, m, d, juego);
                postInvalidateDelayed(juego ? 66 : 100);
                return;
            }
            ultMazmorra = -1;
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
                float escala = lado / (float) bm.getWidth();
                float t = (SystemClock.uptimeMillis() % 1200) / 1200f;
                float lat = (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2));
                // lo que falta en este mundo: trozos de corazón y casas o cuevas con algo (una vez por segundo)
                if (modo != 0) {
                    long ahora = SystemClock.uptimeMillis();
                    if (ahora - pendientesDesde > 1000 || pendientesMundo != oscuro) {
                        pendientesDesde = ahora;
                        pendientesMundo = oscuro;
                        try { nPendientes = nativePendientes(oscuro, pendientes); } catch (UnsatisfiedLinkError e) { nPendientes = 0; }
                    }
                    for (int i = 0; i < nPendientes; i++)
                        pendiente(c, x0 + (8 + pendientes[i * 3] / 16f) * escala, y0 + (8 + pendientes[i * 3 + 1] / 16f) * escala,
                            pendientes[i * 3 + 2], d);
                }
                // colgantes y cristales que faltan (como en el mapa del juego)
                int n = 0;
                if (modo == 1) {
                    try { n = nativeObjetivos(objetivos); } catch (UnsatisfiedLinkError e) { n = 0; }
                }
                for (int i = 0; i < n; i++)
                    objetivo(c, x0 + (8 + objetivos[i * 3] / 16f) * escala, y0 + (8 + objetivos[i * 3 + 1] / 16f) * escala,
                        objetivos[i * 3 + 2], lat, d);
                // Link (o la entrada por la que entró)
                if (modo != 0 && ultX >= 0) {
                    float lx = x0 + (8 + ultX / 16f) * escala, ly = y0 + (8 + ultY / 16f) * escala;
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

        private final int[] pendientes = new int[64 * 3];
        private int nPendientes, pendientesMundo = -1;
        private long pendientesDesde;

        /** Lo que falta: corazón (trozo o contenedor) o cofre (casa o cueva con algo dentro), pequeños. */
        private void pendiente(Canvas c, float x, float y, int tipo, float d) {
            android.graphics.Path f = forma;
            f.reset();
            float r = 3.6f * d;
            int color;
            if (tipo == 1) {
                color = 0xFFF04A5A;
                f.moveTo(x, y + r);
                f.cubicTo(x - r * 1.6f, y - r * 0.1f, x - r * 0.7f, y - r * 1.4f, x, y - r * 0.45f);
                f.cubicTo(x + r * 0.7f, y - r * 1.4f, x + r * 1.6f, y - r * 0.1f, x, y + r);
                f.close();
            } else {
                color = 0xFFD9A441;
                f.addRect(x - r, y - r * 0.75f, x + r, y + r * 0.75f, android.graphics.Path.Direction.CW);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawPath(f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * d);
            p.setColor(Color.BLACK);
            c.drawPath(f, p);
            if (tipo == 2) c.drawLine(x - r, y - r * 0.1f, x + r, y - r * 0.1f, p);   // la tapa del cofre
            p.setStyle(Paint.Style.FILL);
        }

        /** Marca de un objetivo: colgante (verde, azul, rojo), espada, cristal o torre. */
        private void objetivo(Canvas c, float x, float y, int tipo, float lat, float d) {
            int color;
            switch (tipo) {
                case 1: color = 0xFF3FBF4F; break;      // colgante del valor
                case 2: color = 0xFF3F7FFF; break;      // del poder
                case 3: color = 0xFFE04040; break;      // de la sabiduría
                case 4: color = 0xFFE8E8F0; break;      // Espada Maestra
                case 5: color = 0xFF7FD8FF; break;      // cristal
                case 6: color = 0xFFB0A090; break;      // torre
                default: color = Ui.ORO_CLARO;
            }
            float r = (5 + 1.5f * lat) * d;
            android.graphics.Path f = forma;
            f.reset();
            if (tipo == 5 || tipo == 4) {           // rombo
                f.moveTo(x, y - r * 1.3f); f.lineTo(x + r, y); f.lineTo(x, y + r * 1.3f); f.lineTo(x - r, y); f.close();
            } else if (tipo == 6) {                 // cuadrado
                f.addRect(x - r * 0.8f, y - r, x + r * 0.8f, y + r, android.graphics.Path.Direction.CW);
            } else {
                f.addCircle(x, y, r, android.graphics.Path.Direction.CW);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawPath(f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(Color.BLACK);
            c.drawPath(f, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** El mapa moderno de Zelda3 HD, tal cual lo dibuja el juego; falso si aún no hay imagen. */
        private boolean dibujarMapaJuego(Canvas c, int w, int h, float d) {
            // el juego lo dibuja al mayor tamaño entero que quepa en este sitio (hasta 4 veces); lo que
            // falte para llenarlo se escala aquí: vale para pantallas 4:3, 16:9, cuadradas…
            float m = 8 * d;
            int sw = Math.max(1, (int) (w - 2 * m)), sh = Math.max(1, (int) (h - 2 * m));
            if (juegoPx == null) juegoPx = new int[1024 * 1024];
            int r;
            if (cab[0] != ultMazmorra) { ultMazmorra = cab[0]; pisoVisto = -1; pisoJuego = -128; }
            try { r = nativeMapaJuego(juegoPx, Math.min(sw, 0xffff) | Math.min(sh, 0x7fff) << 16, pisoJuego, pisosJuego); }
            catch (UnsatisfiedLinkError e) { return false; }
            int iw = r & 0xffff, ih = r >>> 16;
            if (iw == 0 || ih == 0) return false;
            if (juegoBm == null || juegoBm.getWidth() != iw || juegoBm.getHeight() != ih)
                juegoBm = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
            juegoBm.setPixels(juegoPx, 0, iw, 0, 0, iw, ih);
            float esc = Math.min(sw / (float) iw, sh / (float) ih);
            // sin suavizar si cabe a un múltiplo entero
            Paint pinta = esc >= 1 && Math.abs(esc - Math.round(esc)) < 0.02f ? pixel : suave;
            float dw = iw * esc, dh = ih * esc, x0 = (w - dw) / 2, y0 = m + (h - 2 * m - dh) / 2;
            src.set(0, 0, iw, ih);
            dst.set(Math.round(x0), Math.round(y0), Math.round(x0 + dw), Math.round(y0 + dh));
            c.drawBitmap(juegoBm, src, dst, pinta);
            juegoEsc = esc;
            return true;
        }

        /** Barra de abajo: qué mapa se ve (tocar o R3 para cambiar). */
        private void dibujarBarra(Canvas c, int w, int h, float alto, float m, float d, boolean juego) {
            float ancho = Math.min(w - 2 * m, 360 * d);
            barra.set((w - ancho) / 2, h - m - alto, (w + ancho) / 2, h - m);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF141C3A);
            c.drawRoundRect(barra, alto / 2, alto / 2, p);
            float mitad = barra.centerX();
            RectF sel = juego ? new RectF(mitad, barra.top, barra.right, barra.bottom) : new RectF(barra.left, barra.top, mitad, barra.bottom);
            p.setColor(0xFF2A3C78);
            c.drawRoundRect(sel, alto / 2, alto / 2, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Math.min(14 * d, alto * 0.42f));
            float ty = barra.centerY() + p.getTextSize() * 0.35f;
            p.setColor(juego ? Ui.CREMA : Ui.ORO_CLARO);
            c.drawText("Mapa Cerdita", (barra.left + mitad) / 2, ty, p);
            p.setColor(juego ? Ui.ORO_CLARO : Ui.CREMA);
            c.drawText("Mapa del juego", (mitad + barra.right) / 2, ty, p);
        }

        /** Plano de la mazmorra: rejilla de 5x5 salas por piso, lista de pisos a la izquierda. */
        private void dibujarMazmorra(Canvas c, int w, int h, float d) {
            int maz = cab[0], pisos = cab[1], sotanos = cab[2];
            boolean mapa = cab[3] != 0, brujula = cab[4] != 0;
            int pisoLink = cab[5], celdaLink = cab[6];
            if (maz != ultMazmorra) { ultMazmorra = maz; pisoVisto = -1; }
            int f = pisoVisto >= 0 && pisoVisto < pisos ? pisoVisto : (pisoLink >= 0 ? pisoLink : 0);
            float t = (SystemClock.uptimeMillis() % 1200) / 1200f;
            float lat = (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2));

            float m = 12 * d, cabeza = 44 * d;
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Ui.ORO);
            p.setTextSize(20 * d);
            p.setShadowLayer(2 * d, 0, d, Color.BLACK);
            c.drawText(maz >= 0 && maz < MAZMORRA.length ? MAZMORRA[maz] : "Mazmorra", w / 2f, m + 20 * d, p);
            p.setColor(Ui.CREMA);
            p.setTextSize(13 * d);
            String extra = (mapa ? "Mapa" : "Sin mapa") + " · " + (brujula ? "Brújula" : "Sin brújula");
            c.drawText(nombrePiso(f, sotanos) + " · " + extra, w / 2f, m + 38 * d, p);
            p.clearShadowLayer();

            // lista de pisos (de arriba abajo, el más alto primero)
            float anchoLista = 64 * d;
            float altoFila = Math.min(36 * d, (h - cabeza - 2 * m) / Math.max(1, pisos));
            float lista0 = cabeza + m + ((h - cabeza - 2 * m) - altoFila * pisos) / 2;
            p.setTextSize(Math.min(14 * d, altoFila * 0.45f));
            for (int i = 0; i < 8; i++) botonPiso[i] = null;
            for (int k = 0; k < pisos; k++) {
                int fl = pisos - 1 - k;
                RectF r = new RectF(m, lista0 + k * altoFila + 2 * d, m + anchoLista, lista0 + (k + 1) * altoFila - 2 * d);
                botonPiso[fl] = r;
                p.setColor(fl == f ? 0xFF2A3C78 : 0xFF141C3A);
                c.drawRoundRect(r, 6 * d, 6 * d, p);
                p.setColor(fl == pisoLink ? Ui.ORO_CLARO : Ui.CREMA);
                String et = fl < sotanos ? "S" + (sotanos - fl) : "P" + (fl - sotanos + 1);
                c.drawText(et, r.centerX(), r.centerY() + p.getTextSize() * 0.35f, p);
            }

            // rejilla
            float zonaX = m + anchoLista + m, zonaW = w - zonaX - m, zonaH = h - cabeza - 2 * m;
            float lado = Math.min(zonaW, zonaH);
            float gx = zonaX + (zonaW - lado) / 2, gy = cabeza + m + (zonaH - lado) / 2;
            marco.setBounds((int) (gx - 6 * d), (int) (gy - 6 * d), (int) (gx + lado + 6 * d), (int) (gy + lado + 6 * d));
            marco.draw(c);
            float celda = lado / 5f, hueco = Math.max(1, 2 * d), cuarto = (celda - 3 * hueco) / 2;
            for (int i = 0; i < 25; i++) {
                int k = f * 25 + i;
                int sala = salas[k] & 0xff;
                if (sala == 0xf) continue;
                float cx = gx + (i % 5) * celda + hueco, cy = gy + (i / 5) * celda + hueco;
                boolean aqui = f == pisoLink && i == celdaLink;
                for (int q = 0; q < 4; q++) {
                    if ((salas[200 + k] & (1 << q)) == 0) continue;
                    boolean visto = (salas[400 + k] & (1 << q)) != 0;
                    if (!visto && !mapa) continue;
                    p.setColor(visto ? (aqui ? 0xFF8CC0FF : 0xFF5A8CE0) : 0xFF2C3C60);
                    float qx = cx + (q & 1) * (cuarto + hueco), qy = cy + (q >> 1) * (cuarto + hueco);
                    c.drawRect(qx, qy, qx + cuarto, qy + cuarto, p);
                }
                int cofres = salas[600 + k];
                if (brujula && cofres > 0) {
                    float tam = Math.min(celda / 7f, 8 * d);
                    for (int j = 0; j < Math.min(cofres, 6); j++) {
                        float bx = cx + tam * 0.4f + (j % 3) * tam * 1.4f, by = cy + celda * 0.55f + (j / 3) * tam * 1.2f;
                        p.setColor(salas[800 + k] != 0 && j == 0 ? Ui.ORO_CLARO : 0xFFB07830);
                        c.drawRect(bx, by, bx + tam, by + tam * 0.8f, p);
                    }
                }
            }
            // jefe
            if (cab[9] == f) {
                int i = cab[10];
                float bx = gx + (i % 5) * celda + celda / 2, by = gy + (i / 5) * celda + celda / 2;
                p.setColor(lat > 0.5f ? 0xFFFF3030 : 0xFFFFFFFF);
                c.drawCircle(bx, by, Math.min(celda / 6f, 9 * d), p);
                p.setColor(Color.BLACK);
                float o = Math.min(celda / 18f, 3 * d);
                c.drawCircle(bx - o * 1.3f, by - o * 0.5f, o, p);
                c.drawCircle(bx + o * 1.3f, by - o * 0.5f, o, p);
            }
            // Link
            if (f == pisoLink && celdaLink >= 0) {
                float lx = gx + (celdaLink % 5) * celda + hueco + cab[7] / 512f * (celda - 2 * hueco);
                float ly = gy + (celdaLink / 5) * celda + hueco + cab[8] / 512f * (celda - 2 * hueco);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * d);
                p.setColor(Ui.ORO_CLARO);
                p.setAlpha((int) (120 + 135 * lat));
                c.drawCircle(lx, ly, (7 + 4 * lat) * d, p);
                p.setStyle(Paint.Style.FILL);
                p.setAlpha(255);
                p.setColor(Color.BLACK);
                c.drawCircle(lx, ly, 5.5f * d, p);
                p.setColor(0xFF3FBF4F);
                c.drawCircle(lx, ly, 4 * d, p);
            }
        }

        private static String nombrePiso(int f, int sotanos) {
            return f < sotanos ? "Sótano " + (sotanos - f) : "Piso " + (f - sotanos + 1);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getAction() != android.view.MotionEvent.ACTION_DOWN) return true;
            if (!barra.isEmpty() && barra.contains(e.getX(), e.getY())) {
                alternarEstilo(getContext());
                invalidate();
                return true;
            }
            if (estiloJuego(getContext())) {
                // tocar un piso lo enseña; el de Link vuelve a seguirle
                if (juegoEsc <= 0) return true;
                float ix = (e.getX() - dst.left) / juegoEsc, iy = (e.getY() - dst.top) / juegoEsc;
                for (int i = 0; i < Math.min(8, pisosJuego[0]); i++) {
                    int[] b = pisosJuego;
                    int o = 1 + i * 5;
                    if (ix >= b[o + 1] && ix < b[o + 3] && iy >= b[o + 2] && iy < b[o + 4]) {
                        pisoJuego = cab[5] >= 0 && b[o] == cab[5] - cab[2] ? -128 : b[o];
                        invalidate();
                        return true;
                    }
                }
                return true;
            }
            for (int i = 0; i < 8; i++) {
                RectF r = botonPiso[i];
                if (r != null && r.contains(e.getX(), e.getY())) {
                    pisoVisto = i == cab[5] ? -1 : i;   // el de Link vuelve a seguirle
                    invalidate();
                    return true;
                }
            }
            return true;
        }

        private static String piso(int f) {
            return f >= 0 ? "piso " + (f + 1) : "sótano " + (-f);
        }
    }
}
