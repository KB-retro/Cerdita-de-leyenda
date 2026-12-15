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

    /** zelda3.ini original de Zelda3 HD (valores por defecto del juego), solo para leer. */
    static Ini plantilla(Context c) throws IOException {
        File f = new File(c.getCacheDir(), "zelda3_defecto.ini");
        Datos.copiar(c.getAssets().open("zelda3/zelda3.ini"), f);
        Ini ini = new Ini(f);
        defectosPort(ini);
        return ini;
    }

    // ---- opciones del port (no van al ini) ----
    /** Botones en pantalla: 0 automático (ocultos con mando), 1 siempre, 2 nunca. */
    static int botonesModo(Context c) { return prefs(c).getInt("botones_modo", 0); }
    static boolean botones(Context c) { return botonesModo(c) != 2; }
    /** Mostrar los botones al empezar la partida. */
    static boolean botonesAlEmpezar(Context c) {
        int m = botonesModo(c);
        return m == 1 || (m == 0 && !Consola.hayMando() && !Consola.esPortatil());
    }
    static boolean vibrar(Context c) { return prefs(c).getBoolean("vibrar", true); }
    static int opacidad(Context c) { return prefs(c).getInt("opacidad", 45); }
    static int tamano(Context c) { return prefs(c).getInt("tamano", 100); }

    // ---- opciones del juego que también se cambian desde el lanzador ----
    static final String[] FORMATOS = { "4:3", "3:2", "16:10", "16:9", "18:9", "8:7" };
    /** «8:7»: la imagen original de 256 columnas, la única sin bandas laterales (pantallas 1:1). */
    static final int SIN_BANDAS = 5;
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

    static boolean extendY(Ini ini) {
        for (String parte : ini.get("General", "ExtendedAspectRatio", "").split(","))
            if (parte.trim().equals("extend_y")) return true;
        return false;
    }

    static void setExtendY(Ini ini, boolean si) {
        StringBuilder s = new StringBuilder();
        for (String parte : ini.get("General", "ExtendedAspectRatio", "4:3").split(",")) {
            String p = parte.trim();
            if (p.isEmpty() || p.equals("extend_y")) continue;
            if (s.length() > 0) s.append(", ");
            s.append(p);
        }
        if (si) s.append(", extend_y");
        ini.set("General", "ExtendedAspectRatio", s.toString());
    }

    static String nombreIdioma(String codigo) {
        switch (codigo) {
            case "us": return "Inglés (EE. UU.)";
            case "es": return "Español";
            case "en": return "Inglés (UE)";
            case "redux": return "Inglés (Redux)";
            case "fr": return "Francés (UE)";
            case "fr-c": return "Francés (CA)";
            case "de": return "Alemán";
            case "it": return "Italiano";
            case "nl": return "Neerlandés";
            case "pl": return "Polaco";
            case "pt": return "Portugués";
            case "sv": return "Sueco";
            default: return codigo;
        }
    }

    /**
     * Valores recomendados para este aparato: formato de la pantalla (4:3 en la RG477M, 16:9 en la Odin 2
     * Portal…), fluidez a 120 Hz si la pantalla los tiene, VSync, OpenGL ES (va igual en Adreno y en Mali
     * con los arreglos del parche) y botones en pantalla automáticos.
     */
    static void perfilConsola(Context c, Ini ini) {
        setFormato(ini, Consola.formatoPantalla(c));
        ini.set("Graphics", "OutputMethod", "OpenGL ES");
        ini.set("General", "VSync", true);
        ini.set("Graphics", "HighRefreshInterpolation", false);   // a 60 Hz va fino; la fluidez, a mano
        prefs(c).edit().putInt("botones_modo", 0).apply();
    }

    /**
     * Opciones del juego que el port pone de serie: Mundo continuo, para que en panorámico el paso de una zona
     * a otra no deje bandas negras ni trozos de otra zona (Zelda3 HD lo hace en un solo fotograma).
     */
    static void defectosPort(Ini ini) {
        ini.set("Features", "ContinuousWorld", true);
        interfazGba(ini);
        // «Continuar donde lo dejaste» apagado: al volver a veces quedaban fallos gráficos (se puede activar)
        ini.set("General", "Autosave", false);
        // vibración del juego en «Media»: en Android ahora sí llega (al mando o al dispositivo, Juego.vibrar)
        ini.set("Features", "Rumble", "2");
        estilo(ini, HD);            // estilo gráfico «HD» de serie (todas las mejoras, a 60 FPS)
    }

    /** Estilos del lanzador (Graficos). */
    static final int CLASICO = 0, HD = 1, HD_MAS = 2;
    /** Mejoras gráficas que cambia el estilo (Graphics): todas a Sí en «HD» y «HD+» y a No en «Clásico». */
    static final String[] MEJORAS = { "DynamicLighting", "EnhancedMode7", "SharpTriforce",
        "FxHeatAndFlames", "FxWindowRays", "FxItemGlow", "FxRain", "FxForestFog", "FxWater",
        "FxWhirlpoolGlow", "FxMenuBlur", "FxSpriteShadows", "FxPitDepth" };

    /**
     * Estilo gráfico del lanzador. HD: Mundo continuo, HUD de GBA y todas las mejoras gráficas, a 60 FPS; HD+:
     * lo mismo con «Fluidez por encima de 60 Hz» (120 FPS en pantallas de 120 Hz). Clásico: el
     * aspecto original (paso de zona clásico con transiciones rápidas, HUD clásico, sin mejoras gráficas),
     * a 60 FPS. Las opciones de calidad de vida y «Menos destellos» no se tocan.
     */
    static void estilo(Ini ini, int modo) {
        boolean hd = modo != CLASICO;
        for (String k : MEJORAS) ini.set("Graphics", k, hd);
        if (modo == HD && Consola.aguaLigera()) ini.set("Graphics", "FxWater", false);   // MediaTek o inferior
        ini.set("Graphics", "HighRefreshInterpolation", modo == HD_MAS);   // fluidez >60 Hz solo en «HD+»
        ini.set("Features", "ContinuousWorld", hd);
        ini.set("Features", "ModernHud", false);
        ini.set("Features", "GbaHud", hd);
        if (!hd && formato(ini) != SIN_BANDAS) ini.set("Features", "FastTransitions", true);
    }

    /** HD_MAS, HD, CLASICO o -1 = personalizado (cambiado a mano en Opciones o en el menú del juego). */
    static int estilo(Ini ini) {
        int si = 0;
        for (String k : MEJORAS) if (ini.getBool("Graphics", k, false)) si++;
        boolean continuo = ini.getBool("Features", "ContinuousWorld", false), gba = ini.getBool("Features", "GbaHud", false);
        boolean fluidez = ini.getBool("Graphics", "HighRefreshInterpolation", false);
        if (si == MEJORAS.length && continuo && gba) return fluidez ? HD_MAS : HD;
        // «HD» en una gráfica MediaTek o inferior: todo menos el agua mejorada
        if (si == MEJORAS.length - 1 && !ini.getBool("Graphics", "FxWater", false) && continuo && gba && !fluidez
                && Consola.aguaLigera()) return HD;
        if (si == 0 && !continuo && !gba && !ini.getBool("Features", "ModernHud", false)) return 0;
        return -1;
    }

    /** Interfaz de GBA (va en todos los formatos; no junto con la moderna). */
    static void interfazGba(Ini ini) {
        ini.set("Features", "ModernHud", false);
        ini.set("Features", "GbaHud", true);
    }

    /** Música de serie: el pack MSU que trae el APK (Deluxe si lo es, como Zelda Deluxe Orchestral). */
    static int musicaPorDefecto(Context c) {
        if (Datos.formatoMsu(c) == null) return 0;
        return Datos.msuDeluxe(c) ? 2 : 1;
    }

    static int musica(Ini ini) {
        String v = ini.get("Sound", "EnableMSU", "false").toLowerCase(java.util.Locale.ROOT);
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
            ini.set("Graphics", "OutputMethod", "OpenGL ES");
            setMusica(c, ini, musicaPorDefecto(c));
            defectosPort(ini);
            perfilConsola(c, ini);                          // también tras «Por defecto»
        }
        // Una vez (también al actualizar): lo que el port pone de serie
        if (!prefs(c).getBoolean("defectos_port", false)) {
            defectosPort(ini);
            prefs(c).edit().putBoolean("defectos_port", true).apply();
        }
        // Una vez (también al actualizar desde 0.6.1): la interfaz de GBA de serie
        if (!prefs(c).getBoolean("gba_defecto", false)) {
            interfazGba(ini);
            prefs(c).edit().putBoolean("gba_defecto", true).apply();
        }
        // Una vez (también al actualizar desde 0.7.2): «Continuar donde lo dejaste» apagado de serie
        if (!prefs(c).getBoolean("autosave_no", false)) {
            ini.set("General", "Autosave", false);
            prefs(c).edit().putBoolean("autosave_no", true).apply();
        }
        // Una vez (también al actualizar desde 0.7.5): la vibración del juego en «Media»
        if (!prefs(c).getBoolean("vibracion_defecto", false)) {
            ini.set("Features", "Rumble", "2");
            prefs(c).edit().putBoolean("vibracion_defecto", true).apply();
        }
        // Una vez (también al actualizar desde 0.8.1): estilo gráfico «HD» de serie (a 60 FPS)
        if (!prefs(c).getBoolean("estilo_hd_defecto", false)) {
            estilo(ini, HD);
            prefs(c).edit().putBoolean("estilo_hd_defecto", true).apply();
        }
        // Una vez (también al actualizar desde 1.0.2): sin «Fluidez por encima de 60 Hz» (tirones en la RG477M)
        if (!prefs(c).getBoolean("fluidez_no", false)) {
            ini.set("Graphics", "HighRefreshInterpolation", false);
            prefs(c).edit().putBoolean("fluidez_no", true).apply();
        }
        // Una vez (también al actualizar): los botones del mando por su letra (A acción, B espada, X mapa,
        // Y objeto), si no se habían cambiado a mano
        if (!prefs(c).getBoolean("botones_letra", false)) {
            String m = ini.get("GamepadMap", "Controls", POR_POSICION).replace(" ", "");
            if (m.equalsIgnoreCase(POR_POSICION.replace(" ", ""))) ini.set("GamepadMap", "Controls", POR_LETRA);
            prefs(c).edit().putBoolean("botones_letra", true).apply();
        }
        // Una vez (también al actualizar): en una gráfica MediaTek o inferior, «HD» sin agua mejorada
        if (!prefs(c).getBoolean("agua_mediatek", false)) {
            if (Consola.aguaLigera() && estilo(ini) == HD) estilo(ini, HD);
            prefs(c).edit().putBoolean("agua_mediatek", true).apply();
        }
        // el registro de rendimiento ya no está en los ajustes: apagado siempre
        ini.set("Graphics", "PerfLog", false);
        // el shader CRT MIT ya no viene en el APK (se veía feo): quien lo tenía puesto pasa a ninguno
        if (ini.get("Graphics", "Shader", "").contains("crt-mit")) ini.set("Graphics", "Shader", "");
        // Una vez (también al actualizar): la música MSU que trae el APK, puesta de serie
        if (!prefs(c).getBoolean("msu_defecto", false) && Datos.formatoMsu(c) != null) {
            setMusica(c, ini, musicaPorDefecto(c));
            prefs(c).edit().putBoolean("msu_defecto", true).apply();
        }
        // Siempre al formato de esta pantalla (4:3 en la RG477M, 16:9 en la Odin 2 Portal…)
        setFormato(ini, Consola.formatoPantalla(c));
        // En Android «4:3» es 4:3 de verdad (298x224, píxeles cuadrados; el parche amplía el 8:7 del juego)
        // Sin Mundo continuo: transiciones rápidas (con el paso clásico de zona las bandas laterales se
        // quedan un momento en negro; en Android todos los formatos menos 8:7 tienen bandas)
        if (formato(ini) != SIN_BANDAS && !ini.getBool("Features", "ContinuousWorld", false))
            ini.set("Features", "FastTransitions", true);
        // Una vez (también al actualizar desde 0.2): Hz y botones según la consola
        if (!prefs(c).getBoolean("perfil_consola", false)) {
            perfilConsola(c, ini);
            prefs(c).edit().putBoolean("perfil_consola", true).apply();
        }
        // Lo que el port necesita siempre
        ini.set("Graphics", "Fullscreen", "1");
        ini.set("Graphics", "WindowSize", "Auto");
        ini.set("Graphics", "WindowScale", "1");
        // a 60 Hz con VSync, el VSync marca el paso (Juego pide 60 Hz); a más hercios o sin VSync el juego sigue
        // esperando por su cuenta (main.c)
        ini.set("General", "DisableFrameDelay", "1");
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
        ini.set("GamepadMap", "HdMenu", "");   // el menú solo con Atrás (Juego.java), no con R3
        ini.guardar();
    }

    /**
     * [GamepadMap] Controls (orden: arriba, abajo, izquierda, derecha, Select, Start, A, B, X, Y, L, R del Super
     * Nintendo; a la derecha, el botón del mando con el nombre de SDL, que en Android sale del código de Android).
     * POR_POSICION es el de Zelda3 HD: el botón de abajo (A en un mando de Xbox) hace de B del Super Nintendo, como
     * en su mando. POR_LETRA: cada botón hace lo de su letra (A acción, B espada, X mapa, Y objeto): lo que espera
     * quien tiene una consola con los botones del Super Nintendo (A a la derecha, B abajo), como la RG477M.
     */
    static final String POR_POSICION = "DpadUp, DpadDown, DpadLeft, DpadRight, Back, Start, B, A, Y, X, Lb, Rb";
    static final String POR_LETRA = "DpadUp, DpadDown, DpadLeft, DpadRight, Back, Start, A, B, X, Y, Lb, Rb";

    /** Como «Restaurar teclas predeterminadas» del juego: [KeyMap] y [GamepadMap] de la plantilla de Zelda3 HD. */
    static void restaurarTeclas(Context c, Ini ini) throws IOException {
        java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
            c.getAssets().open("zelda3/zelda3.ini"), java.nio.charset.StandardCharsets.UTF_8));
        String sec = null, l;
        while ((l = r.readLine()) != null) {
            String t = l.trim();
            if (t.startsWith("[") && t.endsWith("]")) { sec = t.substring(1, t.length() - 1); continue; }
            if (t.isEmpty() || t.startsWith("#") || !("KeyMap".equals(sec) || "GamepadMap".equals(sec))) continue;
            int i = t.indexOf('=');
            if (i > 0) ini.set(sec, t.substring(0, i).trim(), t.substring(i + 1).trim());
        }
        r.close();
        ini.set("GamepadMap", "Controls", POR_LETRA);   // de serie en el port: cada botón, lo de su letra
        ini.guardar();
        prepararIni(c);
    }

    /** Vuelve al zelda3.ini recomendado (borra los cambios del menú del juego). */
    static void restaurar(Context c) throws IOException {
        ini(c).delete();
        prefs(c).edit().remove("botones_modo").remove("vibrar").remove("opacidad").remove("tamano").apply();
        Mando.archivo(c).delete();      // botones colocados a mano
        Mapa.sinMapa(c).delete();       // mapa de la segunda pantalla apagado
        prepararIni(c);
    }
}
