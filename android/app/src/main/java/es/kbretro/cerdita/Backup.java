package es.kbretro.cerdita;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;

/**
 * «Backup» del lanzador, con el aspecto de Gráficos: el resumen de las partidas (tiempo, muertes, % completado,
 * estados) y dos tarjetas, hacer copia (un .zip donde elijas) y restaurarla.
 */
public class Backup extends Marco {
    private static final int EXPORTAR = 1, IMPORTAR = 2, REGISTRO = 3;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ocupado;
    private String trabajando;
    private int enfocar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        montar("Backup", "✥ Elegir    Ⓐ Activar    Ⓑ Volver");
    }

    @Override protected void onResume() {
        super.onResume();
        construir();
    }

    private void construir() {
        lista.removeAllViews();
        // arriba lo que se elige (la selección empieza en «Hacer copia», a la vista); el resumen de las partidas,
        // largo, debajo: encima empujaba las tarjetas abajo del todo y el foco no se veía o se quedaba en el pie
        if (trabajando != null) lista.addView(nota(trabajando));
        View copia = tarjeta("◆", false, "Hacer copia",
            "Guarda en un .zip, donde elijas, las partidas, «Continuar donde lo dejaste», los estados guardados y el "
            + "tiempo de juego.", null, this::exportar);
        View restaurar = tarjeta("◆", false, "Restaurar copia",
            "Elige un .zip de copia de seguridad. Las partidas actuales se sustituyen (se quedan como .bak).",
            null, this::importar);
        lista.addView(copia);
        lista.addView(restaurar);
        // el registro de rendimiento ([Graphics] PerfLog, Opciones → Gráficos) si el juego lo ha escrito
        View registro = null;
        if (new java.io.File(Datos.carpeta(this), "rendimiento.txt").length() > 0) {
            registro = tarjeta("◆", false, "Guardar registro de rendimiento",
                "Guarda rendimiento.txt (lo que tarda cada parte de la imagen, cada medio segundo) donde elijas, "
                + "para enviarlo.", null, this::guardarRegistro);
            lista.addView(registro);
        }
        lista.addView(tarjeta("♥", true, "Tus partidas", Partidas.resumen(this), null, null));
        View foco = enfocar == 2 && registro != null ? registro : enfocar == 1 ? restaurar : copia;
        foco.requestFocus();
        lista.post(foco::requestFocus);   // otra vez ya colocada (si no, a veces se quedaba en «✕ Salir»)
    }

    private void exportar() {
        if (ocupado) return;
        enfocar = 0;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, "zelda-hd-partidas.zip");
        startActivityForResult(i, EXPORTAR);
    }

    private void guardarRegistro() {
        if (ocupado) return;
        enfocar = 2;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, "rendimiento.txt");
        startActivityForResult(i, REGISTRO);
    }

    private String copiarRegistro(Uri uri) throws java.io.IOException {
        java.io.File f = new java.io.File(Datos.carpeta(this), "rendimiento.txt");
        try (java.io.InputStream in = new java.io.FileInputStream(f);
             java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new java.io.IOException("no se puede escribir ahí");
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        }
        return "Registro guardado";
    }

    private void importar() {
        if (ocupado) return;
        enfocar = 1;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, IMPORTAR);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == EXPORTAR) trabajar("Guardando la copia…", () -> Partidas.exportar(this, uri) + " archivos guardados en la copia");
        else if (req == REGISTRO) trabajar("Guardando el registro…", () -> copiarRegistro(uri));
        else if (req == IMPORTAR) trabajar("Restaurando…", () -> Partidas.importar(this, uri) + " partidas restauradas");
    }

    interface Tarea { String run() throws Exception; }

    private void trabajar(String texto, Tarea t) {
        ocupado = true;
        trabajando = texto;
        construir();
        new Thread(() -> {
            String r;
            try { r = t.run(); } catch (Exception e) { r = "Error: " + e.getMessage(); }
            String fin = r;
            ui.post(() -> {
                ocupado = false;
                trabajando = null;
                if (!isFinishing()) construir();
                Toast.makeText(this, fin, Toast.LENGTH_LONG).show();
            });
        }).start();
    }
}
