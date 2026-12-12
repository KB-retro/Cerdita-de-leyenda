package es.kbretro.cerdita;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

/**
 * Opciones del lanzador: lo propio del móvil (pantalla, música, botones en pantalla). Todo lo demás de
 * Zelda3 HD (efectos HD, mundo continuo, HUD moderno, shaders, mejoras GBA, trucos…) está en el menú
 * del juego, que escribe en el mismo zelda3.ini.
 */
public class Opciones extends Activity {
    private LinearLayout col;
    private SharedPreferences sp;
    private Ini ini;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = Ajustes.prefs(this);
        construir();
        Lanzador.pantallaCompleta(this);
    }

    private void construir() {
        try {
            Ajustes.prepararIni(this);
            ini = Ajustes.abrir(this);
        } catch (IOException e) {
            Toast.makeText(this, "No se pudo leer zelda3.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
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
        nota("Los efectos HD, el mundo continuo, el HUD y los menús modernos, los shaders, las mejoras "
            + "de GBA, la vibración del mando, los trucos y los controles están en el menú del juego: "
            + "botón MENÚ en pantalla, Atrás → «Opciones del juego» o clic del stick derecho del mando.");

        seccion("Juego");
        boolean es = Datos.tieneEspanol(this);
        String[] ids = es ? new String[] { "es", "" } : new String[] { "" };
        String[] txt = es ? new String[] { "Español", "Inglés" } : new String[] { "Inglés (tus datos no traen español)" };
        String idioma = ini.get("General", "Language", "");
        elegir("Idioma", txt, idioma.equalsIgnoreCase("es") || !es ? 0 : 1, i -> {
            if (ids[i].isEmpty()) ini.quitar("General", "Language"); else ini.set("General", "Language", ids[i]);
            guardar();
        });
        interruptorIni("Guardar el estado al salir o cambiar de app, y recuperarlo al volver", "General", "Autosave", true);

        seccion("Pantalla");
        elegir("Formato", Ajustes.FORMATOS_TXT, Ajustes.formato(ini), i -> { Ajustes.setFormato(ini, i); guardar(); });
        boolean y240 = ini.get("General", "ExtendedAspectRatio", "").contains("extend_y");
        interruptor("Mostrar 240 líneas en vez de 224", y240, on -> {
            String v = ini.get("General", "ExtendedAspectRatio", "4:3").replace(", extend_y", "").replace("extend_y, ", "").replace("extend_y", "").trim();
            ini.set("General", "ExtendedAspectRatio", on ? v + ", extend_y" : v);
            guardar();
        });
        elegir("Motor gráfico", Ajustes.MOTOR_TXT, Ajustes.motor(ini), i -> { ini.set("Graphics", "OutputMethod", Ajustes.MOTOR[i]); guardar(); });
        interruptorIni("Sincronizar con la pantalla (VSync)", "General", "VSync", true);
        interruptorIni("Movimiento suave en pantallas de 90/120 Hz", "Graphics", "HighRefreshInterpolation", false);

        seccion("Música");
        String fmt = Datos.formatoMsu(this);
        nota(fmt == null ? "No hay pack MSU-1: se usa la música original. Añádelo con «Música MSU» en el lanzador "
                         + "o compílalo dentro del APK."
                         : Datos.pistasMsu(this) + " pistas MSU-1 en formato " + fmt.toUpperCase() + ".");
        elegir("Música", Ajustes.MUSICA_TXT, Ajustes.musica(ini), i -> { Ajustes.setMusica(this, ini, fmt == null ? 0 : i); guardar(); });
        interruptorIni("MSU: retomar la pista al volver a una zona", "Sound", "ResumeMSU", false);

        seccion("Controles en pantalla");
        interruptor("Botones en pantalla (se ocultan solos al usar un mando)", Ajustes.botones(this), on -> sp.edit().putBoolean("botones", on).apply());
        interruptor("Vibrar al pulsar los botones en pantalla", Ajustes.vibrar(this), on -> sp.edit().putBoolean("vibrar", on).apply());
        deslizador("Opacidad de los botones", 10, 100, Ajustes.opacidad(this), "%", v -> sp.edit().putInt("opacidad", v).apply());
        deslizador("Tamaño de los botones", 60, 160, Ajustes.tamano(this), "%", v -> sp.edit().putInt("tamano", v).apply());

        Button rest = new Button(this);
        rest.setText("Restaurar valores recomendados");
        rest.setAllCaps(false);
        rest.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setMessage("¿Volver a las opciones recomendadas? También se pierden los cambios hechos en el menú del juego.")
            .setPositiveButton("Sí", (d, w) -> {
                try { Ajustes.restaurar(this); } catch (IOException e) { /* se recrea al jugar */ }
                construir();
            })
            .setNegativeButton("No", null).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(24);
        col.addView(rest, lp);

        setContentView(sv);
    }

    private void guardar() {
        try {
            ini.guardar();
        } catch (IOException e) {
            Toast.makeText(this, "No se pudo guardar: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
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
        t.setPadding(0, dp(4), 0, dp(6));
        col.addView(t);
    }

    interface AlCambiar { void cambio(boolean on); }

    private void interruptor(String texto, boolean valor, AlCambiar cb) {
        Switch s = new Switch(this);
        s.setText(texto);
        s.setTextColor(Lanzador.CREMA);
        s.setTextSize(16);
        s.setPadding(0, dp(8), 0, dp(8));
        s.setChecked(valor);
        s.setOnCheckedChangeListener((v, on) -> cb.cambio(on));
        col.addView(s);
    }

    private void interruptorIni(String texto, String seccion, String clave, boolean porDefecto) {
        interruptor(texto, ini.getBool(seccion, clave, porDefecto), on -> { ini.set(seccion, clave, on); guardar(); });
    }

    interface AlElegir { void elegido(int i); }

    private void elegir(String titulo, String[] opciones, int actual, AlElegir cb) {
        TextView t = new TextView(this);
        t.setTextColor(Lanzador.CREMA);
        t.setTextSize(16);
        t.setPadding(0, dp(10), 0, dp(10));
        int[] sel = { Math.max(0, Math.min(actual, opciones.length - 1)) };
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
