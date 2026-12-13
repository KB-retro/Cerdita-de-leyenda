package es.kbretro.cerdita;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Resumen de la sesión al volver al lanzador: lo jugado, las muertes y lo conseguido desde que se pulsó Jugar,
 * y lo jugado hoy. Antes de jugar se apuntan los totales (en preferencias del lanzador: el lanzador puede
 * cerrarse mientras se juega) y al volver se comparan con los de saves/tiempo.txt y la SRAM.
 */
final class Sesion {
    private Sesion() { }

    private static final String[] CAMPOS = { "seg", "muertes", "cuartos", "colgantes", "cristales", "objetos" };

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sesion", Context.MODE_PRIVATE); }

    static void empezar(Context c) {
        long[] t = Partidas.totales(c);
        SharedPreferences.Editor e = prefs(c).edit().putBoolean("abierta", true);
        for (int i = 0; i < CAMPOS.length; i++) e.putLong(CAMPOS[i], t[i]);
        e.apply();
    }

    /** El texto del resumen (null si no se venía de jugar o no se jugó). */
    static String terminar(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("abierta", false)) return null;
        long[] t = Partidas.totales(c);
        long[] d = new long[CAMPOS.length];
        for (int i = 0; i < CAMPOS.length; i++) d[i] = Math.max(0, t[i] - p.getLong(CAMPOS[i], t[i]));
        String dia = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
        long hoy = (dia.equals(p.getString("dia", "")) ? p.getLong("hoy", 0) : 0) + d[0];
        p.edit().putBoolean("abierta", false).putString("dia", dia).putLong("hoy", hoy).apply();
        if (d[0] < 30) return null;   // solo el título o la selección de partida
        StringBuilder s = new StringBuilder("Esta sesión: ").append(Partidas.duracion(d[0]));
        s.append(" · ").append(d[1]).append(d[1] == 1 ? " muerte" : " muertes");
        if (d[2] > 0) s.append(" · +").append(d[2] % 4 == 0 ? (d[2] / 4) + (d[2] == 4 ? " corazón" : " corazones")
            : d[2] + (d[2] == 1 ? " trozo de corazón" : " trozos de corazón"));
        if (d[3] > 0) s.append(" · +").append(d[3]).append(d[3] == 1 ? " colgante" : " colgantes");
        if (d[4] > 0) s.append(" · +").append(d[4]).append(d[4] == 1 ? " cristal" : " cristales");
        if (d[5] > 0) s.append(" · +").append(d[5]).append(d[5] == 1 ? " objeto" : " objetos");
        if (hoy > d[0]) s.append("\nHoy: ").append(Partidas.duracion(hoy));
        return s.toString();
    }
}
