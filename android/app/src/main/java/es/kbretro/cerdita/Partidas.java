package es.kbretro.cerdita;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.Date;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Partidas en saves/: sram.dat (las tres partidas del juego, como en la consola) y save0..save19.sav
 * (estados: el 0 es el del autoguardado; las ranuras del menú del juego son 1-20 = save0-19).
 * Copia de seguridad en un .zip y restauración desde él.
 */
final class Partidas {
    private Partidas() {}

    static String resumen(Context c) {
        File d = Datos.saves(c);
        DateFormat f = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        StringBuilder s = new StringBuilder();
        File sram = new File(d, "sram.dat");
        s.append("Partidas del juego: ").append(sram.isFile() ? f.format(new Date(sram.lastModified())) : "ninguna todavía").append('\n');
        boolean[] validas = validas(sram);
        long[] tiempo = tiempo(c);
        int[] muertes = muertes(sram);
        for (int k = 0; k < 3; k++)
            if (validas[k]) {
                s.append("  Partida ").append(k + 1).append(": ").append(duracion(tiempo[k])).append(" de juego");
                if (muertes[k] >= 0) s.append(" · ").append(muertes[k]).append(muertes[k] == 1 ? " muerte" : " muertes");
                s.append('\n');
            }
        File auto = new File(d, "save0.sav");
        if (auto.isFile()) s.append("Continuar donde lo dejaste: ").append(f.format(new Date(auto.lastModified()))).append('\n');
        int n = 0;
        StringBuilder r = new StringBuilder();
        for (int i = 1; i < 20; i++) {
            File e = new File(d, "save" + i + ".sav");
            if (!e.isFile()) continue;
            n++;
            r.append("  Ranura ").append(i + 1).append(": ").append(f.format(new Date(e.lastModified()))).append('\n');
        }
        s.append(n == 0 ? "Estados guardados: ninguno\n" : "Estados guardados:\n" + r);
        return s.toString().trim();
    }

    /** Partidas 1-3 que existen en sram.dat (marca 0x55AA de cada una, como la selección de partida). */
    static boolean[] validas(File sram) {
        boolean[] v = new boolean[3];
        if (!sram.isFile() || sram.length() < 0x1000) return v;
        byte[] b = new byte[0x1000];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(sram))) {
            in.readFully(b);
        } catch (IOException e) { return v; }
        for (int k = 0; k < 3; k++) {
            int o = k * 0x500 + 0x3e5;
            v[k] = (b[o] & 0xff) == 0xaa && (b[o + 1] & 0xff) == 0x55;
        }
        return v;
    }

    /**
     * Muertes de cada partida, como las cuenta el juego para el final: por mazmorra en +0x3e7 (14 palabras; la 4
     * repite el contador), el contador desde la última en +0x403 y, ya acabado, el total en +0x405. -1 si no vale.
     */
    static int[] muertes(File sram) {
        int[] m = { -1, -1, -1 };
        if (!sram.isFile() || sram.length() < 0x1000) return m;
        byte[] b = new byte[0x1000];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(sram))) {
            in.readFully(b);
        } catch (IOException e) { return m; }
        for (int k = 0; k < 3; k++) {
            int base = k * 0x500, total = palabra(b, base + 0x405);
            if (total == 0xffff) {
                total = palabra(b, base + 0x403);
                for (int i = 0; i < 14; i++)
                    if (i != 4) total += palabra(b, base + 0x3e7 + 2 * i);
            }
            m[k] = total;
        }
        return m;
    }

    private static int palabra(byte[] b, int o) { return (b[o] & 0xff) | (b[o + 1] & 0xff) << 8; }

    /** Segundos jugados en cada partida (saves/tiempo.txt, lo escribe el juego). */
    static long[] tiempo(Context c) {
        long[] t = new long[3];
        File f = new File(Datos.saves(c), "tiempo.txt");
        if (!f.isFile()) return t;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
            String[] p = r.readLine().trim().split("\\s+");
            for (int k = 0; k < 3 && k < p.length; k++) t[k] = Long.parseLong(p[k]);
        } catch (Exception ignored) { }
        return t;
    }

    static String duracion(long seg) {
        long h = seg / 3600, m = seg / 60 % 60;
        return h > 0 ? h + " h " + m + " min" : m + " min";
    }

    static int exportar(Context c, Uri destino) throws IOException {
        File d = Datos.saves(c);
        File[] archivos = d.listFiles();
        int n = 0;
        try (OutputStream o = c.getContentResolver().openOutputStream(destino);
             ZipOutputStream z = new ZipOutputStream(o)) {
            if (archivos != null) for (File f : archivos) {
                if (!f.isFile()) continue;
                z.putNextEntry(new ZipEntry("saves/" + f.getName()));
                try (InputStream i = new FileInputStream(f)) {
                    byte[] buf = new byte[1 << 16];
                    for (int k; (k = i.read(buf)) > 0; ) z.write(buf, 0, k);
                }
                z.closeEntry();
                n++;
            }
        }
        return n;
    }

    static int importar(Context c, Uri origen) throws IOException {
        File d = Datos.saves(c);
        d.mkdirs();
        int n = 0;
        try (InputStream in = c.getContentResolver().openInputStream(origen);
             ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String nombre = new File(e.getName()).getName();   // sin carpetas (y sin "../")
                if (e.isDirectory() || !(nombre.equals("sram.dat") || nombre.equals("tiempo.txt") || nombre.matches("save\\d{1,2}\\.sav"))) continue;
                File tmp = new File(d, nombre + ".part");
                try (OutputStream o = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[1 << 16];
                    for (int k; (k = z.read(buf)) > 0; ) o.write(buf, 0, k);
                }
                File f = new File(d, nombre);
                if (f.isFile()) f.renameTo(new File(d, nombre + ".bak"));
                if (!tmp.renameTo(f)) throw new IOException("No se pudo guardar " + nombre);
                if (!nombre.equals("tiempo.txt")) n++;
            }
        }
        if (n == 0) throw new IOException("Ese .zip no tiene partidas");
        return n;
    }
}
