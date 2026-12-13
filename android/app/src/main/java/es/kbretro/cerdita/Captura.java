package es.kbretro.cerdita;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Captura de pantalla desde la pausa: el juego escribe la imagen tal cual (captura.ppm, sin shader, ver el
 * parche) y aquí se amplía sin suavizar a ~1080 líneas y se guarda en PNG en la galería (Imágenes/Zelda HD;
 * en Android 9 o anterior, en la carpeta de la app, que no pide permisos).
 */
final class Captura {
    private Captura() {}

    static File archivo(Context c) { return new File(Datos.carpeta(c), "captura.ppm"); }

    /** Espera a que el juego escriba la captura (hasta 3 s) y la guarda. Devuelve dónde, o lanza el error. */
    static String guardar(Context c) throws Exception {
        File ppm = archivo(c);
        long hasta = System.currentTimeMillis() + 3000;
        while (!ppm.isFile()) {
            if (System.currentTimeMillis() > hasta) throw new IOException("el juego no ha mandado la imagen");
            Thread.sleep(50);
        }
        Bitmap bm;
        try { bm = leer(ppm); } finally { ppm.delete(); }
        int escala = Math.max(1, Math.round(1080f / bm.getHeight()));
        if (escala > 1) {
            Bitmap grande = Bitmap.createScaledBitmap(bm, bm.getWidth() * escala, bm.getHeight() * escala, false);
            bm.recycle();
            bm = grande;
        }
        String nombre = "ZeldaHD_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".png";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, nombre);
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Zelda HD");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("la galería no la acepta");
                try (OutputStream o = c.getContentResolver().openOutputStream(uri)) {
                    if (o == null || !bm.compress(Bitmap.CompressFormat.PNG, 100, o)) throw new IOException("no se pudo escribir");
                }
                v.clear();
                v.put(MediaStore.Images.Media.IS_PENDING, 0);
                c.getContentResolver().update(uri, v, null, null);
                return "Imágenes/Zelda HD";
            }
            File dir = c.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (dir == null) dir = new File(Datos.carpeta(c), "capturas");
            dir.mkdirs();
            try (OutputStream o = new FileOutputStream(new File(dir, nombre))) {
                bm.compress(Bitmap.CompressFormat.PNG, 100, o);
            }
            return dir.getPath();
        } finally {
            bm.recycle();
        }
    }

    /** PPM binario (P6) de 8 bits. */
    private static Bitmap leer(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            if (!"P6".equals(palabra(in))) throw new IOException("captura no válida");
            int w = Integer.parseInt(palabra(in)), h = Integer.parseInt(palabra(in));
            palabra(in);   // 255
            byte[] rgb = new byte[w * h * 3];
            in.readFully(rgb);
            int[] px = new int[w * h];
            for (int i = 0; i < px.length; i++)
                px[i] = 0xFF000000 | (rgb[i * 3] & 0xff) << 16 | (rgb[i * 3 + 1] & 0xff) << 8 | (rgb[i * 3 + 2] & 0xff);
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        }
    }

    /** Palabra de la cabecera; tras la última se come solo un separador (luego van los píxeles). */
    private static String palabra(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        int b;
        while ((b = in.read()) >= 0 && Character.isWhitespace(b)) { }
        while (b >= 0 && !Character.isWhitespace(b)) { s.append((char) b); b = in.read(); }
        return s.toString();
    }
}
