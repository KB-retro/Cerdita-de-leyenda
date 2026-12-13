package es.kbretro.cerdita;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Botones en pantalla. Cada botón manda a SDL la tecla que el zelda3.ini asigna a ese botón de SNES
 * (Ajustes.prepararIni: Up, Down, Left, Right, Right Shift, Return, x, z, s, a, c, v), más ⟲ (m = rebobinar
 * mientras se mantiene). El menú del juego va en el botón flotante de Juego.
 *
 * Se pueden colocar a mano (pausa → «Colocar botones en pantalla»): cada grupo (cruceta, A B X Y, L, R,
 * SELECT y START, ⟲) se arrastra y cambia de tamaño (pellizcando o con − y +). Se guarda en botones.txt de la
 * carpeta de datos (un archivo propio: el proceso del juego no comparte las preferencias con el lanzador).
 */
final class Mando extends View {
    private static final int ARRIBA = 0, ABAJO = 1, IZQ = 2, DER = 3, SELECT = 4, START = 5, A = 6, B = 7, X = 8, Y = 9, L = 10, R = 11, MENU = 12, REBOBINAR = 13, N = 14;
    private static final int[] TECLA = {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_A,
        KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_M,
    };
    private static final String[] NOMBRE = { "", "", "", "", "SELECT", "START", "A", "B", "X", "Y", "L", "R", "MENÚ", "⟲" };
    private static final int[] COLOR = { 0, 0, 0, 0, 0, 0, 0xFFD94A4A, 0xFFE8C25A, 0xFF4A7BD9, 0xFF4AB06A, 0, 0, 0, 0 };

    // Grupos que se colocan juntos
    private static final int G_CRUZ = 0, G_ABXY = 1, G_L = 2, G_R = 3, G_SELSTART = 4, G_REB = 5, NG = 6;
    private static final int[] GRUPO = { G_CRUZ, G_CRUZ, G_CRUZ, G_CRUZ, G_SELSTART, G_SELSTART, G_ABXY, G_ABXY, G_ABXY, G_ABXY, G_L, G_R, -1, G_REB };
    private static final float ESCALA_MIN = 0.5f, ESCALA_MAX = 2.2f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF[] base = new RectF[N], zona = new RectF[N];
    private float baseCruzX, baseCruzY, baseCruzR, cruzX, cruzY, cruzR;
    private final float[] gx = new float[NG], gy = new float[NG], gs = new float[NG];   // desplazamiento (fracción) y escala
    private final RectF[] grupoBase = new RectF[NG];
    private int pulsados;          // máscara de botones pulsados ahora
    private final int vibrarDefecto;
    private int vibracion;   // 0 no, 1 suave, 2 media, 3 fuerte
    private static final String[] VIBRACION = { "No", "Suave", "Media", "Fuerte" };
    private final android.os.Vibrator vibrador;
    private final float escala, alfaDefecto;
    private float alfa;
    private static final int[] TRANSPARENCIAS = { 20, 30, 45, 60, 75, 90 };   // opacidad en %
    private final File archivo;

    // edición
    private boolean editando;
    private Runnable alTerminar;
    private int sel = -1, arrastre = -1;
    private float x0, y0, gx0, gy0, dist0, gs0;
    private final RectF bMenos = new RectF(), bMas = new RectF(), bAlfa = new RectF(), bVibrar = new RectF(), bRestablecer = new RectF(), bListo = new RectF();

    Mando(Context c) {
        super(c);
        vibracion = vibrarDefecto = Ajustes.vibrar(c) ? 2 : 0;
        vibrador = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        alfa = alfaDefecto = Ajustes.opacidad(c) / 100f;
        escala = Ajustes.tamano(c) / 100f;
        archivo = archivo(c);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        for (int g = 0; g < NG; g++) gs[g] = 1f;
        leer();
    }

    static File archivo(Context c) { return new File(Datos.carpeta(c), "botones.txt"); }

