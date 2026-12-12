package es.kbretro.cerdita;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Random;

/**
 * Fondo del lanzador en pixel art, dibujado desde cero píxel a píxel (nada sale de imágenes): un claro del
 * bosque con rayos de luz que bajan entre las copas, ruinas con arcos, una espada clavada en un pedestal de
 * piedra, matorrales delante y el título con letras de píxel.
 *
 * Se pinta a unos 180 píxeles de alto con una paleta corta y tramado ordenado, y se amplía a la pantalla
 * sin suavizar (píxeles enteros). Tres capas (fondo, medio, delante) se desplazan píxel a píxel a distinta
 * velocidad; encima se animan los rayos, destellos junto a la espada, el brillo que recorre la hoja,
 * luciérnagas y hojas que caen. Se adapta a 4:3, 16:9 o más ancho.
 *
 * Si el APK trae tus fondos (assets/arte/fondo_panoramico.* y fondo_cuadrado.*, de tools/preparar_arte.py;
 * no se versionan), se usa el que mejor encaja con la pantalla, con una respiración lenta (zoom y paneo) y
 * por encima, en píxeles, destellos junto a la espada, luciérnagas, hojas y el título.
 */
final class Fondo extends View {
    private static final int ALTO = 180, MARGEN = 12;
    private static final int[][] BAYER = { { 0, 8, 2, 10 }, { 12, 4, 14, 6 }, { 3, 11, 1, 9 }, { 15, 7, 13, 5 } };

    // ---- paleta
    private static final int[] NIEBLA = { 0x0B201B, 0x10291F, 0x163627, 0x1D4431, 0x26544A, 0x2F6658, 0x3D7A66 };
    private static final int[] COPA = { 0x0C1F16, 0x12301F, 0x1A4229, 0x245733, 0x2F6E3D, 0x438A47, 0x63A653, 0x8CC264 };
    private static final int[] HIERBA = { 0x1E4123, 0x28542A, 0x346B32, 0x45843A, 0x5C9C43, 0x7AB44E, 0x9CCB5E };
    private static final int[] PIEDRA = { 0x2E332F, 0x434A44, 0x5A625A, 0x737C71, 0x8E978A, 0xAAB2A3, 0xC6CCBC };
    private static final int[] CAMINO = { 0x6E6649, 0x8A8160, 0xA59C78, 0xBFB690, 0xD6CEA8 };
    private static final int[] CORTEZA = { 0x22170F, 0x352418, 0x4C3522, 0x664A30, 0x80613F };
    private static final int[] MUSGO = { 0x3C6A2C, 0x52863A, 0x6EA247 };
    private static final int LUZ = 0xF4F0B4, CONTORNO = 0x141A30;
    private static final int[] HOJA_ESPADA = { 0xF2F7FA, 0xD2DCE6, 0xA6B4C6, 0x7A889E };
    private static final int[] AZUL = { 0x232C70, 0x34419E, 0x4C5DC8, 0x7586E6 };
    private static final int ORO = 0xE8B43A, ORO_CLARO = 0xFFE27A, VERDE_PUNO = 0x3E8A5A;

    private int w, h, escala, lw;              // tamaño en píxeles de arte, escala y ancho de capa
    private int[] lejos, medio, cerca, cuadro, titulo, espadaCapa;
    private int tituloW, tituloH, tituloX, tituloY;
    private Bitmap bmp;
    private final Paint pinta = new Paint();
    private final Rect dst = new Rect();
    private final long inicio = System.nanoTime();
    private boolean activo = true;
    // fondo de imagen (tus fondos) y su paint con suavizado
    private Bitmap imagen;
    private final Paint suave = new Paint(Paint.FILTER_BITMAP_FLAG);
    private int pantW, pantH;

    // espada (en coordenadas de la capa media)
    private int espX, espArriba, espAbajo, pedY;
    // rayos de luz: índice de píxel del cuadro, fuerza y número de rayo
    private int[] rayoPix;
    private float[] rayoFuerza;
    private byte[] rayoId;
    private int rayos;
    // partículas
    private final float[] lucX = new float[26], lucY = new float[26], lucF = new float[26];
    private final float[] hojX = new float[26], hojY = new float[26], hojF = new float[26];

    Fondo(Context c) {
        super(c);
        setFocusable(false);
        setClickable(false);
        pinta.setFilterBitmap(false);
        pinta.setAntiAlias(false);
        pinta.setDither(false);
    }

