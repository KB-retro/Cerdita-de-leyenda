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
        long[] tiempo = tiempo(c);
        Ficha[] fichas = fichas(sram);
        for (int k = 0; k < 3; k++) {
            Ficha p = fichas[k];
            if (p == null) continue;
            s.append("  Partida ").append(k + 1).append(": ").append(duracion(tiempo[k])).append(" de juego · ")
                .append(p.muertes).append(p.muertes == 1 ? " muerte" : " muertes").append('\n')
                .append("    ").append(p.porcentaje()).append(" % completado: ").append(p.corazones()).append(" ♥, ")
                .append(p.colgantes).append("/3 colgantes, ").append(p.cristales).append("/7 cristales, ")
                .append(p.objetos).append('/').append(Ficha.OBJETOS).append(" objetos\n");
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


    /**
     * Lo que dice la partida guardada de cada archivo (null si está vacío). Direcciones de la SRAM = las de
     * variables.h menos 0x7ef000, en el archivo k a k*0x500.
     */
    static final class Ficha {
        /** Objetos del menú (+0x340-0x357 sin el índice de botella, con guantes 2 niveles) y 4 botellas. */
        static final int OBJETOS = 22 + 2 + 4;
        /** Para el %: objetos, espada 4, escudo 3, túnica 2, 17 corazones más, 3 colgantes y 7 cristales. */
        private static final int TOTAL = OBJETOS + 4 + 3 + 2 + 17 + 3 + 7;

        int muertes, cuartos, colgantes, cristales, objetos, espada, escudo, tunica;

        /** Corazones con los trozos: «14¾». */
        String corazones() {
            return (cuartos / 4) + new String[] { "", "¼", "½", "¾" }[cuartos % 4];
        }

        int porcentaje() {
            double hecho = objetos + espada + escudo + tunica + Math.max(0, cuartos - 12) / 4.0 + colgantes + cristales;
            return (int) Math.min(100, Math.floor(hecho * 100 / TOTAL));
        }
    }

    static Ficha[] fichas(File sram) {
        Ficha[] f = new Ficha[3];
        if (!sram.isFile() || sram.length() < 0x1000) return f;
        byte[] b = new byte[0x1000];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(sram))) {
            in.readFully(b);
        } catch (IOException e) { return f; }
        for (int k = 0; k < 3; k++) {
            int o = k * 0x500;
            if (palabra(b, o + 0x3e5) != 0x55aa) continue;
            Ficha p = new Ficha();
            // muertes, como las cuenta el juego para el final: por mazmorra en +0x3e7 (14 palabras; la 4 repite
            // el contador), el contador desde la última en +0x403 y, ya acabado, el total en +0x405
            p.muertes = palabra(b, o + 0x405);
            if (p.muertes == 0xffff) {
                p.muertes = palabra(b, o + 0x403);
                for (int i = 0; i < 14; i++)
                    if (i != 4) p.muertes += palabra(b, o + 0x3e7 + 2 * i);
            }
            for (int a = 0x340; a <= 0x357; a++) {
                if (a == 0x34f) continue;   // índice de la botella elegida
                int v = b[o + a] & 0xff;
                if (a == 0x354) p.objetos += Math.min(v, 2);   // guante, manoplas
                else if (v != 0) p.objetos++;
            }
            for (int a = 0x35c; a <= 0x35f; a++)
                if (b[o + a] != 0) p.objetos++;   // botellas
            p.espada = acotar(b[o + 0x359] & 0xff, 4);
            p.escudo = acotar(b[o + 0x35a] & 0xff, 3);
            p.tunica = acotar(b[o + 0x35b] & 0xff, 2);
            p.cuartos = (b[o + 0x36c] & 0xff) / 8 * 4 + Math.min(3, b[o + 0x36b] & 0xff);
            p.colgantes = Integer.bitCount(b[o + 0x374] & 0x07);
            p.cristales = Integer.bitCount(b[o + 0x37a] & 0x7f);
            f[k] = p;
        }
        return f;
    }

    /** La ranura (0-19) del estado guardado más reciente, o -1. */
    static int ultimoEstado(Context c) {
        File d = Datos.saves(c);
        int mejor = -1;
        long cuando = 0;
        for (int i = 0; i < 20; i++) {
            File e = new File(d, "save" + i + ".sav");
            if (e.isFile() && e.length() > 0 && e.lastModified() > cuando) { cuando = e.lastModified(); mejor = i; }
        }
        return mejor;
    }

    /** Para el resumen de la sesión: segundos, muertes, cuartos de corazón, colgantes, cristales y objetos. */
    static long[] totales(Context c) {
        long[] t = new long[6];
        long[] seg = tiempo(c);
        Ficha[] f = fichas(new File(Datos.saves(c), "sram.dat"));
        for (int k = 0; k < 3; k++) {
            t[0] += seg[k];
            if (f[k] == null) continue;
            t[1] += f[k].muertes; t[2] += f[k].cuartos; t[3] += f[k].colgantes; t[4] += f[k].cristales; t[5] += f[k].objetos;
        }
        return t;
    }

    private static int acotar(int v, int max) { return v > max ? 0 : v; }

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