    private void leer() {
        if (!archivo.isFile()) return;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(archivo))) {
            for (int g = 0; g < NG; g++) {
                String l = r.readLine();
                if (l == null) break;
                String[] v = l.trim().split("\\s+");
                if (v.length < 3) continue;
                gx[g] = Float.parseFloat(v[0]);
                gy[g] = Float.parseFloat(v[1]);
                gs[g] = Math.max(ESCALA_MIN, Math.min(ESCALA_MAX, Float.parseFloat(v[2])));
            }
            String l = r.readLine();   // opacidad (0-1)
            if (l != null && !l.trim().isEmpty()) alfa = Math.max(0.1f, Math.min(1f, Float.parseFloat(l.trim())));
            l = r.readLine();          // vibración (0-3)
            if (l != null && !l.trim().isEmpty()) vibracion = Math.max(0, Math.min(3, Integer.parseInt(l.trim())));
        } catch (Exception e) {
            for (int g = 0; g < NG; g++) { gx[g] = gy[g] = 0; gs[g] = 1f; }
            alfa = alfaDefecto;
            vibracion = vibrarDefecto;
        }
    }

    private void guardar() {
        StringBuilder s = new StringBuilder();
        for (int g = 0; g < NG; g++) s.append(gx[g]).append(' ').append(gy[g]).append(' ').append(gs[g]).append('\n');
        s.append(alfa).append('\n');
        s.append(vibracion).append('\n');
        try (FileOutputStream f = new FileOutputStream(archivo)) {
            f.write(s.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) { }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float d = getResources().getDisplayMetrics().density * escala;
        float m = 24 * d;
        // cruceta
        baseCruzR = 70 * d;
        baseCruzX = m + baseCruzR;
        baseCruzY = h - m - baseCruzR;
        // A B X Y en rombo
        float br = 30 * d, sep = 56 * d;
        float cx = w - m - sep - br, cy = h - m - sep - br;
        base[A] = circ(cx + sep, cy, br);
        base[B] = circ(cx, cy + sep, br);
        base[X] = circ(cx, cy - sep, br);
        base[Y] = circ(cx - sep, cy, br);
        // L y R arriba
        float lw = 90 * d, lh = 40 * d;
        base[L] = new RectF(m, m, m + lw, m + lh);
        base[R] = new RectF(w - m - lw, m, w - m, m + lh);
        // Select y Start abajo en el centro
        float sw = 74 * d, sh = 28 * d, g = 12 * d;
        base[SELECT] = new RectF(w / 2f - g / 2 - sw, h - m - sh, w / 2f - g / 2, h - m);
        base[START] = new RectF(w / 2f + g / 2, h - m - sh, w / 2f + g / 2 + sw, h - m);
        // rebobinar arriba en el centro (el menú va en el botón flotante de Juego)
        base[MENU] = null;
        base[REBOBINAR] = new RectF(w / 2f - sh * 0.8f, m, w / 2f + sh * 0.8f, m + sh);
        // contorno de cada grupo sin mover
        for (int k = 0; k < NG; k++) grupoBase[k] = null;
        grupoBase[G_CRUZ] = new RectF(baseCruzX - baseCruzR, baseCruzY - baseCruzR, baseCruzX + baseCruzR, baseCruzY + baseCruzR);
        for (int b = SELECT; b < N; b++) {
            if (base[b] == null) continue;
            int k = GRUPO[b];
            if (grupoBase[k] == null) grupoBase[k] = new RectF(base[b]); else grupoBase[k].union(base[b]);
        }
        // panel de edición en el centro
        // (más pequeño si no cabe: pantallas 4:3 pequeñas)
        // dos filas: − + Opacidad Vibración / Restablecer Listo
        float u = Math.min(d / escala, w * 0.94f / (6 * 64 + 3 * 10));
        float bw = 64 * u, bh = 40 * u, gap = 10 * u;
        float total = 6 * bw + 3 * gap;
        float px = (w - total) / 2f, py = h / 2f - bh - gap / 2;
        bMenos.set(px, py, px + bw, py + bh); px += bw + gap;
        bMas.set(px, py, px + bw, py + bh); px += bw + gap;
        bAlfa.set(px, py, px + bw * 2, py + bh); px += bw * 2 + gap;
        bVibrar.set(px, py, px + bw * 2, py + bh);
        px = (w - (4 * bw + gap)) / 2f; py += bh + gap;
        bRestablecer.set(px, py, px + bw * 2, py + bh); px += bw * 2 + gap;
        bListo.set(px, py, px + bw * 2, py + bh);
        colocar();
    }

    /** Aplica el desplazamiento y la escala de cada grupo, sin salirse de la pantalla. */
    private void colocar() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || grupoBase[G_CRUZ] == null) return;
        for (int k = 0; k < NG; k++) {
            RectF gb = grupoBase[k];
            if (gb == null) continue;
            float s = gs[k];
            float hw = gb.width() * s / 2, hh = gb.height() * s / 2;
            float cx = gb.centerX() + gx[k] * w, cy = gb.centerY() + gy[k] * h;
            // dentro de la pantalla
            float ncx = Math.max(hw, Math.min(w - hw, cx)), ncy = Math.max(hh, Math.min(h - hh, cy));
            gx[k] = (ncx - gb.centerX()) / w;
            gy[k] = (ncy - gb.centerY()) / h;
        }
        RectF gc = grupoBase[G_CRUZ];
        float s = gs[G_CRUZ];
        cruzX = (baseCruzX - gc.centerX()) * s + gc.centerX() + gx[G_CRUZ] * w;
        cruzY = (baseCruzY - gc.centerY()) * s + gc.centerY() + gy[G_CRUZ] * h;
        cruzR = baseCruzR * s;
        for (int b = SELECT; b < N; b++) {
            RectF r = base[b];
            if (r == null) { zona[b] = null; continue; }
            int k = GRUPO[b];
            RectF gb = grupoBase[k];
            float sk = gs[k], cx = gb.centerX() + gx[k] * w, cy = gb.centerY() + gy[k] * h;
            zona[b] = new RectF((r.left - gb.centerX()) * sk + cx, (r.top - gb.centerY()) * sk + cy,
                                (r.right - gb.centerX()) * sk + cx, (r.bottom - gb.centerY()) * sk + cy);
        }
    }

    /** Contorno de un grupo tal como está ahora. */
    private RectF contorno(int k) {
        if (k == G_CRUZ) return new RectF(cruzX - cruzR, cruzY - cruzR, cruzX + cruzR, cruzY + cruzR);
        RectF r = null;
        for (int b = SELECT; b < N; b++)
            if (zona[b] != null && GRUPO[b] == k) { if (r == null) r = new RectF(zona[b]); else r.union(zona[b]); }
        return r;
    }

    private static RectF circ(float x, float y, float r) { return new RectF(x - r, y - r, x + r, y + r); }

    // ------------------------------------------------------------------ edición

    boolean editando() { return editando; }

    /** Modo de colocar los botones; al pulsar «Listo» (o Atrás: terminarEdicion) se guarda y se llama a fin. */
    void editar(Runnable fin) {
        soltarTodo();
        editando = true;
        alTerminar = fin;
        sel = -1;
        arrastre = -1;
        setVisibility(VISIBLE);
        invalidate();
    }

    void terminarEdicion() {
        if (!editando) return;
        editando = false;
        arrastre = -1;
        guardar();
        invalidate();
        Runnable r = alTerminar;
        alTerminar = null;
        if (r != null) r.run();
    }

    private void cambiarTamano(float factor) {
        if (sel < 0) return;
        gs[sel] = Math.max(ESCALA_MIN, Math.min(ESCALA_MAX, gs[sel] * factor));
        colocar();
        invalidate();
    }

    private boolean tocarEdicion(MotionEvent e) {
        int act = e.getActionMasked();
        int w = getWidth(), h = getHeight();
        switch (act) {
            case MotionEvent.ACTION_DOWN: {
                float x = e.getX(), y = e.getY();
                if (bListo.contains(x, y)) { terminarEdicion(); return true; }
                if (bAlfa.contains(x, y)) {
                    int ahora = Math.round(alfa * 100), sig = TRANSPARENCIAS[0];
                    for (int t : TRANSPARENCIAS) if (t > ahora) { sig = t; break; }
                    alfa = sig / 100f;
                    invalidate(); return true;
                }
                if (bVibrar.contains(x, y)) {
                    vibracion = (vibracion + 1) % 4;
                    vibrar();   // se nota al momento
                    invalidate(); return true;
                }
                if (bRestablecer.contains(x, y)) {
                    for (int g = 0; g < NG; g++) { gx[g] = gy[g] = 0; gs[g] = 1f; }
                    alfa = alfaDefecto;
                    vibracion = vibrarDefecto;
                    colocar(); invalidate(); return true;
                }
                if (bMenos.contains(x, y)) { cambiarTamano(1 / 1.12f); return true; }
                if (bMas.contains(x, y)) { cambiarTamano(1.12f); return true; }
                arrastre = -1;
                float holgura = 12 * getResources().getDisplayMetrics().density;
                for (int k = 0; k < NG; k++) {
                    RectF r = contorno(k);
                    if (r != null && x >= r.left - holgura && x <= r.right + holgura && y >= r.top - holgura && y <= r.bottom + holgura) {
                        arrastre = sel = k;
                        break;
                    }
                }
                x0 = x; y0 = y;
                if (arrastre >= 0) { gx0 = gx[arrastre]; gy0 = gy[arrastre]; }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (arrastre >= 0 && e.getPointerCount() >= 2) {
                    dist0 = distancia(e);
                    gs0 = gs[arrastre];
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (arrastre < 0) return true;
                if (e.getPointerCount() >= 2 && dist0 > 0) {
                    gs[arrastre] = Math.max(ESCALA_MIN, Math.min(ESCALA_MAX, gs0 * distancia(e) / dist0));
                } else {
                    gx[arrastre] = gx0 + (e.getX() - x0) / w;
                    gy[arrastre] = gy0 + (e.getY() - y0) / h;
                }
                colocar();
                invalidate();
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                // queda un dedo: sigue arrastrando desde donde está ahora
                if (arrastre >= 0) {
                    int queda = e.getActionIndex() == 0 ? 1 : 0;
                    x0 = e.getX(queda); y0 = e.getY(queda);
                    gx0 = gx[arrastre]; gy0 = gy[arrastre];
                }
                dist0 = 0;
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                arrastre = -1;
                dist0 = 0;
                return true;
        }
        return true;
    }

    private static float distancia(MotionEvent e) {
        return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
    }

    // ------------------------------------------------------------------ juego

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (editando) return tocarEdicion(e);
        int act = e.getActionMasked();
        int nuevo = 0;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) && i == e.getActionIndex()) continue;
            if (act == MotionEvent.ACTION_CANCEL) break;
            nuevo |= botonesEn(e.getX(i), e.getY(i));
        }
        aplicar(nuevo);
        return true;
    }

    /** Botones bajo un dedo (con margen para no tener que acertar al píxel). */
    private int botonesEn(float x, float y) {
        float dx = x - cruzX, dy = y - cruzY;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < cruzR * 1.5f && dist > cruzR * 0.18f) {
            // 8 direcciones: sectores de 45°
            double ang = Math.toDegrees(Math.atan2(-dy, dx));
            if (ang < 0) ang += 360;
            int s = (int) Math.round(ang / 45) % 8;
            int[] dirs = { 1 << DER, (1 << DER) | (1 << ARRIBA), 1 << ARRIBA, (1 << ARRIBA) | (1 << IZQ),
                           1 << IZQ, (1 << IZQ) | (1 << ABAJO), 1 << ABAJO, (1 << ABAJO) | (1 << DER) };
            return dirs[s];
        }
        int r = 0;
        float holgura = 10 * getResources().getDisplayMetrics().density;
        for (int b = SELECT; b < N; b++) {
            RectF z = zona[b];
            if (z == null) continue;
            if (x >= z.left - holgura && x <= z.right + holgura && y >= z.top - holgura && y <= z.bottom + holgura) r |= 1 << b;
        }
        // Entre dos botones de acción a la vez (p. ej. B+Y), se pulsan ambos
        return r;
    }

    private void aplicar(int nuevo) {
        int cambio = nuevo ^ pulsados;
        if (cambio == 0) return;
        for (int b = 0; b < N; b++) {
            if ((cambio & (1 << b)) == 0) continue;
            if ((nuevo & (1 << b)) != 0) SDLActivity.onNativeKeyDown(TECLA[b]);
            else SDLActivity.onNativeKeyUp(TECLA[b]);
        }
        if ((nuevo & ~pulsados) != 0) vibrar();
        pulsados = nuevo;
        invalidate();
    }

    void soltarTodo() { aplicar(0); }

    /** Toque al pulsar un botón, con la fuerza elegida en el editor. */
    private void vibrar() {
        if (vibracion == 0) return;
        if (vibrador == null || !vibrador.hasVibrator()) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            return;
        }
        int ms = vibracion == 1 ? 8 : vibracion == 2 ? 14 : 24;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                int amp = vibracion == 1 ? 70 : vibracion == 2 ? 150 : 255;
                vibrador.vibrate(android.os.VibrationEffect.createOneShot(ms, vibrador.hasAmplitudeControl() ? amp
                    : android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrador.vibrate(ms);
            }
        } catch (RuntimeException ignored) { }
    }

    /** Pulsa y suelta una tecla (para el menú rápido). */
    static void pulsar(int tecla) {
        SDLActivity.onNativeKeyDown(tecla);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> SDLActivity.onNativeKeyUp(tecla), 80);
    }

    // ------------------------------------------------------------------ dibujo

    private final RectF tmp = new RectF();

    @Override protected void onDraw(Canvas c) {
        float d0 = getResources().getDisplayMetrics().density;
        float d = d0 * escala;
        int a = (int) (255 * alfa);   // también al colocarlos: se ve la transparencia elegida
        if (editando) c.drawColor(0x66000000);
        p.setPathEffect(null);
        // cruceta
        float dc = d * gs[G_CRUZ];
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x202020);
        p.setAlpha(a * 3 / 4);
        c.drawCircle(cruzX, cruzY, cruzR, p);
        float bw = cruzR * 0.36f;
        for (int dir = 0; dir < 4; dir++) {
            boolean on = (pulsados & (1 << dir)) != 0;
            p.setColor(on ? 0xE8C25A : 0xDDDDDD);
            p.setAlpha(on ? Math.min(255, a + 80) : a);
            switch (dir) {
                case ARRIBA: tmp.set(cruzX - bw / 2, cruzY - cruzR * 0.85f, cruzX + bw / 2, cruzY - bw / 2); break;
                case ABAJO: tmp.set(cruzX - bw / 2, cruzY + bw / 2, cruzX + bw / 2, cruzY + cruzR * 0.85f); break;
                case IZQ: tmp.set(cruzX - cruzR * 0.85f, cruzY - bw / 2, cruzX - bw / 2, cruzY + bw / 2); break;
                default: tmp.set(cruzX + bw / 2, cruzY - bw / 2, cruzX + cruzR * 0.85f, cruzY + bw / 2); break;
            }
            c.drawRoundRect(tmp, 6 * dc, 6 * dc, p);
        }
        p.setColor(0xDDDDDD);
        p.setAlpha(a);
        c.drawRect(cruzX - bw / 2, cruzY - bw / 2, cruzX + bw / 2, cruzY + bw / 2, p);
        // botones
        for (int b = SELECT; b < N; b++) {
            RectF z = zona[b];
            if (z == null) continue;
            float db = d * gs[GRUPO[b]];
            boolean on = (pulsados & (1 << b)) != 0;
            int col = COLOR[b] != 0 ? COLOR[b] : 0xFFDDDDDD;
            p.setColor(col);
            p.setAlpha(on ? Math.min(255, a + 100) : a);
            if (b >= A && b <= Y) c.drawOval(z, p);
            else c.drawRoundRect(z, z.height() / 2, z.height() / 2, p);
            p.setColor(0xFF101010);
            p.setAlpha(Math.min(255, a + 60));
            p.setTextSize((b >= A && b <= Y ? 22 : b == L || b == R ? 18 : b == REBOBINAR ? 18 : 12) * db);
            c.drawText(NOMBRE[b], z.centerX(), z.centerY() - (p.descent() + p.ascent()) / 2, p);
        }
        if (editando) dibujarEdicion(c, d0);
    }

    private void dibujarEdicion(Canvas c, float d) {
        // contorno de cada grupo; el elegido en oro
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * d);
        p.setPathEffect(new DashPathEffect(new float[] { 8 * d, 6 * d }, 0));
        for (int k = 0; k < NG; k++) {
            RectF r = contorno(k);
            if (r == null) continue;
            p.setColor(k == sel ? Ui.ORO : 0xCCFFFFFF);
            tmp.set(r.left - 6 * d, r.top - 6 * d, r.right + 6 * d, r.bottom + 6 * d);
            c.drawRoundRect(tmp, 10 * d, 10 * d, p);
        }
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        // ayuda y botones del panel
        p.setColor(Ui.CREMA);
        String ayuda = "Arrastra cada grupo · pellizca o usa − y + para el tamaño";
        p.setTextSize(14 * d);
        float ancho = p.measureText(ayuda);
        if (ancho > getWidth() * 0.95f) p.setTextSize(14 * d * getWidth() * 0.95f / ancho);
        p.setShadowLayer(2 * d, 0, d, 0xFF000000);
        c.drawText(ayuda, getWidth() / 2f, bMenos.top - 16 * d, p);
        p.clearShadowLayer();
        boton(c, bMenos, "−", sel >= 0, d);
        boton(c, bMas, "+", sel >= 0, d);
        boton(c, bAlfa, "Opacidad " + Math.round(alfa * 100) + " %", true, d);
        boton(c, bVibrar, "Vibración: " + VIBRACION[vibracion], true, d);
        boton(c, bRestablecer, "Restablecer", true, d);
        boton(c, bListo, "Listo", true, d);
    }

    private void boton(Canvas c, RectF r, String t, boolean activo, float d) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xF0101C44);
        c.drawRoundRect(r, 10 * d, 10 * d, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * d);
        p.setColor(Ui.ORO);
        c.drawRoundRect(r, 10 * d, 10 * d, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(activo ? Ui.ORO_CLARO : 0xFF707890);
        p.setTextSize(r.height() * (t.length() == 1 ? 0.6f : 0.38f));
        float ancho = p.measureText(t);
        if (ancho > r.width() * 0.88f) p.setTextSize(p.getTextSize() * r.width() * 0.88f / ancho);
        c.drawText(t, r.centerX(), r.centerY() - (p.descent() + p.ascent()) / 2, p);
    }
}
