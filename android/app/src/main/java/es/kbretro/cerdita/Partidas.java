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
                if (e.isDirectory() || !(nombre.equals("sram.dat") || nombre.matches("save\\d{1,2}\\.sav"))) continue;
                File tmp = new File(d, nombre + ".part");
                try (OutputStream o = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[1 << 16];
                    for (int k; (k = z.read(buf)) > 0; ) o.write(buf, 0, k);
                }
                File f = new File(d, nombre);
                if (f.isFile()) f.renameTo(new File(d, nombre + ".bak"));
                if (!tmp.renameTo(f)) throw new IOException("No se pudo guardar " + nombre);
                n++;
            }
        }
        if (n == 0) throw new IOException("Ese .zip no tiene partidas");
        return n;
    }
}
