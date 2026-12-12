package es.kbretro.cerdita;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pantalla de inicio de Zelda HD, como la de Mewgatitos: fondo animado a pantalla completa (pixel art,
 * Fondo.java), JUGAR que late y una fila de iconos abajo (Opciones, Partidas, Música, Datos, Ayuda, Salir).
 * Con el mando: cruceta para elegir, A para entrar, B para salir de los diálogos, START = jugar.
 */
public class Lanzador extends Activity {
    private static final int PEDIR_MSU = 1, PEDIR_DATOS = 2, EXPORTAR = 3, IMPORTAR = 4;

    private Fondo fondo;
    private TextView estado, consola;
    private Button jugar;
    private ObjectAnimator latido;
    private boolean ocupado;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout raiz = new FrameLayout(this);
        fondo = new Fondo(this);
        raiz.addView(fondo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // sombra abajo para leer los botones
        View sombra = new View(this);
        sombra.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[] { 0xE0040810, 0x80040810, 0x00000000, 0x00000000 }));
        raiz.addView(sombra, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // arriba a la derecha: versión y aparato
        consola = Ui.texto(this, "", 11, Ui.CREMA, false);
        consola.setAlpha(0.8f);
        consola.setGravity(Gravity.END);
        FrameLayout.LayoutParams lc = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lc.setMargins(0, dp(8), dp(12), 0);
        raiz.addView(consola, lc);

        // abajo: estado, JUGAR y accesos
        boolean estrecha = getResources().getConfiguration().screenWidthDp < 720;
        int lado = estrecha ? 58 : 68;
        LinearLayout abajo = new LinearLayout(this);
        abajo.setOrientation(LinearLayout.VERTICAL);
        abajo.setPadding(dp(estrecha ? 14 : 26), dp(10), dp(estrecha ? 14 : 26), dp(14));
        estado = Ui.texto(this, "", 13, Ui.CREMA, false);
        estado.setPadding(dp(2), 0, 0, dp(6));
        abajo.addView(estado);

        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        jugar = Ui.boton(this, "▶  JUGAR", true);
        jugar.setOnClickListener(v -> jugar());
        fila.addView(jugar, new LinearLayout.LayoutParams(dp(estrecha ? 170 : 210), dp(lado)));
        latido = ObjectAnimator.ofPropertyValuesHolder(jugar,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.05f), PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.05f));
        latido.setDuration(1100);
        latido.setRepeatMode(ValueAnimator.REVERSE);
        latido.setRepeatCount(ValueAnimator.INFINITE);
        latido.setInterpolator(new AccelerateDecelerateInterpolator());
        // al seleccionarlo con el mando deja de latir (lo agranda el realce)
        View.OnFocusChangeListener realce = jugar.getOnFocusChangeListener();
        jugar.setOnFocusChangeListener((v, f) -> {
            if (f) latido.pause(); else latido.resume();
            if (realce != null) realce.onFocusChange(v, f);
        });
        fila.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        String[][] iconos = { { "⚙", "Opciones" }, { "💾", "Partidas" }, { "🎵", "Música" }, { "📂", "Datos" }, { "❔", "Ayuda" }, { "✕", "Salir" } };
        Runnable[] acciones = {
            () -> startActivity(new Intent(this, Opciones.class)),
            this::partidas,
            this::importarMsu,
            this::importarDatos,
            this::ayuda,
            this::salir,
        };
        for (int i = 0; i < iconos.length; i++) {
            Button bt = Ui.icono(this, iconos[i][0], iconos[i][1]);
            Runnable r = acciones[i];
            bt.setOnClickListener(v -> { if (!ocupado) r.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(lado), dp(lado));
            lp.leftMargin = dp(estrecha ? 5 : 8);
            fila.addView(bt, lp);
        }
        abajo.addView(fila);
        raiz.addView(abajo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        if (Build.VERSION.SDK_INT >= 26) jugar.setFocusedByDefault(true);

        setContentView(raiz);
        Ui.pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        fondo.setActivo(true);
        latido.start();
        String version = "";
        try { version = " " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        consola.setText("Zelda HD" + version + "\n" + Consola.resumen(this));
        if (Datos.hayQuePreparar(this)) {
            enSegundoPlano("Preparando…", () -> Datos.prepararDesdeApk(this, t -> ui.post(() -> estado.setText(t))));
        } else {
            actualizarEstado();
        }
        jugar.requestFocus();
    }

    @Override protected void onPause() {
        super.onPause();
        fondo.setActivo(false);
        latido.cancel();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_START) {
            if (e.getAction() == KeyEvent.ACTION_UP) jugar();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void actualizarEstado() {
        StringBuilder s = new StringBuilder();
        if (!Datos.hayDatos(this)) {
            s.append("Faltan los datos del juego: compila el APK con tu ROM o usa «Datos».");
        } else {
            s.append(Datos.tieneEspanol(this) ? "Listo · en español" : "Listo · en inglés");
            int n = Datos.pistasMsu(this);
            if (n > 0) s.append(" · música MSU-1 (").append(n).append(" pistas)");
        }
        estado.setText(s);
        jugar.setAlpha(Datos.hayDatos(this) ? 1f : 0.5f);
    }

    private void jugar() {
        if (ocupado) return;
        if (!Datos.hayDatos(this)) {
            Toast.makeText(this, "Faltan los datos del juego (zelda3_assets.dat)", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Ajustes.prepararIni(this);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo escribir zelda3.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(new Intent(this, Juego.class));
    }

    private AlertDialog.Builder dialogo() {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert);
    }

    private void partidas() {
        dialogo()
            .setTitle("💾 Partidas")
            .setMessage(Partidas.resumen(this) + "\n\nLas partidas se guardan como en la consola; los estados, desde el menú "
                + "de pausa (botón Atrás) o en «Partidas» del menú del juego. Puedes hacer una copia de seguridad en un .zip.")
            .setPositiveButton("Copia de seguridad", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/zip");
                i.putExtra(Intent.EXTRA_TITLE, "zelda-hd-partidas.zip");
                startActivityForResult(i, EXPORTAR);
            })
            .setNeutralButton("Restaurar copia", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, IMPORTAR);
            })
            .setNegativeButton("Cerrar", null)
            .show();
    }

    private void importarMsu() {
        int n = Datos.pistasMsu(this);
        dialogo()
            .setTitle("🎵 Música MSU-1")
            .setMessage((n > 0 ? "Tienes " + n + " pistas MSU-1 (" + Datos.formatoMsu(this) + ") dentro de la app. Se eligen entre "
                + "original, MSU-1 y MSU-1 Deluxe en Opciones › Audio.\n\n" : "")
                + "Puedes poner otro pack: elige la carpeta con las pistas (.pcm u .opuz, por ejemplo pista-1.pcm). "
                + "Se copia a la app y sustituye al anterior.\n\nTambién puedes copiarlo por USB a Android/data/" + getPackageName() + "/files/msu/.")
            .setPositiveButton("Elegir carpeta", (d, w) -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PEDIR_MSU))
            .setNegativeButton("Cerrar", null)
            .show();
    }

    private void importarDatos() {
        dialogo()
            .setTitle("📂 Datos del juego")
            .setMessage("Si tu APK ya trae los datos, no hace falta nada.\n\nSi no, elige un zelda3_assets.dat generado a partir de "
                + "tu ROM con tools/make_assets.sh (ver README).")
            .setPositiveButton("Elegir archivo", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PEDIR_DATOS);
            })
            .setNegativeButton("Cerrar", null)
            .show();
    }

    private void salir() {
        dialogo()
            .setMessage("¿Salir de Zelda HD?")
            .setPositiveButton("Salir", (d, w) -> finishAffinity())
            .setNegativeButton("Cancelar", null)
            .show();
    }

    @Override public void onBackPressed() { salir(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        switch (req) {
            case PEDIR_MSU:
                enSegundoPlano("Copiando la música…", () -> {
                    int n = Datos.importarMsu(this, uri, t -> ui.post(() -> estado.setText(t)));
                    Datos.activarMsu(this);
                    aviso(n + " pistas MSU copiadas");
                });
                break;
            case PEDIR_DATOS:
                enSegundoPlano("Importando…", () -> { Datos.importarDatos(this, uri); aviso("Datos importados"); });
                break;
            case EXPORTAR:
                enSegundoPlano("Guardando la copia…", () -> aviso(Partidas.exportar(this, uri) + " archivos guardados en la copia"));
                break;
            case IMPORTAR:
                enSegundoPlano("Restaurando…", () -> aviso(Partidas.importar(this, uri) + " partidas restauradas"));
                break;
        }
    }

    private void aviso(String s) { ui.post(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show()); }

    interface Tarea { void run() throws Exception; }

    private void enSegundoPlano(String texto, Tarea t) {
        ocupado = true;
        estado.setText(texto);
        new Thread(() -> {
            String error = null;
            try { t.run(); } catch (Exception e) { error = e.getMessage(); }
            String err = error;
            ui.post(() -> {
                ocupado = false;
                actualizarEstado();
                if (err != null) Toast.makeText(this, "Error: " + err, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void ayuda() {
        dialogo()
            .setTitle("❔ Ayuda")
            .setMessage("Con mando (AYN Odin, Anbernic, Retroid… o uno conectado): se juega con los botones de la consola. "
                + "R3 (clic del stick derecho) abre el menú de opciones del juego; el botón Atrás o Inicio, el menú de pausa "
                + "(guardar y cargar estado, reiniciar, volver aquí).\n\n"
                + "En pantalla táctil: cruceta a la izquierda; A, B, X, Y a la derecha; L y R arriba; Select y Start abajo; "
                + "MENÚ (opciones del juego) y ⟲ (mantener para rebobinar) arriba en el centro.\n\n"
                + "Opciones: son las mismas que las del menú del juego (mejoras HD, efectos, shaders, mapas, objetos…), "
                + "en las mismas secciones. Lo que cambies aquí se ve en el juego y al revés. «Consola › Ajustar a esta "
                + "consola» pone el formato de pantalla y los hercios de tu aparato.\n\n"
                + "Funciona con Snapdragon (Adreno) y con MediaTek/Exynos (Mali). Si algo se ve mal, prueba Opciones › "
                + "General › Motor gráfico › SDL.\n\n"
                + "Hecho con Zelda3 HD (github.com/arcadematicas/zelda3, sobre ghost19880/zelda3 y snesrev/zelda3) y SDL. "
                + "No contiene nada del juego: los datos salen de tu propia ROM. The Legend of Zelda pertenece a Nintendo; "
                + "este proyecto de aficionados no está afiliado a Nintendo.")
            .setPositiveButton("Vale", null)
            .show();
    }

    private int dp(float v) { return Ui.dp(this, v); }
}
