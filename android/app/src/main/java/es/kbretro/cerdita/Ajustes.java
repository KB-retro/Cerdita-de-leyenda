package es.kbretro.cerdita;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Opciones guardadas en el teléfono y el zelda3.ini que se genera a partir de ellas. */
final class Ajustes {
    private Ajustes() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    /** Opción booleana: clave, texto, clave del ini (o null si es solo del port), valor por defecto. */
    static final class Opcion {
        final String clave, texto, ini; final boolean porDefecto;
        Opcion(String clave, String texto, String ini, boolean porDefecto) {
            this.clave = clave; this.texto = texto; this.ini = ini; this.porDefecto = porDefecto;
        }
    }

    static final String[] FORMATOS = { "4:3", "16:10", "16:9", "18:9" };
    static final String[] FORMATOS_TXT = { "4:3 (original)", "16:10 (pantalla ancha)", "16:9 (pantalla ancha)", "18:9 (pantalla ancha)" };
    static final String[] MUSICA = { "original", "msu", "deluxe" };
    static final String[] MUSICA_TXT = { "Original (SNES)", "MSU-1", "MSU-1 Deluxe" };

    static final Opcion[] JUEGO = {
        new Opcion("autoguardado", "Guardar el estado al salir o al cambiar de app y recuperarlo al volver", "Autosave", true),
        new Opcion("saltar_intro", "Saltar la intro al pulsar un botón", "SkipIntroOnKeypress", true),
        new Opcion("sin_pitido", "Quitar el pitido de vida baja", "DisableLowHealthBeep", false),
    };
    static final Opcion[] PANTALLA = {
        new Opcion("alto240", "Mostrar 240 líneas en vez de 224", null, false),
        new Opcion("suavizado", "Suavizado (píxeles menos nítidos)", "LinearFiltering", false),
        new Opcion("estirar", "Estirar a toda la pantalla (deforma la imagen)", "IgnoreAspectRatio", false),
        new Opcion("sin_limite_sprites", "Sin límite de sprites por línea (menos parpadeo)", "NoSpriteLimits", true),
        new Opcion("mapa_hd", "Mapa del mundo en alta resolución", "EnhancedMode7", true),
        new Opcion("menos_destellos", "Reducir destellos (como en Virtual Console)", "DimFlashes", false),
    };
    static final Opcion[] MEJORAS = {
        new Opcion("objetos_lr", "Cambiar de objeto con L/R", "ItemSwitchLR", false),
        new Opcion("objetos_lr_4", "Con L/R, solo los 4 primeros objetos", "ItemSwitchLRLimit", false),
        new Opcion("girar_corriendo", "Girar mientras corres con las botas", "TurnWhileDashing", false),
        new Opcion("espejo_mundo_oscuro", "El espejo también lleva al Mundo Oscuro", "MirrorToDarkworld", false),
        new Opcion("recoger_espada", "Recoger objetos con la espada", "CollectItemsWithSword", false),
        new Opcion("romper_jarrones", "Romper jarrones con la espada (nivel 2–4)", "BreakPotsWithSword", false),
        new Opcion("maximo_amarillo", "Máximos de rupias/bombas/flechas en amarillo", "ShowMaxItemsInYellow", false),
        new Opcion("mas_bombas", "Hasta 4 bombas a la vez", "MoreActiveBombs", false),
        new Opcion("mas_rupias", "Llevar hasta 9999 rupias", "CarryMoreRupees", false),
        new Opcion("cancelar_pajaro", "Cancelar el viaje en pájaro con X", "CancelBirdTravel", false),
        new Opcion("arreglos", "Arreglos de fallos del original", "MiscBugFixes", true),
        new Opcion("arreglos_juego", "Arreglos que cambian el comportamiento del juego", "GameChangingBugFixes", false),
    };
    static final Opcion[] CONTROLES = {
        new Opcion("botones", "Botones en pantalla (se ocultan solos al usar un mando)", null, true),
        new Opcion("vibrar", "Vibrar al pulsar los botones en pantalla", null, true),
        new Opcion("retomar_msu", "MSU: retomar la pista al volver a una zona", "ResumeMSU", true),
    };

