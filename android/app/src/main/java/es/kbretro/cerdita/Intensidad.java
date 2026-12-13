package es.kbretro.cerdita;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Intensidad de los shaders propios (shaders/, MIT): reescribe sus .glslp en la carpeta de datos con los
 * parámetros del nivel elegido (el cargador de Zelda3 HD los lee de ahí). El nivel va en un archivo: lo cambia
 * la pausa, que corre en el proceso :juego.
 */
final class Intensidad {
    private Intensidad() { }

    static final String[] NIVELES = { "suave", "normal", "fuerte" };

    /** carpeta, comentario, parámetros y sus valores en cada nivel. */
    private static final Object[][] SHADERS = {
        { "scanlines", "Líneas de escaneo", new String[] { "SCAN_STRENGTH", "SCAN_SHARP", "SCAN_BOOST" },
            new double[][] { { 0.25, 2.0, 1.05 }, { 0.45, 2.0, 1.10 }, { 0.65, 2.5, 1.18 } } },
        { "nitido", "Escalado nítido", new String[] { "NIT_SHARP" },
            new double[][] { { 0.35 }, { 0.60 }, { 0.85 } } },
        { "lcd", "Pantalla LCD", new String[] { "LCD_GRID", "LCD_RGB", "LCD_BRIGHT" },
            new double[][] { { 0.20, 0.12, 1.08 }, { 0.35, 0.25, 1.15 }, { 0.55, 0.40, 1.25 } } },
        { "suave", "Pixel art suave", new String[] { "SUAVE_FUERZA", "SUAVE_UMBRAL" },
            new double[][] { { 0.50, 0.06 }, { 1.00, 0.10 }, { 1.00, 0.16 } } },
        { "tele", "Color de tele", new String[] { "TELE_SAT", "TELE_CALIDO", "TELE_GAMMA", "TELE_NEGRO" },
            new double[][] { { 1.10, 0.03, 1.05, 0.010 }, { 1.20, 0.06, 1.10, 0.020 }, { 1.35, 0.10, 1.18, 0.035 } } },
    };

    private static File archivo(Context c) { return new File(Datos.carpeta(c), "intensidad_shader"); }

    static int nivel(Context c) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(archivo(c)))) {
            int n = Integer.parseInt(r.readLine().trim());
            return n >= 0 && n < NIVELES.length ? n : 1;
        } catch (Exception e) {
            return 1;
        }
    }

    /** ¿Es uno de los nuestros (los que tienen intensidad)? La ruta como va en [Graphics] Shader. */
    static boolean propio(String ruta) {
        if (ruta == null) return false;
        for (Object[] s : SHADERS)
            if (ruta.trim().equals("shaders/" + s[0] + "/" + s[0] + ".glslp")) return true;
        return false;
    }

    static void fijar(Context c, int n) throws IOException {
        try (FileOutputStream o = new FileOutputStream(archivo(c))) {
            o.write(String.valueOf(n).getBytes(StandardCharsets.UTF_8));
        }
        aplicar(c);
    }

    /** Escribe los .glslp con el nivel guardado (tras copiar los shaders del APK, y al cambiarlo). */
    static void aplicar(Context c) throws IOException {
        int n = nivel(c);
        File dir = new File(Datos.carpeta(c), "shaders");
        for (Object[] s : SHADERS) {
            String nombre = (String) s[0];
            File carpeta = new File(dir, nombre);
            if (!new File(carpeta, nombre + ".glsl").isFile()) continue;
            String[] p = (String[]) s[2];
            double[] v = ((double[][]) s[3])[n];
            StringBuilder t = new StringBuilder();
            t.append("# ").append(s[1]).append(" (Cerdita de Leyenda, MIT), intensidad ").append(NIVELES[n]).append(".\n");
            t.append("shaders = 1\n\nshader0 = ").append(nombre).append(".glsl\nfilter_linear0 = false\n\n");
            t.append("parameters = \"").append(String.join(";", p)).append("\"\n\n");
            for (int i = 0; i < p.length; i++)
                t.append(p[i]).append(" = ").append(String.format(java.util.Locale.ROOT, "%.3f", v[i])).append('\n');
            File tmp = new File(carpeta, nombre + ".glslp.tmp");
            try (FileOutputStream o = new FileOutputStream(tmp)) {
                o.write(t.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(new File(carpeta, nombre + ".glslp"))) throw new IOException("glslp");
        }
    }
}
