package es.kbretro.cerdita;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

/** Opciones a pantalla completa, por secciones. Se guardan en el teléfono y van al zelda3.ini. */
public class Opciones extends Activity {
    private LinearLayout col;
    private SharedPreferences sp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = Ajustes.prefs(this);
        construir();
        Lanzador.pantallaCompleta(this);
    }

    private void construir() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Lanzador.VERDE_OSCURO);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        col.setPadding(pad * 2, pad, pad * 2, pad);
        sv.addView(col);

        TextView t = new TextView(this);
        t.setText("Opciones");
        t.setTextColor(Lanzador.ORO);
        t.setTextSize(30);
        t.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        col.addView(t);

        seccion("Juego");
        List<String> idiomas = Datos.idiomas(this);
        String[] ids = idiomas.contains("es") ? new String[] { "es", "us" } : new String[] { "us" };
        String[] txt = idiomas.contains("es") ? new String[] { "Español", "Inglés" } : new String[] { "Inglés" };
        elegir("Idioma", txt, indice(ids, Ajustes.idioma(this)), i -> sp.edit().putString("idioma", ids[i]).apply());
        interruptores(Ajustes.JUEGO);

        seccion("Pantalla");
        elegir("Formato", Ajustes.FORMATOS_TXT, Ajustes.formato(this), i -> sp.edit().putInt("formato", i).apply());
        interruptores(Ajustes.PANTALLA);

        seccion("Música");
        String fmt = Datos.formatoMsu(this);
        nota(fmt == null ? "No hay pack MSU-1: se usa la música original. Añádelo con «Música MSU» en el lanzador."
                         : Datos.pistasMsu(this) + " pistas MSU-1 en formato " + fmt.toUpperCase() + ".");
        elegir("Música", Ajustes.MUSICA_TXT, Ajustes.musica(this), i -> sp.edit().putInt("musica", i).apply());
        deslizador("Volumen MSU", 0, 100, Ajustes.volumenMsu(this), "%", v -> sp.edit().putInt("volumen_msu", v).apply());
        interruptor(Ajustes.CONTROLES[2]);

        seccion("Controles");
        interruptor(Ajustes.CONTROLES[0]);
        interruptor(Ajustes.CONTROLES[1]);
        deslizador("Opacidad de los botones", 10, 100, Ajustes.opacidad(this), "%", v -> sp.edit().putInt("opacidad", v).apply());
        deslizador("Tamaño de los botones", 60, 160, Ajustes.tamano(this), "%", v -> sp.edit().putInt("tamano", v).apply());

        seccion("Mejoras de zelda3");
        nota("Opcionales; el juego original las tiene todas desactivadas.");
        interruptores(Ajustes.MEJORAS);

        Button rest = new Button(this);
        rest.setText("Restaurar valores recomendados");
        rest.setAllCaps(false);
        rest.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setMessage("¿Volver a las opciones recomendadas?")
            .setPositiveButton("Sí", (d, w) -> {
                long datos = sp.getLong("datos_apk", -1);
                sp.edit().clear().putLong("datos_apk", datos)
                  .putInt("musica", Datos.formatoMsu(this) != null ? 1 : 0).apply();
                construir();
            })
            .setNegativeButton("No", null).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(24);
        col.addView(rest, lp);

        setContentView(sv);
    }

    private static int indice(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
        return 0;
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private void seccion(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Lanzador.ORO);
        t.setTextSize(20);
        t.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        t.setPadding(0, dp(22), 0, dp(6));
        col.addView(t);
    }

    private void nota(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFBFD8C8);
        t.setTextSize(13);
        t.setPadding(0, 0, 0, dp(6));
        col.addView(t);
    }

    private void interruptores(Ajustes.Opcion[] os) { for (Ajustes.Opcion o : os) interruptor(o); }

    private void interruptor(Ajustes.Opcion o) {
        Switch s = new Switch(this);
        s.setText(o.texto);
        s.setTextColor(Lanzador.CREMA);
        s.setTextSize(16);
        s.setPadding(0, dp(8), 0, dp(8));
        s.setChecked(Ajustes.b(this, o));
        s.setOnCheckedChangeListener((v, on) -> sp.edit().putBoolean(o.clave, on).apply());
        col.addView(s);
    }

    interface AlElegir { void elegido(int i); }

    private void elegir(String titulo, String[] opciones, int actual, AlElegir cb) {
        TextView t = new TextView(this);
        t.setTextColor(Lanzador.CREMA);
        t.setTextSize(16);
        t.setPadding(0, dp(10), 0, dp(10));
        int[] sel = { Math.min(actual, opciones.length - 1) };
        t.setText(titulo + ":  " + opciones[sel[0]] + "  ▾");
        t.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(titulo)
            .setSingleChoiceItems(opciones, sel[0], (d, i) -> {
                sel[0] = i;
                cb.elegido(i);
                t.setText(titulo + ":  " + opciones[i] + "  ▾");
                d.dismiss();
            }).show());
        col.addView(t);
    }

    private void deslizador(String titulo, int min, int max, int valor, String unidad, AlElegir cb) {
        TextView t = new TextView(this);
        t.setTextColor(Lanzador.CREMA);
        t.setTextSize(16);
        t.setPadding(0, dp(10), 0, 0);
        t.setText(titulo + ": " + valor + unidad);
        col.addView(t);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(valor - min);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean u) {
                t.setText(titulo + ": " + (p + min) + unidad);
                cb.elegido(p + min);
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        col.addView(s);
    }

    @Override protected void onResume() {
        super.onResume();
        Lanzador.pantallaCompleta(this);
    }
}