    static boolean b(Context c, Opcion o) { return prefs(c).getBoolean(o.clave, o.porDefecto); }

    static String idioma(Context c) { return prefs(c).getString("idioma", Datos.tieneEspanol(c) ? "es" : "us"); }
    static int formato(Context c) { return prefs(c).getInt("formato", 0); }
    static int musica(Context c) { return prefs(c).getInt("musica", 0); }
    static int volumenMsu(Context c) { return prefs(c).getInt("volumen_msu", 100); }
    static int opacidad(Context c) { return prefs(c).getInt("opacidad", 45); }
    static int tamano(Context c) { return prefs(c).getInt("tamano", 100); }

    static boolean opcion(Context c, String clave) {
        for (Opcion[] g : new Opcion[][] { JUEGO, PANTALLA, MEJORAS, CONTROLES })
            for (Opcion o : g) if (o.clave.equals(clave)) return b(c, o);
        throw new IllegalArgumentException(clave);
    }

    private static String v(boolean x) { return x ? "1" : "0"; }

    /** Escribe zelda3.ini en la carpeta de datos. */
    static void escribirIni(Context c) throws IOException {
        File dir = Datos.carpeta(c);
        StringBuilder s = new StringBuilder();
        s.append("# Generado por Cerdita de Leyenda: cambia las opciones desde el lanzador\n");
        s.append("[General]\n");
        s.append("Autosave = ").append(v(opcion(c, "autoguardado"))).append('\n');
        String ar = FORMATOS[formato(c)];
        boolean y240 = opcion(c, "alto240");
        s.append("ExtendedAspectRatio = ").append(y240 ? "extend_y, " : "").append(ar).append('\n');
        s.append("DisableFrameDelay = 0\n");
        String idioma = idioma(c);
        if (!"us".equals(idioma)) s.append("Language = ").append(idioma).append('\n');

        s.append("[Graphics]\n");
        s.append("WindowSize = Auto\nFullscreen = 1\nWindowScale = 1\nNewRenderer = 1\n");
        s.append("OutputMethod = SDL\nShader =\n");
        for (Opcion o : PANTALLA) if (o.ini != null) s.append(o.ini).append(" = ").append(v(b(c, o))).append('\n');

        s.append("[Sound]\nEnableAudio = 1\nAudioChannels = 2\nAudioSamples = 1024\n");
        int m = musica(c);
        String fmt = Datos.formatoMsu(c); // "pcm", "opuz" o null
        if (m == 0 || fmt == null) {
            s.append("AudioFreq = 44100\nEnableMSU = false\n");
        } else {
            boolean opuz = fmt.equals("opuz");
            s.append("AudioFreq = ").append(opuz ? 48000 : 44100).append('\n');
            String modo = (m == 2 ? "deluxe" : "true");
            if (opuz) modo = (m == 2 ? "deluxe-opuz" : "opuz");
            s.append("EnableMSU = ").append(modo).append('\n');
        }
        s.append("MSUPath = msu/alttp_msu-\n");
        s.append("ResumeMSU = ").append(v(opcion(c, "retomar_msu"))).append('\n');
        s.append("MSUVolume = ").append(volumenMsu(c)).append("%\n");

        s.append("[Features]\n");
        for (Opcion[] g : new Opcion[][] { JUEGO, MEJORAS })
            for (Opcion o : g) if (o.ini != null && !o.ini.equals("Autosave"))
                s.append(o.ini).append(" = ").append(v(b(c, o))).append('\n');

        // Teclas que envían los botones en pantalla (Mando.java): las del zelda3.ini original
        s.append("[KeyMap]\n");
        s.append("Controls = Up, Down, Left, Right, Right Shift, Return, x, z, s, a, c, v\n");
        s.append("[GamepadMap]\n");
        s.append("Controls = DpadUp, DpadDown, DpadLeft, DpadRight, Back, Start, B, A, Y, X, Lb, Rb\n");

        try (FileOutputStream f = new FileOutputStream(new File(dir, "zelda3.ini"))) {
            f.write(s.toString().getBytes(StandardCharsets.UTF_8));
        }
    }
}
