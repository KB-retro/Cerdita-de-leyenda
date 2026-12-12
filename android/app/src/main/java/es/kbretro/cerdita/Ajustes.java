package es.kbretro.cerdita;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

/**
 * Opciones. Las del juego viven en zelda3.ini (el mismo archivo que cambia el menú del juego de
 * Zelda3 HD); las del port (botones en pantalla, vibración) en las preferencias del teléfono.
 */
final class Ajustes {
    private Ajustes() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static File ini(Context c) { return new File(Datos.carpeta(c), "zelda3.ini"); }

    static Ini abrir(Context c) throws IOException { return new Ini(ini(c)); }

    // ---- opciones del port (no van al ini) ----
    static boolean botones(Context c) { return prefs(c).getBoolean("botones", true); }
    static boolean vibrar(Context c) { return prefs(c).getBoolean("vibrar", true); }
    static int opacidad(Context c) { return prefs(c).getInt("opacidad", 45); }
    static int tamano(Context c) { return prefs(c).getInt("tamano", 100); }

    // ---- opciones del juego que también se cambian desde el lanzador ----
    static final String[] FORMATOS = { "4:3", "3:2", "16:10", "16:9", "18:9" };
    static final String[] FORMATOS_TXT = { "4:3 (original)", "3:2", "16:10", "16:9", "18:9 (móviles)" };
    static final String[] MUSICA_TXT = { "Original (SNES)", "MSU-1", "MSU-1 Deluxe" };
    static final String[] MOTOR = { "OpenGL ES", "SDL" };
    static final String[] MOTOR_TXT = { "OpenGL ES (efectos HD y shaders)", "SDL (más compatible, sin shaders)" };

    /** Formato de ExtendedAspectRatio sin los modificadores ("18:9, unchanged_sprites, extend_y" → 4). */
    static int formato(Ini ini) {
        String v = ini.get("General", "ExtendedAspectRatio", "4:3");
        for (String parte : v.split(","))
            for (int i = 0; i < FORMATOS.length; i++) if (parte.trim().equals(FORMATOS[i])) return i;
        return 0;
    }

    static void setFormato(Ini ini, int f) {
        StringBuilder s = new StringBuilder(FORMATOS[f]);
        for (String parte : ini.get("General", "ExtendedAspectRatio", "4:3").split(",")) {
            String p = parte.trim();
            if (p.equals("unchanged_sprites") || p.equals("no_visual_fixes") || p.equals("extend_y")) s.append(", ").append(p);
        }
        ini.set("General", "ExtendedAspectRatio", s.toString());
    }

    static int musica(Ini ini) {
        String v = ini.get("Sound", "EnableMSU", "false").toLowerCase();
        if (v.startsWith("deluxe")) return 2;
        if (v.equals("true") || v.equals("1") || v.equals("opuz")) return 1;
        return 0;
    }

    static void setMusica(Context c, Ini ini, int m) {
        String fmt = Datos.formatoMsu(c);
        boolean opuz = "opuz".equals(fmt);
        String v = m == 0 ? "false" : m == 2 ? (opuz ? "deluxe-opuz" : "deluxe") : (opuz ? "opuz" : "true");
        ini.set("Sound", "EnableMSU", v);
        ini.set("Sound", "AudioFreq", opuz && m != 0 ? "48000" : "44100");
    }

    static int motor(Ini ini) { return ini.get("Graphics", "OutputMethod", "OpenGL ES").equalsIgnoreCase("SDL") ? 1 : 0; }

    /**
     * Crea zelda3.ini a partir del de Zelda3 HD (si no existe) y fija lo que el port necesita.
     * Se llama antes de cada partida. No toca las opciones del menú del juego.
     */
    static void prepararIni(Context c) throws IOException {
        File f = ini(c);
        boolean nuevo = !f.isFile();
        if (nuevo) Datos.copiar(c.getAssets().open("zelda3/zelda3.ini"), f);
        Ini ini = new Ini(f);
        if (nuevo) {
            // Valores de partida para el móvil
            ini.set("General", "Autosave", true);          // Android puede cerrar la app en segundo plano
            ini.set("Graphics", "OutputMethod", "OpenGL ES");
            if (Datos.formatoMsu(c) != null) setMusica(c, ini, 1);
        }
        // Lo que el port necesita siempre
        ini.set("Graphics", "Fullscreen", "1");
        ini.set("Graphics", "WindowSize", "Auto");
        ini.set("Graphics", "WindowScale", "1");
        if (motor(ini) == 0) ini.set("Graphics", "OutputMethod", "OpenGL ES");
        ini.set("Sound", "MSUPath", "msu/alttp_msu-");
        // Si cambió el formato del pack MSU (pcm/opuz), ajustar EnableMSU y la frecuencia
        if (musica(ini) != 0) setMusica(c, ini, Datos.formatoMsu(c) == null ? 0 : musica(ini));
        // Idioma: español solo si los datos lo traen
        String idioma = ini.get("General", "Language", "");
        if (Datos.tieneEspanol(c)) {
            if (nuevo) ini.set("General", "Language", "es");
        } else if (idioma.equalsIgnoreCase("es")) {
            ini.quitar("General", "Language");
        }
        // Teclas que mandan los botones en pantalla (Mando.java)
        ini.set("KeyMap", "Controls", "Up, Down, Left, Right, Right Shift, Return, x, z, s, a, c, v");
        ini.set("KeyMap", "HdMenu", "Escape");
        ini.set("KeyMap", "Rewind", "m");
        ini.set("GamepadMap", "HdMenu", "R3");
        ini.guardar();
    }

    /** Vuelve al zelda3.ini recomendado (borra los cambios del menú del juego). */
    static void restaurar(Context c) throws IOException {
        ini(c).delete();
        prefs(c).edit().remove("botones").remove("vibrar").remove("opacidad").remove("tamano").apply();
        prepararIni(c);
    }
}
