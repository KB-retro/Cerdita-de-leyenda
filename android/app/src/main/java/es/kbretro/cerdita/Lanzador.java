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
 * Fondo.java), JUGAR que late y una fila de iconos abajo (Seguir, Opciones, Gráficos, Backup, Salir).
 * Con el mando: cruceta para elegir, A para entrar, B para salir de los diálogos, START = jugar.
 */
public class Lanzador extends Activity {
    private static final int EXPORTAR = 3, IMPORTAR = 4;

    private Fondo fondo;
    private TextView estado, consola;
    private Button jugar, musica, seguir;
    private static final String[] ICONO_MUSICA = { "🔇", "🔈", "🔉", "🔊" };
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

        // arriba a la izquierda: volumen de la melodía (apagada, baja, media, alta)
        musica = Ui.icono(this, ICONO_MUSICA[Melodia.nivel(this)], "Música");
        musica.setOnClickListener(v -> {
            int n = (Melodia.nivel(this) + 1) % Melodia.VOLUMENES.length;
            Melodia.setNivel(this, n);
            musica.setText(ICONO_MUSICA[n] + "\nMúsica");
        });
        FrameLayout.LayoutParams lm = new FrameLayout.LayoutParams(dp(62), dp(50), Gravity.TOP | Gravity.START);
        lm.setMargins(dp(12), dp(10), 0, 0);
        raiz.addView(musica, lm);

