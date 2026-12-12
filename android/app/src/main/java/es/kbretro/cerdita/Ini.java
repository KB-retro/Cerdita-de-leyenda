package es.kbretro.cerdita;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Edita zelda3.ini sin tocar el resto: conserva comentarios, orden y las opciones que cambia el menú
 * del juego (Zelda3 HD escribe en el mismo archivo).
 */
final class Ini {
    private final File archivo;
    private final List<String> lineas = new ArrayList<>();

    Ini(File archivo) throws IOException {
        this.archivo = archivo;
        if (archivo.isFile()) {
            // sin java.nio.file (Android 8+): así también va en Android 7
            byte[] b = new byte[(int) archivo.length()];
            try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(archivo))) {
                in.readFully(b);
            }
            for (String l : new String(b, StandardCharsets.UTF_8).split("\r?\n", -1))
                lineas.add(l);
        }
    }

    private static String seccionDe(String l) {
        String t = l.trim();
        return t.startsWith("[") && t.endsWith("]") ? t.substring(1, t.length() - 1).trim() : null;
    }

    private static String claveDe(String l) {
        String t = l.trim();
        if (t.isEmpty() || t.startsWith("#") || t.startsWith(";")) return null;
        int i = t.indexOf('=');
        return i < 0 ? null : t.substring(0, i).trim();
    }

    /** Índice de la línea "clave = ..." dentro de la sección, o -1. */
    private int buscar(String seccion, String clave) {
        String actual = null;
        for (int i = 0; i < lineas.size(); i++) {
            String s = seccionDe(lineas.get(i));
            if (s != null) { actual = s; continue; }
            if (seccion.equalsIgnoreCase(actual) && clave.equalsIgnoreCase(claveDe(lineas.get(i)))) return i;
        }
        return -1;
    }

    String get(String seccion, String clave, String porDefecto) {
        int i = buscar(seccion, clave);
        if (i < 0) return porDefecto;
        String l = lineas.get(i);
        return l.substring(l.indexOf('=') + 1).trim();
    }

    boolean getBool(String seccion, String clave, boolean porDefecto) {
        String v = get(seccion, clave, null);
        if (v == null || v.isEmpty()) return porDefecto;
        return v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes");
    }

    int getInt(String seccion, String clave, int porDefecto) {
        try {
            return Integer.parseInt(get(seccion, clave, "").replace("%", "").trim());
        } catch (NumberFormatException e) {
            return porDefecto;
        }
    }

    void set(String seccion, String clave, String valor) {
        int i = buscar(seccion, clave);
        String linea = clave + " = " + valor;
        if (i >= 0) { lineas.set(i, linea); return; }
        // al final de la sección (antes de las líneas en blanco finales), o una sección nueva
        int ini = -1, fin = lineas.size();
        for (int k = 0; k < lineas.size(); k++) {
            String s = seccionDe(lineas.get(k));
            if (s == null) continue;
            if (ini >= 0) { fin = k; break; }
            if (s.equalsIgnoreCase(seccion)) ini = k;
        }
        if (ini < 0) {
            lineas.add("");
            lineas.add("[" + seccion + "]");
            lineas.add(linea);
            return;
        }
        int pos = fin;
        while (pos > ini + 1 && lineas.get(pos - 1).trim().isEmpty()) pos--;
        lineas.add(pos, linea);
    }

    void set(String seccion, String clave, boolean valor) { set(seccion, clave, valor ? "1" : "0"); }

    /** Comenta la opción (el juego usa entonces su valor por defecto). */
    void quitar(String seccion, String clave) {
        int i = buscar(seccion, clave);
        if (i >= 0) lineas.set(i, "# " + lineas.get(i).trim());
    }

    void guardar() throws IOException {
        File tmp = new File(archivo.getPath() + ".tmp");
        try (FileOutputStream f = new FileOutputStream(tmp)) {
            f.write(String.join("\n", lineas).getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(archivo)) throw new IOException("No se pudo guardar " + archivo.getName());
    }
}
