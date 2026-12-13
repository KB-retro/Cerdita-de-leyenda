package es.kbretro.cerdita;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Las capturas de pantalla hechas desde la pausa (Captura.java): cuadrícula de miniaturas y, al tocar una, la
 * imagen entera con anterior/siguiente, compartir y borrar. Con mando: cruceta, A abre, B vuelve.
 * En Android 10+ son las de Imágenes/Zelda HD que guardó la app (tras reinstalarla, Android ya no deja verlas
 * sin permiso: siguen en la galería); antes, las de la carpeta de la app.
 */
public class Capturas extends Activity {
    private final List<Uri> lista = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private GridLayout rejilla;
    private TextView titulo;
    private FrameLayout visor;
    private ImageView imagen;
    private int actual = -1;
    private Fondo fondo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout raiz = new FrameLayout(this);
        fondo = new Fondo(this);
        raiz.addView(fondo);
        View velo = new View(this);
        velo.setBackgroundColor(0x99000010);
        raiz.addView(velo);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(12), dp(24), dp(12));
        titulo = Ui.texto(this, "Capturas", 20, Ui.ORO, true);
        titulo.setPadding(dp(4), 0, 0, dp(8));
        col.addView(titulo);
        ScrollView sv = new ScrollView(this);
        rejilla = new GridLayout(this);
        rejilla.setColumnCount(getResources().getConfiguration().screenWidthDp >= 720 ? 4 : 3);
        sv.addView(rejilla);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView ayuda = Ui.ayudaBotones(this, "✥ Elegir    Ⓐ Ver    Ⓑ Volver");
        ayuda.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        la.gravity = Gravity.CENTER_HORIZONTAL;
        la.topMargin = dp(8);
        col.addView(ayuda, la);
        raiz.addView(col);

        // visor a pantalla completa
        visor = new FrameLayout(this);
        visor.setBackgroundColor(0xF0000000);
        visor.setVisibility(View.GONE);
        imagen = new ImageView(this);
        imagen.setScaleType(ImageView.ScaleType.FIT_CENTER);
        visor.addView(imagen, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout barra = new LinearLayout(this);
        barra.setGravity(Gravity.CENTER);
        String[] nombres = { "◀", "▶", "Compartir", "Borrar", "Cerrar" };
        Runnable[] acciones = { () -> mover(-1), () -> mover(1), this::compartir, this::borrar, this::cerrarVisor };
        for (int i = 0; i < nombres.length; i++) {
            TextView t = Ui.boton(this, nombres[i], false);
            Runnable r = acciones[i];
            t.setOnClickListener(v -> r.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
            lp.setMargins(dp(5), 0, dp(5), 0);
            barra.addView(t, lp);
        }
        FrameLayout.LayoutParams lb = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lb.bottomMargin = dp(12);
        visor.addView(barra, lb);
        raiz.addView(visor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(raiz);
        Ui.pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        fondo.setActivo(true);
        Melodia.sonar(this);
        cargar();
    }

    @Override protected void onPause() {
        super.onPause();
        fondo.setActivo(false);
        Melodia.pausar();
    }

    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (visor.getVisibility() == View.VISIBLE && e.getAction() == KeyEvent.ACTION_DOWN) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BUTTON_L1) { mover(-1); return true; }
            if (k == KeyEvent.KEYCODE_BUTTON_R1) { mover(1); return true; }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() {
        if (visor.getVisibility() == View.VISIBLE) cerrarVisor(); else finish();
    }

    // ------------------------------------------------------------------ lista

    private void cargar() {
        lista.clear();
        lista.addAll(buscar());
        titulo.setText(lista.isEmpty() ? "Capturas · todavía ninguna (se hacen desde la pausa del juego)"
            : "Capturas · " + lista.size());
        rejilla.removeAllViews();
        int cols = rejilla.getColumnCount();
        int ancho = (getResources().getDisplayMetrics().widthPixels - dp(48)) / cols - dp(8);
        int alto = ancho * 9 / 16;
        for (int i = 0; i < lista.size(); i++) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.marco(this, Ui.AZUL, 8));
            iv.setPadding(dp(4), dp(4), dp(4), dp(4));
            Ui.foco(iv, 8);
            int idx = i;
            iv.setOnClickListener(v -> abrir(idx));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = ancho;
            lp.height = alto;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            rejilla.addView(iv, lp);
            Uri u = lista.get(i);
            new Thread(() -> {
                Bitmap bm = miniatura(u, ancho);
                if (bm != null) ui.post(() -> iv.setImageBitmap(bm));
            }, "miniatura").start();
        }
        if (rejilla.getChildCount() > 0) rejilla.getChildAt(0).requestFocus();
    }

    private List<Uri> buscar() {
        List<Uri> r = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try (Cursor c = getContentResolver().query(base, new String[] { MediaStore.Images.Media._ID },
                    MediaStore.Images.Media.RELATIVE_PATH + " LIKE ? AND " + MediaStore.Images.Media.DISPLAY_NAME + " LIKE ?",
                    new String[] { Environment.DIRECTORY_PICTURES + "/Zelda HD%", "ZeldaHD_%" },
                    MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                if (c != null) while (c.moveToNext()) r.add(ContentUris.withAppendedId(base, c.getLong(0)));
            } catch (RuntimeException ignored) { }
        } else {
            File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            File[] fs = dir == null ? null : dir.listFiles((d, n) -> n.startsWith("ZeldaHD_") && n.endsWith(".png"));
            if (fs != null) {
                Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (File f : fs) r.add(Uri.fromFile(f));
            }
        }
        return r;
    }

    private Bitmap miniatura(Uri u, int ancho) {
        try {
            if (Build.VERSION.SDK_INT >= 29)
                return getContentResolver().loadThumbnail(u, new android.util.Size(ancho, ancho * 9 / 16), null);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            try (InputStream in = getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------------ visor

    private void abrir(int i) {
        if (i < 0 || i >= lista.size()) return;
        actual = i;
        visor.setVisibility(View.VISIBLE);
        Uri u = lista.get(i);
        imagen.setImageDrawable(null);
        new Thread(() -> {
            Bitmap bm = null;
            try (InputStream in = getContentResolver().openInputStream(u)) { bm = BitmapFactory.decodeStream(in); }
            catch (Exception ignored) { }
            Bitmap fin = bm;
            ui.post(() -> {
                if (actual != i || fin == null) return;
                BitmapDrawable d = new BitmapDrawable(getResources(), fin);
                d.setFilterBitmap(false);   // píxeles nítidos
                imagen.setImageDrawable(d);
            });
        }, "captura").start();
        visor.getChildAt(1).requestFocus();
        ((ViewGroup) visor.getChildAt(1)).getChildAt(1).requestFocus();
    }

    private void mover(int d) {
        if (lista.isEmpty()) return;
        abrir((actual + d + lista.size()) % lista.size());
    }

    private void cerrarVisor() {
        visor.setVisibility(View.GONE);
        imagen.setImageDrawable(null);
        if (actual >= 0 && actual < rejilla.getChildCount()) rejilla.getChildAt(actual).requestFocus();
        actual = -1;
    }

    private void compartir() {
        if (actual < 0) return;
        Uri u = lista.get(actual);
        if (Build.VERSION.SDK_INT < 29) {   // sin FileProvider: solo se dice dónde está
            Toast.makeText(this, "Está en " + u.getPath(), Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("image/png");
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Compartir captura"));
    }

    private void borrar() {
        if (actual < 0) return;
        Uri u = lista.get(actual);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setMessage("¿Borrar esta captura?")
            .setPositiveButton("Borrar", (dd, w) -> {
                boolean ok;
                try {
                    ok = "file".equals(u.getScheme()) ? new File(u.getPath()).delete() : getContentResolver().delete(u, null, null) > 0;
                } catch (RuntimeException e) { ok = false; }
                if (!ok) { Toast.makeText(this, "No se pudo borrar (bórrala desde la galería)", Toast.LENGTH_LONG).show(); return; }
                int era = actual;
                cerrarVisor();
                cargar();
                if (!lista.isEmpty()) abrir(Math.min(era, lista.size() - 1));
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private int dp(float v) { return Ui.dp(this, v); }
}
