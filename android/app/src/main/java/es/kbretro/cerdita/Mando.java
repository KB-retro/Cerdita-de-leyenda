package es.kbretro.cerdita;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

/**
 * Botones en pantalla. Cada botón manda a SDL la tecla que el zelda3.ini asigna a ese botón de SNES
 * (Ajustes.prepararIni: Up, Down, Left, Right, Right Shift, Return, x, z, s, a, c, v), más MENÚ
 * (Escape = menú de opciones de Zelda3 HD) y ⟲ (m = rebobinar mientras se mantiene).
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

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF[] zona = new RectF[N];
    private float cruzX, cruzY, cruzR;
    private int pulsados;          // máscara de botones pulsados ahora
    private final boolean vibrar;
    private final float alfa, escala;

    Mando(Context c) {
        super(c);
        vibrar = Ajustes.vibrar(c);
        alfa = Ajustes.opacidad(c) / 100f;
        escala = Ajustes.tamano(c) / 100f;
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float d = getResources().getDisplayMetrics().density * escala;
        float m = 24 * d;
        // cruceta
        cruzR = 70 * d;
        cruzX = m + cruzR;
        cruzY = h - m - cruzR;
        // A B X Y en rombo
        float br = 30 * d, sep = 56 * d;
        float cx = w - m - sep - br, cy = h - m - sep - br;
        zona[A] = circ(cx + sep, cy, br);
        zona[B] = circ(cx, cy + sep, br);
        zona[X] = circ(cx, cy - sep, br);
        zona[Y] = circ(cx - sep, cy, br);
        // L y R arriba
        float lw = 90 * d, lh = 40 * d;
        zona[L] = new RectF(m, m, m + lw, m + lh);
        zona[R] = new RectF(w - m - lw, m, w - m, m + lh);
        // Select y Start abajo en el centro
        float sw = 74 * d, sh = 28 * d, g = 12 * d;
        zona[SELECT] = new RectF(w / 2f - g / 2 - sw, h - m - sh, w / 2f - g / 2, h - m);
        zona[START] = new RectF(w / 2f + g / 2, h - m - sh, w / 2f + g / 2 + sw, h - m);
        // MENÚ y rebobinar arriba en el centro
        zona[MENU] = new RectF(w / 2f - g / 2 - sw, m, w / 2f - g / 2, m + sh);
        zona[REBOBINAR] = new RectF(w / 2f + g / 2, m, w / 2f + g / 2 + sh * 1.6f, m + sh);
    }

    private static RectF circ(float x, float y, float r) { return new RectF(x - r, y - r, x + r, y + r); }

    @Override public boolean onTouchEvent(MotionEvent e) {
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
        if (vibrar && (nuevo & ~pulsados) != 0) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        pulsados = nuevo;
        invalidate();
    }

    void soltarTodo() { aplicar(0); }

    /** Pulsa y suelta una tecla (para el menú rápido). */
    static void pulsar(int tecla) {
        SDLActivity.onNativeKeyDown(tecla);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> SDLActivity.onNativeKeyUp(tecla), 80);
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density * escala;
        int a = (int) (255 * alfa);
        // cruceta
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x202020);
        p.setAlpha(a * 3 / 4);
        c.drawCircle(cruzX, cruzY, cruzR, p);
        float bw = cruzR * 0.36f;
        for (int dir = 0; dir < 4; dir++) {
            boolean on = (pulsados & (1 << dir)) != 0;
            p.setColor(on ? 0xE8C25A : 0xDDDDDD);
            p.setAlpha(on ? Math.min(255, a + 80) : a);
            RectF r;
            switch (dir) {
                case ARRIBA: r = new RectF(cruzX - bw / 2, cruzY - cruzR * 0.85f, cruzX + bw / 2, cruzY - bw / 2); break;
                case ABAJO: r = new RectF(cruzX - bw / 2, cruzY + bw / 2, cruzX + bw / 2, cruzY + cruzR * 0.85f); break;
                case IZQ: r = new RectF(cruzX - cruzR * 0.85f, cruzY - bw / 2, cruzX - bw / 2, cruzY + bw / 2); break;
                default: r = new RectF(cruzX + bw / 2, cruzY - bw / 2, cruzX + cruzR * 0.85f, cruzY + bw / 2); break;
            }
            c.drawRoundRect(r, 6 * d, 6 * d, p);
        }
        p.setColor(0xDDDDDD);
        p.setAlpha(a);
        c.drawRect(cruzX - bw / 2, cruzY - bw / 2, cruzX + bw / 2, cruzY + bw / 2, p);
        // botones
        for (int b = SELECT; b < N; b++) {
            RectF z = zona[b];
            if (z == null) continue;
            boolean on = (pulsados & (1 << b)) != 0;
            int col = COLOR[b] != 0 ? COLOR[b] : 0xFFDDDDDD;
            p.setColor(col);
            p.setAlpha(on ? Math.min(255, a + 100) : a);
            if (b >= A && b <= Y) c.drawOval(z, p);
            else c.drawRoundRect(z, z.height() / 2, z.height() / 2, p);
            p.setColor(0xFF101010);
            p.setAlpha(Math.min(255, a + 60));
            p.setTextSize((b >= A && b <= Y ? 22 : b == L || b == R ? 18 : b == REBOBINAR ? 18 : 12) * d);
            c.drawText(NOMBRE[b], z.centerX(), z.centerY() - (p.descent() + p.ascent()) / 2, p);
        }
    }
}
