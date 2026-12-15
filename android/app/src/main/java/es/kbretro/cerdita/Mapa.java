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
 * mazmorra enseña el mapa moderno de Zelda3 HD (su página Mapa, la del botón X) con los cofres que quedan
 * (con la brújula); tocando un piso se ve ese piso. Idea de samyost1/zelda3-android (código propio);
 * los datos de mazmorras y objetivos, adaptados de Dj0-ops/Zelda3-3dsport (MIT).
 */
final class Mapa {
    private Mapa() {}

    static native boolean nativeImagen(int oscuro, int[] pixeles);
    static native void nativeEstado(int[] estado);
    static native int nativeObjetivos(int[] salida);
    static native int nativePendientes(int oscuro, int[] salida);
    static native boolean nativeMazmorra(int[] cab, byte[] salas);
    static native int nativeMapaJuego(int[] pixeles, int sitio, int piso, boolean cofres, int[] pisos);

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

    /** Cofres en el mapa de la mazmorra: se ocultan con su botón (archivo sin_cofres). */
    static File sinCofres(Context c) { return new File(Datos.carpeta(c), "sin_cofres"); }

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
        private int ultMazmorra = -1;
        private boolean mazmorraVista;                  // lo último dibujado es el mapa de la mazmorra
        private final android.graphics.Path forma = new android.graphics.Path();
        private int[] juegoPx;                          // el mapa del juego (lo dibuja el hilo del juego)
        private Bitmap juegoBm;
        private final Paint suave = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final int[] pisosJuego = new int[41];   // botones de los pisos en la imagen del juego
        private int pisoJuego = -128;                   // piso elegido tocando en el del juego (-128: el de Link)
        private float juegoEsc;                         // imagen del juego → pantalla
        private Boolean cofres;                         // se ven los cofres (sin leer: null)
        private final RectF botonCofres = new RectF();  // arriba a la derecha del mapa, con la brújula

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
            mazmorraVista = enMazmorra;
            juegoEsc = 0;
            if (enMazmorra) {
                // el mapa moderno de Zelda3 HD (su página Mapa), con los cofres que quedan
                if (!dibujarMapaJuego(c, w, h, d)) {
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setColor(Ui.GRIS);
                    p.setTextSize(14 * d);
                    c.drawText("Cargando el mapa…", w / 2f, h / 2f, p);
                }
                postInvalidateDelayed(66);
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
            if (cab[0] != ultMazmorra) { ultMazmorra = cab[0]; pisoJuego = -128; }
            if (cofres == null) cofres = !sinCofres(getContext()).exists();
            try { r = nativeMapaJuego(juegoPx, Math.min(sw, 0xffff) | Math.min(sh, 0x7fff) << 16, pisoJuego, cofres, pisosJuego); }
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
            // botón de los cofres (solo con la brújula, que es cuando salen)
            botonCofres.setEmpty();
            if (cab[4] != 0) {
                float lado = 40 * d;
                botonCofres.set(dst.right - lado - 4 * d, dst.top + 4 * d, dst.right - 4 * d, dst.top + 4 * d + lado);
                dibujarBotonCofres(c, botonCofres, d, cofres);
            }
            return true;
        }

        private static final String[] COFRE = {
            "..OOOOOOO..", ".OTHHHHHTO.", "OTLLLLLLLTO", "OTLLLLLLLTO", "OTTTTKTTTTO",
            "OTWWKkKWWTO", "OTWWKKKWWTO", "OTWWWWWWWTO", "OTTTTTTTTTO", ".OOOOOOOOO.",
        };

        /** Botón redondo con el cofre de madera del mapa; apagado y tachado si están ocultos. */
        private void dibujarBotonCofres(Canvas c, RectF r, float d, boolean on) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? 0xE0182040 : 0xE0101018);
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setColor(on ? Ui.ORO : 0xFF5A5A66);
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, p);
            p.setStyle(Paint.Style.FILL);
            float px = Math.max(1, (float) Math.floor(r.width() * 0.6f / 11));
            float x0 = r.centerX() - px * 11 / 2, y0 = r.centerY() - px * 10 / 2;
            for (int fila = 0; fila < 10; fila++)
                for (int k = 0; k < 11; k++) {
                    int col;
                    switch (COFRE[fila].charAt(k)) {
                        case 'O': case 'k': col = 0xFF1A0E06; break;
                        case 'L': col = 0xFFB4703A; break;
                        case 'H': col = 0xFFD89050; break;
                        case 'W': col = 0xFF8E5428; break;
                        case 'T': col = 0xFFF0C048; break;
                        case 'K': col = 0xFFFFF0B0; break;
                        default: continue;
                    }
                    p.setColor(on ? col : (0xFF000000 | ((col >> 17 & 0x7f) * 0x10101 & 0x7f7f7f)));
                    c.drawRect(x0 + k * px, y0 + fila * px, x0 + (k + 1) * px, y0 + (fila + 1) * px, p);
                }
            if (!on) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0xFFE04848);
                float k = r.width() * 0.28f;
                c.drawLine(r.centerX() - k, r.centerY() + k, r.centerX() + k, r.centerY() - k, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(Paint.Style.FILL);
            }
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getAction() != android.view.MotionEvent.ACTION_DOWN || !mazmorraVista || juegoEsc <= 0) return true;
            // el botón de los cofres (con un poco de margen para el dedo)
            if (!botonCofres.isEmpty()) {
                RectF t = new RectF(botonCofres);
                t.inset(-8 * getResources().getDisplayMetrics().density, -8 * getResources().getDisplayMetrics().density);
                if (t.contains(e.getX(), e.getY())) {
                    cofres = !(cofres == null || cofres);
                    File f = sinCofres(getContext());
                    try { if (cofres) f.delete(); else f.createNewFile(); } catch (java.io.IOException ignored) { }
                    invalidate();
                    return true;
                }
            }
            // en la mazmorra, tocar un piso lo enseña; el de Link vuelve a seguirle
            float ix = (e.getX() - dst.left) / juegoEsc, iy = (e.getY() - dst.top) / juegoEsc;
            int[] b = pisosJuego;
            for (int i = 0; i < Math.min(8, b[0]); i++) {
                int o = 1 + i * 5;
                if (ix >= b[o + 1] && ix < b[o + 3] && iy >= b[o + 2] && iy < b[o + 4]) {
                    pisoJuego = cab[5] >= 0 && b[o] == cab[5] - cab[2] ? -128 : b[o];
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