    void setActivo(boolean a) { activo = a; if (a) invalidate(); }

    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (v == VISIBLE) invalidate();
    }

    // ------------------------------------------------------------------ utilidades de dibujo

    private static boolean umbral(int x, int y, float v) { return v * 16f > BAYER[y & 3][x & 3] + 0.5f; }

    /** Color de una rampa para un valor 0..1, con tramado ordenado entre dos tonos. */
    private static int rampa(int[] r, float v, int x, int y) {
        if (v <= 0) return r[0];
        if (v >= 1) return r[r.length - 1];
        float f = v * (r.length - 1);
        int i = (int) f;
        return umbral(x, y, f - i) ? r[Math.min(i + 1, r.length - 1)] : r[i];
    }

    private void pon(int[] b, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < lw && y < h) b[y * lw + x] = 0xFF000000 | c;
    }

    private static int mezcla(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    /** Mancha redonda sombreada (luz arriba a la izquierda): copas, matorrales, rocas. */
    private void bola(int[] b, float cx, float cy, float r, int[] ramp, float luz, float sombra) {
        for (int y = (int) (cy - r); y <= cy + r; y++)
            for (int x = (int) (cx - r); x <= cx + r; x++) {
                float dx = (x - cx) / r, dy = (y - cy) / r, d = dx * dx + dy * dy;
                // borde irregular, como hojas
                float borde = 1f - 0.18f * (float) Math.sin((x * 1.7f + y * 2.3f) + cx);
                if (d > borde) continue;
                float v = sombra + (luz - sombra) * (0.5f - 0.5f * (dx * 0.7f + dy * 0.9f)) - d * 0.15f;
                pon(b, x, y, rampa(ramp, v, x, y));
            }
    }

    // ------------------------------------------------------------------ escena

    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        if (nw == 0 || nh == 0) return;
        escala = Math.max(1, Math.round(nh / (float) ALTO));
        h = (nh + escala - 1) / escala;
        w = (nw + escala - 1) / escala;
        lw = w + 2 * MARGEN;
        lejos = new int[lw * h];
        medio = new int[lw * h];
        cerca = new int[lw * h];
        cuadro = new int[w * h];
        bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        dst.set(0, 0, w * escala, h * escala);
        pantW = nw; pantH = nh;
        prepararTitulo();
        imagen = cargarImagen(nw / (float) nh);
        Random p = new Random(5);
        for (int i = 0; i < lucX.length; i++) { lucX[i] = p.nextFloat(); lucY[i] = 0.25f + p.nextFloat() * 0.7f; lucF[i] = p.nextFloat() * 6.28f; }
        for (int i = 0; i < hojX.length; i++) { hojX[i] = p.nextFloat(); hojY[i] = p.nextFloat(); hojF[i] = p.nextFloat() * 6.28f; }
        if (imagen != null) {
            // la espada de tus fondos está en el centro, de un 36 % a un 74 % de la altura de la imagen
            float esc = Math.max(nw / (float) imagen.getWidth(), nh / (float) imagen.getHeight());
            espX = MARGEN + w / 2;
            espArriba = Math.round((nh / 2f + (0.36f - 0.5f) * imagen.getHeight() * esc) / escala);
            espAbajo = Math.round((nh / 2f + (0.74f - 0.5f) * imagen.getHeight() * esc) / escala);
            return;
        }
        Random r = new Random(1991);
        // espada en el centro, debajo del título
        int cx = MARGEN + w / 2;
        espX = cx;
        int g = Math.max(Math.round(h * 0.25f), tituloY + tituloH + 27);
        pedY = Math.min(Math.round(h * 0.86f), Math.max(Math.round(h * 0.70f), g + 75));
        int suelo = Math.round(h * 0.55f);
        capaLejos(r, cx, suelo);
        capaMedia(r, cx, suelo);
        capaCerca(r, cx);
        prepararRayos(cx - MARGEN);
    }

    /** Tu fondo del APK: el cuadrado (4:3) para pantallas estrechas, el panorámico para las anchas. */
    private Bitmap cargarImagen(float proporcion) {
        String[] archivos;
        try { archivos = getContext().getAssets().list("arte"); } catch (Exception e) { return null; }
        if (archivos == null) return null;
        String ancho = null, cuadrado = null;
        for (String a : archivos) {
            if (a.startsWith("fondo_panoramico")) ancho = a;
            else if (a.startsWith("fondo_cuadrado")) cuadrado = a;
        }
        String elegido = proporcion < 1.55f ? (cuadrado != null ? cuadrado : ancho) : (ancho != null ? ancho : cuadrado);
        if (elegido == null) return null;
        try (InputStream in = getContext().getAssets().open("arte/" + elegido)) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    private void capaLejos(Random r, int cx, int suelo) {
        int[] b = lejos;
        float luzY = h * 0.22f;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < lw; x++) {
                float v = y < suelo ? 0.08f + 0.62f * y / suelo : 0.70f - 0.45f * (y - suelo) / (float) (h - suelo);
                float dx = (x - cx) / (w * 0.42f), dy = (y - luzY) / (h * 0.6f);
                v += 0.38f * Math.max(0f, 1f - (float) Math.sqrt(dx * dx + dy * dy));
                b[y * lw + x] = 0xFF000000 | rampa(NIEBLA, v, x, y);
            }
        // troncos lejanos en tres planos (los más lejanos más claros por la niebla)
        int[][] tono = { { 0x3D7A66, 0x4A8872 }, { 0x2A5E50, 0x356D5D }, { 0x1A3F33, 0x24503F } };
        for (int k = 0; k < 3; k++) {
            int n = 22 - k * 6;
            for (int i = 0; i < n; i++) {
                int x = r.nextInt(lw), ancho = 2 + k * 2 + r.nextInt(2);
                if (Math.abs(x - cx) < w * 0.07f && k < 2) continue;
                int fin = suelo + k * 4 + r.nextInt(4);
                for (int y = 0; y < fin; y++)
                    for (int j = 0; j < ancho; j++)
                        pon(b, x + j, y, j == 0 && k > 0 ? tono[k][1] : tono[k][0]);
            }
        }
        // copas lejanas arriba, con un hueco sobre la espada por donde entra la luz
        for (int i = 0; i < 70; i++) {
            float x = r.nextFloat() * lw, y = -6 + r.nextFloat() * h * 0.24f, rad = 7 + r.nextFloat() * 12;
            float hueco = w * 0.09f + y * 0.25f;
            if (Math.abs(x - cx) < hueco) continue;
            bola(b, x, y, rad, COPA, 0.45f, 0.05f);
        }
    }

    private void capaMedia(Random r, int cx, int suelo) {
        int[] b = medio;
        // suelo con hierba: más claro en el claro donde da la luz
        float claroY = h * 0.70f;
        for (int x = 0; x < lw; x++) {
            int top = suelo + (int) (2 * Math.sin(x * 0.11f) + 1.5f * Math.sin(x * 0.37f));
            for (int y = top; y < h; y++) {
                float dx = (x - cx) / (w * 0.38f), dy = (y - claroY) / (h * 0.16f);
                float v = 0.25f + 0.55f * Math.max(0f, 1f - (float) Math.sqrt(dx * dx + dy * dy)) + 0.1f * (y - top) / (float) (h - top);
                if (y == top) v += 0.15f;
                b[y * lw + x] = 0xFF000000 | rampa(HIERBA, v, x, y);
            }
        }
        // matas de hierba y flores
        for (int i = 0; i < w * 2; i++) {
            int x = r.nextInt(lw), y = suelo + 3 + r.nextInt(h - suelo - 3);
            int c = (b[y * lw + x] & 0xFFFFFF);
            int idx = indice(HIERBA, c);
            pon(b, x, y, HIERBA[Math.min(HIERBA.length - 1, idx + 1)]);
            pon(b, x, y - 1, HIERBA[Math.min(HIERBA.length - 1, idx + 2)]);
        }
        // camino de losas desde abajo hasta el pedestal
        int y0 = pedY - 2;
        for (int y = y0; y < h; y++) {
            float t = (y - y0) / (float) (h - y0);
            float semi = w * (0.05f + 0.13f * t);
            for (int x = (int) (cx - semi); x <= cx + semi; x++) {
                int fila = (y - y0) / 4, col = (int) Math.floor((x - cx + fila * 3) / 7f);
                boolean junta = (y - y0) % 4 == 3 || ((x - cx + fila * 3) % 7 + 7) % 7 == 0;
                float v = 0.55f + 0.25f * (float) Math.sin(col * 1.3f + fila) - (Math.abs(x - cx) / semi) * 0.2f;
                pon(b, x, y, junta ? CAMINO[0] : rampa(CAMINO, v, x, y));
            }
        }
        // árboles grandes en los lados enmarcando el claro
        arbol(b, r, MARGEN + Math.round(w * 0.03f), suelo + 6, 15);
        arbol(b, r, MARGEN + Math.round(w * 0.97f), suelo + 6, 15);
        // ruinas con arcos a los dos lados de la espada
        int aw = Math.max(26, Math.round(w * 0.15f)), ah = Math.round(h * 0.34f);
        int izq = cx - Math.round(w * 0.30f), der = cx + Math.round(w * 0.27f);
        if (izq > MARGEN - aw / 2) arco(b, r, izq, suelo + 4, aw, ah, false);
        if (der < MARGEN + w + aw / 2) arco(b, r, der, suelo + 4, aw, ah, true);
        // rocas con musgo
        for (int i = 0; i < 5; i++) {
            float x = cx + (r.nextBoolean() ? -1 : 1) * w * (0.15f + r.nextFloat() * 0.3f), y = suelo + 6 + r.nextFloat() * (h * 0.2f);
            float rad = 3 + r.nextFloat() * 5;
            bola(b, x, y, rad, PIEDRA, 0.85f, 0.15f);
            for (int k = 0; k < rad * 3; k++) pon(b, (int) (x - rad * 0.6f + r.nextFloat() * rad * 1.2f), (int) (y - rad + r.nextFloat() * 2), MUSGO[r.nextInt(3)]);
        }
        // copas de los árboles del claro, más claras que las lejanas
        for (int i = 0; i < 46; i++) {
            float x = r.nextFloat() * lw, y = -8 + r.nextFloat() * h * 0.16f, rad = 8 + r.nextFloat() * 13;
            float hueco = w * 0.13f + y * 0.4f;
            if (Math.abs(x - cx) < hueco) continue;
            bola(b, x, y, rad, COPA, 0.95f, 0.15f);
        }
        // flores amarillas en el claro
        for (int i = 0; i < 16; i++) {
            int x = cx + (int) ((r.nextFloat() - 0.5f) * w * 0.7f), y = suelo + 5 + r.nextInt(Math.max(1, h - suelo - 8));
            if (Math.abs(x - cx) < w * 0.07f + (y - pedY) * 0.5f) continue;
            pon(b, x, y, 0xF4D23A); pon(b, x - 1, y, 0xE0A820); pon(b, x + 1, y, 0xE0A820); pon(b, x, y - 1, 0xE0A820); pon(b, x, y + 1, 0x3C6A2C);
        }
        pedestal(b, cx);
        espada(cx);
    }

    private static int indice(int[] ramp, int c) {
        for (int i = 0; i < ramp.length; i++) if (ramp[i] == c) return i;
        return ramp.length / 2;
    }

    private void arbol(int[] b, Random r, int x, int base, int ancho) {
        for (int y = 0; y < base; y++) {
            int a = ancho + (y > base - 8 ? (y - (base - 8)) * 2 : 0);   // raíces
            for (int j = -a / 2; j <= a / 2; j++) {
                float v = 0.75f - (j + a / 2f) / a * 0.7f + 0.08f * (float) Math.sin(y * 0.9f + j * 2.1f);
                if (((y * 7 + j * 3) % 11) == 0) v -= 0.25f;   // vetas de la corteza
                pon(b, x + j, y, rampa(CORTEZA, v, x + j, y));
            }
        }
        for (int i = 0; i < 9; i++)
            bola(b, x + (r.nextFloat() - 0.5f) * 40, r.nextFloat() * h * 0.22f, 9 + r.nextFloat() * 9, COPA, 0.8f, 0.1f);
    }

    /** Arco de piedra en ruinas: dos pilares de sillares y medio arco roto, con musgo. */
    private void arco(int[] b, Random r, int cx, int base, int ancho, int alto, boolean roto) {
        int pilar = Math.max(5, ancho / 4), arriba = base - alto, radio = ancho / 2;
        for (int lado = -1; lado <= 1; lado += 2) {
            int x0 = cx + lado * (radio - pilar / 2) - pilar / 2;
            int techo = arriba + radio;
            if (roto && lado == 1) techo += alto / 4;
            for (int y = techo; y < base; y++)
                for (int x = x0; x < x0 + pilar; x++) pon(b, x, y, sillar(x - x0, y, pilar, x, y));
        }
        int cy = arriba + radio;
        for (int y = arriba; y <= cy; y++)
            for (int x = cx - radio; x <= cx + radio; x++) {
                float d = (float) Math.hypot(x - cx, y - cy);
                if (d > radio || d < radio - pilar * 0.8f) continue;
                if (roto && x > cx + radio * 0.15f) continue;   // le falta un trozo
                pon(b, x, y, sillar(x - cx, y, pilar, x, y));
            }
        // musgo que cae por encima
        for (int i = 0; i < ancho * 2; i++) {
            int x = cx - radio + r.nextInt(ancho + 1);
            int y = arriba + r.nextInt(alto);
            if ((b[y * lw + Math.max(0, Math.min(lw - 1, x))] >>> 24) == 0) continue;
            int largo = 1 + r.nextInt(3);
            for (int k = 0; k < largo; k++) pon(b, x, y + k, MUSGO[r.nextInt(3)]);
        }
    }

    private int sillar(int lx, int y, int pilar, int x, int yy) {
        boolean junta = y % 5 == 0 || (((lx + (y / 5 % 2) * 3) % 6) == 0);
        float v = 0.62f - lx / (float) pilar * 0.35f + 0.08f * (float) Math.sin(y * 1.3f + lx);
        return junta ? PIEDRA[1] : rampa(PIEDRA, v, x, yy);
    }

    private void pedestal(int[] b, int cx) {
        int y = pedY;
        // escalón
        for (int yy = y - 6; yy < y; yy++)
            for (int x = cx - 30; x <= cx + 30; x++)
                pon(b, x, yy, yy == y - 6 ? PIEDRA[5] : rampa(PIEDRA, 0.55f - (x - cx + 30) / 60f * 0.4f, x, yy));
        // bloque
        for (int yy = y - 20; yy < y - 6; yy++)
            for (int x = cx - 20; x <= cx + 20; x++) {
                int c = yy <= y - 19 ? PIEDRA[6] : yy == y - 18 ? PIEDRA[5] : rampa(PIEDRA, 0.62f - (x - cx + 20) / 40f * 0.45f, x, yy);
                if (x == cx - 20 || x == cx + 20) c = PIEDRA[1];
                if ((yy - (y - 20)) % 6 == 5 && yy < y - 8) c = PIEDRA[2];
                pon(b, x, yy, c);
            }
        // runa del frente
        int ry = y - 12;
        int[][] runa = { { 0, -3 }, { -1, -2 }, { 1, -2 }, { -2, -1 }, { 2, -1 }, { -3, 0 }, { 3, 0 }, { -2, 1 }, { 2, 1 }, { -1, 2 }, { 1, 2 }, { 0, 3 } };
        for (int[] p : runa) pon(b, cx + p[0], ry + p[1], 0x7FD8E8);
        pon(b, cx, ry, 0xC8F4FF);
        // musgo en las esquinas
        int[][] mus = { { -20, -19 }, { -19, -19 }, { -20, -18 }, { -18, -19 }, { 19, -19 }, { 20, -19 }, { 20, -17 }, { -30, -6 }, { -29, -6 }, { -28, -6 }, { 29, -6 }, { 30, -6 }, { 30, -5 } };
        for (int[] p : mus) pon(b, cx + p[0], y + p[1], MUSGO[1]);
    }

    /** La espada en su propia capa, encima de los rayos, con contorno oscuro de 1 píxel como un sprite. */
    private void espada(int cx) {
        int[] s = new int[lw * h];
        espAbajo = pedY - 19;
        int g = Math.max(Math.round(h * 0.25f), tituloY + tituloH + 27);
        espArriba = g;
        // hoja de 7 píxeles con bisel y acanaladura; más ancha junto a la guarda
        int[] cols = { 0, 1, 0, 2, 1, 2, 3 };
        for (int y = g + 1; y <= espAbajo; y++) {
            for (int k = -3; k <= 3; k++) pon(s, cx + k, y, HOJA_ESPADA[cols[k + 3]]);
            if (y <= g + 6) { pon(s, cx - 4, y, HOJA_ESPADA[1]); pon(s, cx + 4, y, HOJA_ESPADA[3]); }
        }
        for (int k = -4; k <= 4; k++) pon(s, cx + k, g + 1, k < 0 ? ORO_CLARO : ORO);
        // guarda con alas que suben
        for (int y = g - 3; y <= g; y++)
            for (int k = -4; k <= 4; k++) pon(s, cx + k, y, y == g - 3 ? AZUL[3] : k < -1 ? AZUL[2] : AZUL[1]);
        for (int lado = -1; lado <= 1; lado += 2)
            for (int i = 0; i < 13; i++) {
                int x = cx + lado * (5 + i);
                int arriba = g - 2 - (i * i) / 13, abajo = g - (i > 6 ? (i - 6) * 2 / 3 : 0);
                for (int y = arriba; y <= abajo; y++) {
                    int c = y == arriba ? AZUL[3] : (i % 3 == 2 && y > arriba + 1) ? AZUL[0] : y == abajo ? AZUL[1] : AZUL[2];
                    pon(s, x, y, c);
                }
            }
        // gema
        pon(s, cx, g - 3, ORO); pon(s, cx - 1, g - 2, ORO); pon(s, cx, g - 2, ORO_CLARO); pon(s, cx + 1, g - 2, ORO);
        pon(s, cx - 1, g - 1, ORO); pon(s, cx, g - 1, ORO_CLARO); pon(s, cx + 1, g - 1, 0xB88420); pon(s, cx, g, ORO);
        // puño trenzado
        for (int y = g - 16; y <= g - 4; y++)
            for (int k = -2; k <= 2; k++) {
                int x = cx + k;
                boolean cinta = ((x + y) & 3) == 0 || ((x - y) & 3) == 0;
                pon(s, x, y, cinta ? (k < 0 ? 0x5CB07A : VERDE_PUNO) : AZUL[k < 0 ? 2 : k == 2 ? 0 : 1]);
            }
        // virola y pomo
        for (int k = -3; k <= 3; k++) { pon(s, cx + k, g - 17, AZUL[3]); pon(s, cx + k, g - 18, AZUL[2]); }
        for (int y = g - 22; y <= g - 19; y++)
            for (int k = -2; k <= 2; k++) pon(s, cx + k, y, k < 0 ? AZUL[3] : k == 2 ? AZUL[0] : AZUL[2]);
        for (int k = -1; k <= 1; k++) { pon(s, cx + k, g - 23, AZUL[3]); pon(s, cx + k, g - 24, AZUL[2]); }
        pon(s, cx, g - 25, AZUL[3]);
        // contorno
        espadaCapa = new int[lw * h];
        for (int y = 1; y < h - 1; y++)
            for (int x = 1; x < lw - 1; x++) {
                int i = y * lw + x;
                if (s[i] != 0) { espadaCapa[i] = s[i]; continue; }
                if (y > espAbajo) continue;
                if (s[i - 1] != 0 || s[i + 1] != 0 || s[i - lw] != 0 || s[i + lw] != 0) espadaCapa[i] = 0xFF000000 | CONTORNO;
            }
    }

    private void capaCerca(Random r, int cx) {
        int[] b = cerca;
        // matorrales en las esquinas de abajo
        for (int i = 0; i < 16; i++) {
            boolean izq = i % 2 == 0;
            float x = izq ? MARGEN + r.nextFloat() * w * 0.22f - 6 : MARGEN + w - r.nextFloat() * w * 0.22f + 6;
            float y = h - 4 + r.nextFloat() * 10 - (i < 6 ? 10 : 0), rad = 9 + r.nextFloat() * 12;
            bola(b, x, y, rad, COPA, 0.75f, 0.0f);
        }
        // hojas de helecho y hierba alta en el borde de abajo (no sobre el camino)
        for (int x = 0; x < lw; x++) {
            if (Math.abs(x - cx) < w * 0.20f) continue;
            if (r.nextFloat() < 0.55f) continue;
            int alto = 3 + r.nextInt(8);
            for (int k = 0; k < alto; k++) {
                int xx = x + (k > alto / 2 ? (x % 2 == 0 ? 1 : -1) : 0);
                pon(b, xx, h - 1 - k, k == alto - 1 ? HIERBA[4] : HIERBA[k < 2 ? 0 : 1]);
            }
        }
    }

    // ------------------------------------------------------------------ título con letras de píxel

    private static final String LETRAS = "ADEFGHIKLNOPSTZ";
    private static final String[][] GLIFOS = {
        { ".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#" },
        { "####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####." },
        { "#####", "#....", "#....", "####.", "#....", "#....", "#####" },
        { "#####", "#....", "#....", "####.", "#....", "#....", "#...." },
        { ".####", "#....", "#....", "#.###", "#...#", "#...#", ".###." },
        { "#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#" },
        { "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####" },
        { "#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#" },
        { "#....", "#....", "#....", "#....", "#....", "#....", "#####" },
        { "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#" },
        { ".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###." },
        { "####.", "#...#", "#...#", "####.", "#....", "#....", "#...." },
        { ".####", "#....", "#....", ".###.", "....#", "....#", "####." },
        { "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.." },
        { "#####", "....#", "...#.", "..#..", ".#...", "#....", "#####" },
    };

    private static int anchoTexto(String s, int e) { return s.length() * 6 * e - e; }

    private void texto(int[] b, int bw, String s, int x0, int y0, int e, int arriba, int abajo) {
        for (int n = 0; n < s.length(); n++) {
            int g = LETRAS.indexOf(s.charAt(n));
            if (g < 0) continue;
            for (int fy = 0; fy < 7; fy++)
                for (int fx = 0; fx < 5; fx++) {
                    if (GLIFOS[g][fy].charAt(fx) != '#') continue;
                    for (int yy = 0; yy < e; yy++)
                        for (int xx = 0; xx < e; xx++) {
                            int x = x0 + n * 6 * e + fx * e + xx, y = y0 + fy * e + yy;
                            float t = (fy * e + yy) / (7f * e - 1);
                            int c = (t < 0.5f && umbral(x, y, 1f - t * 2f)) || t < 0.2f ? arriba : abajo;
                            if (t > 0.55f && umbral(x, y, (t - 0.55f) * 2f)) c = mezcla(abajo, 0x8A2A10, 0.55f) & 0xFFFFFF;
                            b[y * bw + x] = 0xFF000000 | c;
                        }
                }
        }
    }

    private void prepararTitulo() {
        int grande = w >= 300 ? 4 : 3;
        String l1 = "THE LEGEND OF", l2 = "ZELDA", l3 = "A LINK TO THE PAST";
        int a1 = anchoTexto(l1, 1), a2 = anchoTexto(l2, grande), a3 = anchoTexto(l3, 1);
        int ancho = Math.max(a1, Math.max(a2, a3));
        tituloW = ancho + 4;
        tituloH = 7 + 3 + 7 * grande + 3 + 7 + 4;
        int[] t = new int[tituloW * tituloH];
        texto(t, tituloW, l1, 2 + (ancho - a1) / 2, 2, 1, 0xFFF4D8, 0xE8C27A);
        texto(t, tituloW, l2, 2 + (ancho - a2) / 2, 2 + 10, grande, ORO_CLARO, ORO);
        texto(t, tituloW, l3, 2 + (ancho - a3) / 2, 2 + 10 + 7 * grande + 3, 1, 0xFFF4D8, 0xE8C27A);
        // contorno oscuro y sombra abajo a la derecha
        titulo = new int[tituloW * tituloH];
        for (int y = 0; y < tituloH; y++)
            for (int x = 0; x < tituloW; x++) {
                int i = y * tituloW + x;
                if (t[i] != 0) { titulo[i] = t[i]; continue; }
                boolean borde = false, sombra = false;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        if (xx < 0 || yy < 0 || xx >= tituloW || yy >= tituloH || t[yy * tituloW + xx] == 0) continue;
                        borde = true;
                    }
                int sx = x - 2, sy = y - 2;
                if (sx >= 0 && sy >= 0 && t[sy * tituloW + sx] != 0) sombra = true;
                if (borde) titulo[i] = 0xFF2A1406;
                else if (sombra) titulo[i] = 0xC0000000;
            }
        tituloX = (w - tituloW) / 2;   // arriba en el centro
        tituloY = 4;
    }

    // ------------------------------------------------------------------ rayos

    private void prepararRayos(int cx) {
        int n = 0;
        int[] pix = new int[w * h];
        float[] fz = new float[w * h];
        byte[] id = new byte[w * h];
        float fin = h * 0.72f;
        float[][] haz = { { -0.035f, -0.16f, 0.022f, 0.06f }, { 0.0f, 0.0f, 0.028f, 0.08f }, { 0.03f, 0.13f, 0.02f, 0.055f }, { -0.012f, -0.05f, 0.012f, 0.03f } };
        for (int k = 0; k < haz.length; k++) {
            float[] q = haz[k];
            for (int y = 0; y < fin; y++) {
                float t = y / fin;
                float centro = cx + w * (q[0] + (q[1] - q[0]) * t), semi = w * (q[2] + (q[3] - q[2]) * t);
                for (int x = (int) (centro - semi); x <= centro + semi; x++) {
                    if (x < 0 || x >= w) continue;
                    float borde = 1f - Math.abs(x - centro) / semi;
                    float f = borde * (0.65f - 0.35f * t) * (k == 3 ? 1.2f : 1f);
                    if (f <= 0.02f) continue;
                    int i = y * w + x;
                    if (fz[i] == 0) pix[n++] = i;
                    if (f > fz[i]) { fz[i] = f; id[i] = (byte) k; }
                }
            }
        }
        rayoPix = pix;
        rayoFuerza = fz;
        rayoId = id;
        rayos = n;
    }

    // ------------------------------------------------------------------ cada fotograma

    private static void capa(int[] origen, int lw, int desp, int[] destino, int w, int h, boolean opaca) {
        for (int y = 0; y < h; y++) {
            int o = y * lw + desp, d = y * w;
            if (opaca) { System.arraycopy(origen, o, destino, d, w); continue; }
            for (int x = 0; x < w; x++) {
                int c = origen[o + x];
                if (c != 0) destino[d + x] = c;
            }
        }
    }

    private void pixel(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < w && y < h) cuadro[y * w + x] = 0xFF000000 | c;
    }

    private void aclarar(int x, int y, int c, float t) {
        if (x < 0 || y < 0 || x >= w || y >= h) return;
        int i = y * w + x;
        cuadro[i] = cuadro[i] == 0 ? ((int) (t * 255) << 24) | c : mezcla(cuadro[i], c, t);
    }

    @Override protected void onDraw(Canvas c) {
        if (bmp == null) return;
        float t = (System.nanoTime() - inicio) / 1e9f;
        if (imagen != null) dibujarImagen(c, t); else dibujarEscena(t);
        encima(t);
        bmp.setPixels(cuadro, 0, w, 0, 0, w, h);
        c.drawBitmap(bmp, null, dst, pinta);
        // ~30 fotogramas por segundo bastan para el pixel art y gastan menos batería
        if (activo && getWindowVisibility() == VISIBLE) postInvalidateDelayed(33);
    }

    /** Tu fondo, con zoom y paneo lentos; encima, en píxeles transparentes, rayos tenues y destellos. */
    private void dibujarImagen(Canvas c, float t) {
        float esc = Math.max(pantW / (float) imagen.getWidth(), pantH / (float) imagen.getHeight());
        float zoom = 1.025f + 0.02f * (float) Math.sin(t * 2 * Math.PI / 28);
        float px = pantW * 0.008f * (float) Math.sin(t * 2 * Math.PI / 21), py = pantH * 0.006f * (float) Math.sin(t * 2 * Math.PI / 25);
        c.save();
        c.translate(pantW / 2f + px, pantH / 2f + py);
        c.scale(esc * zoom, esc * zoom);
        c.drawBitmap(imagen, -imagen.getWidth() / 2f, -imagen.getHeight() / 2f, suave);
        c.restore();
        Arrays.fill(cuadro, 0);
        // motas de luz que bajan por el rayo central
        int ex = espX - MARGEN;
        for (int k = 0; k < 40; k++) {
            float ciclo = (t * 0.06f + k * 0.618f) % 1f;
            int y = Math.round(ciclo * espAbajo);
            int x = ex + Math.round((float) Math.sin(k * 2.4f + t * 0.4f) * w * 0.06f * (0.4f + ciclo));
            float b = (float) Math.sin(ciclo * Math.PI);
            aclarar(x, y, 0xFFF6C8, 0.35f + 0.5f * b);
        }
        aura(ex, t, true);
        destellos(ex, t);
    }

    /**
     * Aura de la espada: halo que late alrededor de la hoja, una onda de luz que sale cada 3,5 s y chispas que
     * suben en espiral desde la hoja.
     */
    private void aura(int ex, float t, boolean halo) {
        int cy = (espArriba + espAbajo) / 2, ry = (espAbajo - espArriba) / 2 + 8;
        float pulso = 0.6f + 0.4f * (float) Math.sin(t * 2.2f);
        if (halo) {
            float rx = 12 + 4 * pulso;
            for (int y = cy - ry - 6; y <= cy + ry + 6; y++)
                for (int x = (int) (ex - rx - 2); x <= ex + rx + 2; x++) {
                    float dx = (x - ex) / rx, dy = (y - cy) / (float) (ry + 6);
                    float d = (float) Math.sqrt(dx * dx + dy * dy);
                    if (Math.abs(x - ex) <= 4 && y > espArriba - 2) continue;   // la hoja se sigue viendo
                    float f = (1f - d) * 0.6f * pulso;
                    if (f > 0 && umbral(x, y, f)) aclarar(x, y, d < 0.5f ? 0xF0FFFF : 0xB8F4FF, 0.22f + 0.3f * (1f - d));
                }
        }
        // onda que se expande desde la espada
        float fase = (t % 3.5f) / 1.6f;
        if (fase < 1f) {
            float rx = 6 + fase * w * 0.22f, rr = ry * (0.6f + fase * 0.9f);
            float alfa = (1f - fase) * 0.8f;
            int n = (int) (rx * 7);
            for (int k = 0; k < n; k++) {
                double a = 2 * Math.PI * k / n;
                int x = Math.round(ex + (float) Math.cos(a) * rx), y = Math.round(cy + (float) Math.sin(a) * rr);
                if (umbral(x, y, alfa)) aclarar(x, y, 0xC8F8FF, 0.25f + 0.5f * alfa);
            }
        }
        // chispas que suben en espiral
        for (int k = 0; k < 18; k++) {
            float ciclo = (t * 0.32f + k * 0.0557f * 17) % 1f;
            float y0 = espAbajo - (k * 37 % 100) / 100f * (espAbajo - espArriba);
            int y = Math.round(y0 - ciclo * (y0 - espArriba + 40));
            float giro = t * 2.5f + k * 1.3f;
            int x = Math.round(ex + (float) Math.sin(giro) * (4 + ciclo * 14));
            float b = (float) Math.sin(ciclo * Math.PI);
            if (b < 0.15f) continue;
            boolean delante = Math.cos(giro) > 0;
            aclarar(x, y, k % 4 == 0 ? 0xFFE9A0 : 0xD8FCFF, (delante ? 0.55f : 0.3f) + 0.4f * b);
            if (b > 0.7f && delante) aclarar(x, y + 1, 0x9CF4FF, 0.35f);
        }
    }

    private void destellos(int ex, float t) {
        for (int k = 0; k < 9; k++) {
            float ciclo = (t * 0.55f + k * 0.37f) % 1f;
            int sx = ex + (((k * 73) % 41) - 20) * 2 / 3 + (k % 2 == 0 ? 4 : -4), sy = espArriba - 20 + (k * 29) % Math.max(1, espAbajo - espArriba + 15);
            if (ciclo > 0.5f) continue;
            float b = (float) Math.sin(ciclo * 2 * Math.PI);
            int col = k % 3 == 0 ? 0xFFE27A : 0x9CF4FF;
            pixel(sx, sy, 0xFFFFFF);
            if (b > 0.35f) { pixel(sx - 1, sy, col); pixel(sx + 1, sy, col); pixel(sx, sy - 1, col); pixel(sx, sy + 1, col); }
            if (b > 0.8f) { pixel(sx - 2, sy, col); pixel(sx + 2, sy, col); pixel(sx, sy - 2, col); pixel(sx, sy + 2, col); }
        }
    }

    /** La escena dibujada en código (sin tus fondos). */
    private void dibujarEscena(float t) {
        // las capas se desplazan píxel a píxel: lejos poco, delante más
        int dl = MARGEN + Math.round(3f * (float) Math.sin(t * 2 * Math.PI / 34));
        int dm = MARGEN + Math.round(6f * (float) Math.sin(t * 2 * Math.PI / 34));
        int dc = MARGEN + Math.round(11f * (float) Math.sin(t * 2 * Math.PI / 34));
        capa(lejos, lw, dl, cuadro, w, h, true);
        capa(medio, lw, dm, cuadro, w, h, false);

        // rayos de luz que laten despacio (tramado: más o menos píxeles encendidos)
        for (int n = 0; n < rayos; n++) {
            int i = rayoPix[n];
            int x = i % w, y = i / w;
            float f = rayoFuerza[i] * (0.72f + 0.28f * (float) Math.sin(t * 0.8f + rayoId[i] * 1.9f - y * 0.03f));
            if (umbral(x, y, f)) cuadro[i] = mezcla(cuadro[i], LUZ, 0.34f);
        }

        int ex = espX - dm;
        // halo de luz alrededor de la espada, que late
        float pulso = 0.75f + 0.25f * (float) Math.sin(t * 1.6f);
        for (int y = Math.max(0, espArriba - 30); y < Math.min(h, espAbajo + 4); y++)
            for (int x = Math.max(0, ex - 22); x < Math.min(w, ex + 23); x++) {
                float dx = Math.max(0, Math.abs(x - ex) - 3), dy = y < espArriba - 25 ? espArriba - 25 - y : 0;
                float f = (1f - (float) Math.hypot(dx, dy) / 22f) * 0.55f * pulso;
                if (f > 0 && umbral(x, y, f)) cuadro[y * w + x] = mezcla(cuadro[y * w + x], LUZ, 0.35f);
            }
        capa(espadaCapa, lw, dm, cuadro, w, h, false);
        aura(ex, t, false);
        // brillo que recorre la hoja de abajo arriba cada 4 s
        float fase = (t % 4f) / 0.7f;
        if (fase < 1f) {
            int y = Math.round(espAbajo - (espAbajo - espArriba) * fase);
            for (int k = 0; k < 4; k++) { pixel(ex - 3, y + k, 0xFFFFFF); pixel(ex - 2, y + k, 0xFFFFFF); }
            pixel(ex - 1, y + 1, 0xFFFFFF); pixel(ex - 1, y + 2, 0xFFFFFF);
        }
        destellos(ex, t);
        capa(cerca, lw, dc, cuadro, w, h, false);
    }

    /** Lo que va encima de los dos fondos: luciérnagas, hojas y el título. */
    private void encima(float t) {
        // luciérnagas
        for (int k = 0; k < lucX.length; k++) {
            float y = ((lucY[k] - t * 0.012f * (1 + k % 3)) % 0.75f + 0.75f) % 0.75f + 0.25f;
            float x = lucX[k] + 0.03f * (float) Math.sin(t * 0.5f + lucF[k]) + 0.012f * (float) Math.sin(t * 1.9f + lucF[k] * 3);
            float b = 0.5f + 0.5f * (float) Math.sin(t * 2.2f + lucF[k]);
            int px = Math.round(x * w), py = Math.round(y * h);
            if (b < 0.25f) continue;
            pixel(px, py, b > 0.7f ? 0xFFFFD0 : 0xE8E070);
            if (b > 0.6f) { aclarar(px - 1, py, 0xD8E070, 0.5f); aclarar(px + 1, py, 0xD8E070, 0.5f); aclarar(px, py - 1, 0xD8E070, 0.5f); aclarar(px, py + 1, 0xD8E070, 0.5f); }
        }
        // hojas que caen de las copas, girando y mecidas por el viento
        int[][] formas = { { 0, 0, 1, 0, 2, 0, 1, -1 }, { 0, 0, 1, 1, 0, 1, 1, 0 }, { 0, 0, 0, 1, 0, 2, -1, 1 }, { 0, 0, 1, -1, 1, 0, 0, 1 } };
        int[][] colores = { { 0x8CB848, 0x5C8A34 }, { 0xD8A03A, 0xA86E22 }, { 0xB8C850, 0x7C9038 }, { 0xE0C060, 0xB08A30 } };
        for (int k = 0; k < hojX.length; k++) {
            float vel = 0.025f + (k % 5) * 0.007f;
            float y = (hojY[k] + t * vel) % 1.08f - 0.04f;
            float viento = 0.05f * (float) Math.sin(t * 0.9f + hojF[k]) + 0.02f * (float) Math.sin(t * 2.3f + hojF[k] * 2);
            float x = ((hojX[k] + viento + t * 0.006f) % 1f + 1f) % 1f;
            int px = Math.round(x * w), py = Math.round(y * h);
            int f = ((int) (t * (2 + k % 3) + hojF[k] * 3)) & 3;
            int[] forma = formas[f], col = colores[k % colores.length];
            for (int q = 0; q < forma.length; q += 2) pixel(px + forma[q], py + forma[q + 1], q < 4 ? col[0] : col[1]);
        }
        // título
        for (int y = 0; y < tituloH; y++)
            for (int x = 0; x < tituloW; x++) {
                int v = titulo[y * tituloW + x];
                if (v == 0) continue;
                int xx = tituloX + x, yy = tituloY + y;
                if (xx >= w || yy >= h) continue;
                int fondo = cuadro[yy * w + xx];
                cuadro[yy * w + xx] = (v >>> 24) == 0xFF ? v : fondo == 0 ? 0x8C000000 : mezcla(fondo, 0, 0.55f);
            }
    }
}