        // abajo: estado, JUGAR y accesos
        boolean estrecha = getResources().getConfiguration().screenWidthDp < 720;
        // que quepan JUGAR y los 6 accesos también en pantallas pequeñas (640x480 = ~430 dp de ancho)
        int anchoDp = getResources().getConfiguration().screenWidthDp;
        int lado = Math.max(34, Math.min(estrecha ? 50 : 58, (anchoDp - 28 - 40 - 5 * (16 + 5)) / 6));
        LinearLayout abajo = new LinearLayout(this);
        abajo.setOrientation(LinearLayout.VERTICAL);
        abajo.setPadding(dp(estrecha ? 14 : 26), dp(10), dp(estrecha ? 14 : 26), dp(14));
        // encima de JUGAR: el título del juego (o el progreso mientras se preparan los datos)
        estado = Ui.texto(this, "", estrecha ? 17 : 20, Ui.ORO, true);
        estado.setTypeface(Ui.serif());
        estado.setShadowLayer(dp(3), 0, dp(1), 0xFF000000);
        estado.setPadding(dp(2), 0, 0, dp(8));
        abajo.addView(estado);

        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        jugar = Ui.boton(this, "▶", true);
        jugar.setOnClickListener(v -> jugar(false));
        fila.addView(jugar, new LinearLayout.LayoutParams(dp(lado + 40), dp(lado)));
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
        // «Seguir»: entra con el estado guardado más reciente (solo si hay alguno)
        seguir = Ui.icono(this, "⏩", "Seguir");
        seguir.setVisibility(View.GONE);
        seguir.setOnClickListener(v -> { if (!ocupado) jugar(true); });
        LinearLayout.LayoutParams ls = new LinearLayout.LayoutParams(dp(lado + 16), dp(lado));
        ls.leftMargin = dp(estrecha ? 5 : 8);
        fila.addView(seguir, ls);
        fila.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        String[][] iconos = { { "⚙", "Opciones" }, { "🎨", "Gráficos" }, { "💾", "Backup" }, { "✕", "Salir" } };
        Runnable[] acciones = {
            () -> startActivity(new Intent(this, Opciones.class)),
            this::graficos,
            this::backup,
            this::salir,
        };
        for (int i = 0; i < iconos.length; i++) {
            Button bt = Ui.icono(this, iconos[i][0], iconos[i][1]);
            Runnable r = acciones[i];
            bt.setOnClickListener(v -> { if (!ocupado) r.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(lado + 16), dp(lado));
            lp.leftMargin = dp(estrecha ? 5 : 8);
            fila.addView(bt, lp);
        }
        abajo.addView(fila);
        for (ViewGroup g : new ViewGroup[] { fila, abajo, raiz }) { g.setClipChildren(false); g.setClipToPadding(false); }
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
        Melodia.sonar(this);
        String version = "";
        try { version = " " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        consola.setText("Zelda HD" + version + "\n" + Consola.resumen(this));
        if (ocupado) {
            // sigue la tarea de antes (al volver de Opciones o tras apagar la pantalla): no lanzar otra a la vez
        } else if (Datos.hayQuePreparar(this)) {
            enSegundoPlano("Preparando…", () -> Datos.prepararDesdeApk(this, t -> ui.post(() -> estado.setText(t))));
        } else {
            actualizarEstado();
        }
        jugar.requestFocus();
        String sesion = Sesion.terminar(this);   // al volver del juego
        if (sesion != null) Toast.makeText(this, sesion, Toast.LENGTH_LONG).show();
    }

    @Override protected void onPause() {
        super.onPause();
        fondo.setActivo(false);
        latido.cancel();
        Melodia.pausar();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_START) {
            if (e.getAction() == KeyEvent.ACTION_UP) jugar(false);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** «Seguir» solo con algún estado guardado. */
    private void actualizarSeguir() {
        if (seguir != null) seguir.setVisibility(Datos.hayDatos(this) && Partidas.ultimoEstado(this) >= 0 ? View.VISIBLE : View.GONE);
    }

    private void actualizarEstado() {
        actualizarSeguir();
        estado.setText(Datos.hayDatos(this) ? "The Legend of Zelda: A Link to the Past"
            : "Faltan los datos del juego: compila el APK con tu ROM.");
        jugar.setAlpha(Datos.hayDatos(this) ? 1f : 0.5f);
    }

    private void jugar(boolean desdeEstado) {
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
        Melodia.soltar();
        Sesion.empezar(this);
        Intent i = new Intent(this, Juego.class);
        int estado = desdeEstado ? Partidas.ultimoEstado(this) : -1;
        if (estado >= 0) i.putExtra(Juego.EXTRA_ESTADO, estado);
        startActivity(i);
    }

    private AlertDialog.Builder dialogo() {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert);
    }

    /**
     * Gráficos: estilo Clásico (el aspecto original con ligeros retoques de calidad de vida) o HD (Mundo continuo,
     * HUD de GBA y las mejoras gráficas de Zelda3 HD). Ajustes.estilo cambia solo esas opciones del zelda3.ini.
     */
    private void graficos() {
        int actual;
        try {
            Ajustes.prepararIni(this);
            actual = Ajustes.estilo(new Ini(Ajustes.ini(this)));
        } catch (Exception e) { aviso("No se pudo leer zelda3.ini: " + e.getMessage()); return; }
        CharSequence[] modos = {
            modo("Clásico", "Su aspecto original con ligeros retoques de calidad de vida: paso de zona clásico "
                + "(con transiciones rápidas), HUD clásico y sin efectos gráficos mejorados."),
            modo("HD", "Mundo continuo (sin cortes al cambiar de zona) · HUD de GBA · iluminación dinámica · "
                + "Modo 7 mejorado · Trifuerza y cristales en 3D · calor y llamas · rayos de sol por las ventanas · "
                + "brillo de los objetos recibidos · lluvia y relámpagos · niebla · agua y cascadas · remolinos de "
                + "Zoras · desenfoque tras menús · sombras · habitación bajo los pozos."),
        };
        int[] elegido = { actual };
        AlertDialog d = dialogo()
            .setTitle("🎨 Gráficos" + (actual < 0 ? "  (ahora: personalizado)" : ""))
            .setSingleChoiceItems(modos, actual, (dd, w) -> elegido[0] = w)
            .setPositiveButton("Aplicar", (dd, w) -> {
                if (elegido[0] < 0) return;
                try {
                    Ini ini = new Ini(Ajustes.ini(this));
                    Ajustes.estilo(ini, elegido[0] == 1);
                    ini.guardar();
                    aviso(elegido[0] == 1 ? "Estilo HD activado" : "Estilo Clásico activado");
                } catch (Exception e) { aviso("No se pudo guardar: " + e.getMessage()); }
            })
            .setNegativeButton("Cancelar", null)
            .create();
        d.show();
    }

    /** Nombre en grande y la descripción debajo, más pequeña. */
    private static CharSequence modo(String nombre, String texto) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(nombre + "\n" + texto);
        int n = nombre.length();
        sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, n, 0);
        sb.setSpan(new android.text.style.RelativeSizeSpan(1.15f), 0, n, 0);
        sb.setSpan(new android.text.style.RelativeSizeSpan(0.8f), n + 1, sb.length(), 0);
        sb.setSpan(new android.text.style.ForegroundColorSpan(0xFFB8B8B8), n + 1, sb.length(), 0);
        return sb;
    }

    /** Copia de seguridad de las partidas (batería, autoguardado y estados) en un .zip. */
    /** Backup: las partidas (tiempo, muertes, % completado) y las dos opciones, hacer copia o restaurarla. */
    private void backup() {
        dialogo()
            .setTitle("💾 Backup")
            .setMessage(Partidas.resumen(this) + "\n\nLa copia se guarda en un .zip donde elijas.")
            .setPositiveButton("Hacer copia", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/zip");
                i.putExtra(Intent.EXTRA_TITLE, "zelda-hd-partidas.zip");
                startActivityForResult(i, EXPORTAR);
            })
            .setNeutralButton("Restaurar", (d, w) -> restaurarPartida())
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void restaurarPartida() {
        dialogo()
            .setTitle("📥 Restaurar partida")
            .setMessage("Elige un .zip de copia de seguridad. Las partidas actuales se sustituyen (quedan como .bak).")
            .setPositiveButton("Elegir copia", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, IMPORTAR);
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void salir() {
        dialogo()
            .setMessage("¿Salir de Zelda HD?")
            .setPositiveButton("Salir", (d, w) -> { Melodia.soltar(); finishAffinity(); })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    @Override public void onBackPressed() { salir(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        switch (req) {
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

    private int dp(float v) { return Ui.dp(this, v); }

    /** Al volver de un diálogo, del selector de archivos o de otra app: otra vez sin barras. */
    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }
}
