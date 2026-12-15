package es.kbretro.cerdita;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Carpeta de datos del juego (Android/data/es.kbretro.cerdita/files):
 *   zelda3_assets.dat  datos generados desde tu ROM (vienen en tu APK o los importas)
 *   idiomas.txt        idiomas que contiene ese zelda3_assets.dat
 *   zelda3.ini         lo escribe Ajustes antes de cada partida
 *   saves/             partidas (sram.dat) y estados guardados
 *   msu/               pistas alttp_msu-N.pcm u .opuz
 */
final class Datos {
    private Datos() {}

    static final String ASSETS = "zelda3_assets.dat";

    interface Progreso { void avance(String texto); }

    private static File carpeta;

    /**
     * Android/data/es.kbretro.cerdita/files si se puede escribir en ella; si no (en algunas consolas,
     * como la RG Rotate, daba EACCES: carpeta que dejó otra instalación con otro usuario), la interna
     * de la app. Una vez elegida la interna se queda (marca «usar_interna»), para no perder los datos.
     */
    static synchronized File carpeta(Context c) {
        if (carpeta != null) return carpeta;
        File interna = c.getFilesDir();
        interna.mkdirs();
        File marca = new File(interna, "usar_interna");
        File d = marca.exists() ? null : c.getExternalFilesDir(null);
        // Solo se cambia si allí aún no hay datos del juego (nunca ha funcionado): a quien ya juega no le
        // afecta aunque la prueba fallase por un momento (y no se separa de sus partidas)
        if (d != null && !new File(d, ASSETS).isFile() && !sePuedeEscribir(d)) d = null;
        if (d == null) {
            d = interna;
            try { marca.createNewFile(); } catch (IOException ignored) {}
        }
        carpeta = d;
        return d;
    }

    private static boolean sePuedeEscribir(File d) {
        d.mkdirs();
        File prueba = new File(d, ".prueba");
        try (FileOutputStream o = new FileOutputStream(prueba)) {
            o.write(1);
        } catch (IOException e) {
            return false;
        }
        prueba.delete();
        File sh = new File(d, "shaders");  // una carpeta vieja de otro usuario también fallaba
        if (!sh.exists()) return true;
        if (!sh.isDirectory()) return false;
        File p2 = new File(sh, ".prueba");
        try (FileOutputStream o = new FileOutputStream(p2)) {
            o.write(1);
        } catch (IOException e) {
            return false;
        }
        p2.delete();
        return true;
    }

    static File msu(Context c) { return new File(carpeta(c), "msu"); }
    static File saves(Context c) { return new File(carpeta(c), "saves"); }

    static boolean hayDatos(Context c) {
        File f = new File(carpeta(c), ASSETS);
        return f.isFile() && f.length() > 100000;
    }

    static boolean tieneEspanol(Context c) {
        return idiomas(c).contains("es");
    }

    static List<String> idiomas(Context c) {
        List<String> r = new ArrayList<>();
        File f = new File(carpeta(c), "idiomas.txt");
        if (!f.isFile()) return r;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String l; (l = br.readLine()) != null; ) { l = l.trim(); if (!l.isEmpty()) r.add(l); }
        } catch (IOException ignored) {}
        return r;
    }

    /** "pcm", "opuz" o null si no hay pistas MSU. */
    static String formatoMsu(Context c) {
        File[] fs = msu(c).listFiles();
        if (fs == null) return null;
        int pcm = 0, opuz = 0;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith("alttp_msu-") && n.endsWith(".pcm")) pcm++;
            if (n.startsWith("alttp_msu-") && n.endsWith(".opuz")) opuz++;
        }
        if (pcm == 0 && opuz == 0) return null;
        return opuz > pcm ? "opuz" : "pcm";
    }

    static int pistasMsu(Context c) {
        File[] fs = msu(c).listFiles();
        int n = 0;
        if (fs != null) for (File f : fs) if (f.getName().startsWith("alttp_msu-")) n++;
        return n;
    }

    /** Pack MSU Deluxe (como Zelda Deluxe Orchestral): trae pistas extra, numeradas por encima de 61. */
    static boolean msuDeluxe(Context c) {
        File[] fs = msu(c).listFiles();
        if (fs != null) for (File f : fs) {
            String n = f.getName();
            if (!n.startsWith("alttp_msu-")) continue;
            int punto = n.indexOf('.');
            try { if (Integer.parseInt(n.substring(10, punto < 0 ? n.length() : punto)) > 61) return true; }
            catch (NumberFormatException ignored) { }
        }
        return false;
    }

    /** ¿Hay que copiar lo que trae el APK? (primera vez, o el APK se ha actualizado) */
    static boolean hayQuePreparar(Context c) {
        if (Ajustes.prefs(c).getLong("datos_apk", -1) != versionApk(c)) return true;
        return !hayDatos(c) && enApk(c, ASSETS);  // p. ej. si la carpeta de datos ha cambiado
    }

    private static long versionApk(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.lastUpdateTime;
        } catch (Exception e) { return 0; }
    }

    private static boolean enApk(Context c, String nombre) {
        try {
            String[] lista = c.getAssets().list("");
            if (lista != null) for (String s : lista) if (s.equals(nombre)) return true;
        } catch (IOException ignored) {}
        return false;
    }

    /** Copia una carpeta de los assets del APK (recursiva). */
    private static void copiarCarpeta(Context c, String origen, File destino) throws IOException {
        String[] hijos = c.getAssets().list(origen);
        if (hijos == null || hijos.length == 0) {
            copiar(c.getAssets().open(origen), destino);
            return;
        }
        if (destino.isFile()) destino.delete();
        destino.mkdirs();
        for (String h : hijos) copiarCarpeta(c, origen + "/" + h, new File(destino, h));
    }

    /**
     * Copia a la carpeta de datos lo que trae el APK: los shaders de Zelda3 HD y, si los lleva,
     * los datos del juego y el pack MSU.
     */
    static void prepararDesdeApk(Context c, Progreso p) throws IOException {
        if (!hayQuePreparar(c)) return;
        File dir = carpeta(c);
        p.avance("Preparando los shaders…");
        try {
            copiarCarpeta(c, "zelda3/shaders", new File(dir, "shaders"));
        } catch (IOException e) {
            // sin shaders el juego va igual (sin filtro): que no impida copiar los datos del juego
            android.util.Log.w("Cerdita", "shaders", e);
        }
        if (enApk(c, ASSETS)) {
            p.avance("Preparando los datos del juego…");
            copiar(c.getAssets().open(ASSETS), new File(dir, ASSETS));
            try {
                copiar(c.getAssets().open("idiomas.txt"), new File(dir, "idiomas.txt"));
            } catch (IOException e) {
                new File(dir, "idiomas.txt").delete();
            }
        }
        String[] pistas = c.getAssets().list("msu");
        if (pistas != null && pistas.length > 0) {
            File m = msu(c);
            m.mkdirs();
            File[] viejas = m.listFiles();
            if (viejas != null) for (File f : viejas) f.delete();
            int i = 0;
            for (String s : pistas) {
                p.avance("Copiando la música MSU: " + (++i) + " de " + pistas.length + "…");
                copiar(c.getAssets().open("msu/" + s), new File(m, s));
            }
            activarMsu(c);
        }
        Ajustes.prepararIni(c);
        Ajustes.prefs(c).edit().putLong("datos_apk", versionApk(c)).apply();
    }

    /** Tras añadir un pack MSU: si la música estaba en «Original», pasa a MSU-1. */
    static void activarMsu(Context c) throws IOException {
        Ajustes.prepararIni(c);
        Ini ini = Ajustes.abrir(c);
        if (Ajustes.musica(ini) == 0) {
            Ajustes.setMusica(c, ini, Ajustes.musicaPorDefecto(c));
            ini.guardar();
        }
    }

    /** Importa un zelda3_assets.dat elegido por el usuario (generado en el PC con tools/make_assets.sh). */
    static void importarDatos(Context c, Uri uri) throws IOException {
        File dir = carpeta(c);
        File tmp = new File(dir, ASSETS + ".tmp");
        copiar(c.getContentResolver().openInputStream(uri), tmp);
        if (tmp.length() < 100000) { tmp.delete(); throw new IOException("Ese archivo no es un zelda3_assets.dat"); }
        if (!tmp.renameTo(new File(dir, ASSETS))) throw new IOException("No se pudo guardar");
        // Sin lista de idiomas: se ofrecen todos y el juego usa inglés si falta el elegido
        try (FileOutputStream f = new FileOutputStream(new File(dir, "idiomas.txt"))) {
            f.write("us\nes\n".getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final Pattern PISTA = Pattern.compile("^(.*?)[-_ ]?(\\d+)\\.(pcm|opuz)$", Pattern.CASE_INSENSITIVE);

    /**
     * Copia un pack MSU-1 desde una carpeta elegida con el selector de Android. Acepta cualquier
     * prefijo (alttp_msu-1.pcm, zelda3-1.pcm, …) y lo guarda como msu/alttp_msu-N.ext.
     */
    static int importarMsu(Context c, Uri arbol, Progreso p) throws IOException {
        ContentResolver cr = c.getContentResolver();
        Uri hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, DocumentsContract.getTreeDocumentId(arbol));
        List<String[]> pistas = new ArrayList<>(); // {docId, numero, ext}
        try (Cursor cur = cr.query(hijos, new String[] {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME }, null, null, null)) {
            if (cur != null) while (cur.moveToNext()) {
                Matcher m = PISTA.matcher(cur.getString(1));
                if (m.matches()) pistas.add(new String[] { cur.getString(0), m.group(2), m.group(3).toLowerCase(java.util.Locale.ROOT) });
            }
        }
        if (pistas.isEmpty()) throw new IOException("En esa carpeta no hay pistas .pcm ni .opuz");
        File dir = msu(c);
        dir.mkdirs();
        File[] viejas = dir.listFiles();
        if (viejas != null) for (File f : viejas) f.delete();
        int i = 0;
        for (String[] t : pistas) {
            i++;
            p.avance("Copiando pista " + i + " de " + pistas.size() + "…");
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(arbol, t[0]);
            copiar(cr.openInputStream(doc), new File(dir, "alttp_msu-" + Integer.parseInt(t[1]) + "." + t[2]));
        }
        return pistas.size();
    }

    static void copiar(InputStream in, File destino) throws IOException {
        if (in == null) throw new IOException("No se puede leer el archivo");
        File padre = destino.getParentFile();
        if (padre != null) padre.mkdirs();
        File tmp = new File(destino.getPath() + ".part");
        if (tmp.isDirectory()) borrar(tmp);
        try (InputStream i = in; OutputStream o = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = i.read(buf)) > 0; ) o.write(buf, 0, n);
        }
        if (destino.isDirectory()) borrar(destino); else destino.delete();
        if (!tmp.renameTo(destino)) throw new IOException("No se pudo guardar " + destino.getName());
    }

    private static void borrar(File f) {
        File[] hs = f.listFiles();
        if (hs != null) for (File h : hs) borrar(h);
        f.delete();
    }
}
