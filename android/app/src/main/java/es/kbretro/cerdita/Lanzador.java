package es.kbretro.cerdita;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Random;

/** Lanzador en español: Jugar, Opciones, Música MSU, Importar datos, Ayuda y Salir. */
public class Lanzador extends Activity {
    static final int ORO = 0xFFE8C25A, VERDE = 0xFF1F5A3A, VERDE_OSCURO = 0xFF0B2416, CREMA = 0xFFF5EBD0;
    private static final int PEDIR_MSU = 1, PEDIR_DATOS = 2;

    private TextView estado;
    private Button jugar;
    private boolean ocupado;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout raiz = new FrameLayout(this);
        raiz.addView(new Fondo(this));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        int pad = dp(16);
        col.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText("Cerdita de Leyenda");
        titulo.setTextColor(ORO);
        titulo.setTextSize(40);
        titulo.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        titulo.setShadowLayer(dp(6), 0, dp(2), Color.BLACK);
        titulo.setGravity(Gravity.CENTER);
        col.addView(titulo);

        TextView sub = new TextView(this);
        sub.setText("La aventura de la túnica verde · port para Android");
        sub.setTextColor(CREMA);
        sub.setTextSize(15);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, dp(18));
        col.addView(sub);

        jugar = boton("JUGAR", true);
        jugar.setOnClickListener(v -> jugar());
        col.addView(jugar, new LinearLayout.LayoutParams(dp(260), dp(64)));
        ObjectAnimator latido = ObjectAnimator.ofFloat(jugar, "scaleX", 1f, 1.06f);
        latido.setRepeatCount(ValueAnimator.INFINITE);
        latido.setRepeatMode(ValueAnimator.REVERSE);
        latido.setDuration(900);
        latido.addUpdateListener(a -> jugar.setScaleY((Float) a.getAnimatedValue()));
        latido.start();

        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER);
        fila.setPadding(0, dp(14), 0, 0);
        String[] textos = { "Opciones", "Música MSU", "Importar datos", "Ayuda", "Salir" };
        Runnable[] acciones = {
            () -> startActivity(new Intent(this, Opciones.class)),
            this::importarMsu,
            this::importarDatos,
            this::ayuda,
            this::finishAffinity,
        };
        for (int i = 0; i < textos.length; i++) {
            Button bt = boton(textos[i], false);
            Runnable r = acciones[i];
            bt.setOnClickListener(v -> { if (!ocupado) r.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(46));
            lp.setMargins(dp(5), 0, dp(5), 0);
            fila.addView(bt, lp);
        }
        col.addView(fila);

        estado = new TextView(this);
        estado.setTextColor(CREMA);
        estado.setTextSize(13);
        estado.setGravity(Gravity.CENTER);
        estado.setPadding(0, dp(16), 0, 0);
        col.addView(estado);

        raiz.addView(col);
        setContentView(raiz);
        pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        pantallaCompleta(this);
        if (Datos.hayQuePreparar(this)) {
            enSegundoPlano("Preparando…", () -> Datos.prepararDesdeApk(this, t -> ui.post(() -> estado.setText(t))));
        } else {
            actualizarEstado();
        }
    }

    private void actualizarEstado() {
        StringBuilder s = new StringBuilder();
        if (!Datos.hayDatos(this)) {
            s.append("Faltan los datos del juego: compila el APK con tu ROM o usa «Importar datos».");
        } else {
            s.append("Datos listos");
            s.append(Datos.tieneEspanol(this) ? " · español disponible" : " · solo inglés");
            int n = Datos.pistasMsu(this);
            if (n > 0) s.append(" · ").append(n).append(" pistas MSU (").append(Datos.formatoMsu(this)).append(")");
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

    private void importarMsu() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Música MSU-1")
            .setMessage("Elige la carpeta de tu pack MSU-1 del juego (archivos .pcm u .opuz, "
                + "por ejemplo pista-1.pcm). Se copia a la app y sustituye al pack anterior.\n\n"
                + "También puedes copiarlo por USB a Android/data/" + getPackageName() + "/files/msu/.")
            .setPositiveButton("Elegir carpeta", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                startActivityForResult(i, PEDIR_MSU);
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void importarDatos() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Importar datos del juego")
            .setMessage("Elige un zelda3_assets.dat generado a partir de tu ROM con tools/make_assets.sh "
                + "(ver README). Si tu APK ya trae los datos, no hace falta.")
            .setPositiveButton("Elegir archivo", (d, w) -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PEDIR_DATOS);
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == PEDIR_MSU) {
            enSegundoPlano("Copiando la música…", () -> {
                int n = Datos.importarMsu(this, uri, t -> ui.post(() -> estado.setText(t)));
                Datos.activarMsu(this);
                ui.post(() -> Toast.makeText(this, n + " pistas MSU copiadas", Toast.LENGTH_LONG).show());
            });
        } else if (req == PEDIR_DATOS) {
            enSegundoPlano("Importando…", () -> {
                Datos.importarDatos(this, uri);
                ui.post(() -> Toast.makeText(this, "Datos importados", Toast.LENGTH_LONG).show());
            });
        }
    }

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
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Ayuda")
            .setMessage("Controles en pantalla: cruceta a la izquierda; A, B, X, Y a la derecha; L y R arriba; "
                + "Select y Start abajo; MENÚ (opciones del juego) y ⟲ (mantener para rebobinar) arriba en el centro. "
                + "Con un mando conectado los botones en pantalla se ocultan.\n\n"
                + "Botón Atrás: menú rápido (pausa, opciones del juego, guardar y cargar estado, reiniciar, volver al lanzador). "
                + "Con mando: clic del stick derecho = opciones del juego.\n\n"
                + "Las mejoras HD (efectos, mundo continuo, HUD moderno, shaders, mejoras de GBA, rebobinar…) se activan "
                + "en las opciones del juego.\n\n"
                + "Las partidas del juego se guardan como en la consola (al guardar en el juego). "
                + "Además puedes guardar estados en cualquier momento desde el menú rápido.\n\n"
                + "Este port usa Zelda3 HD (github.com/arcadematicas/zelda3, sobre ghost19880/zelda3 y snesrev/zelda3) y SDL. No contiene nada del juego: "
                + "los datos salen de tu propia ROM. El juego original y sus marcas pertenecen a Nintendo; "
                + "este proyecto no está afiliado a Nintendo.")
            .setPositiveButton("Vale", null)
            .show();
    }

    // ---- utilidades de interfaz ----

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    Button boton(String texto, boolean grande) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(grande ? VERDE_OSCURO : CREMA);
        b.setTextSize(grande ? 26 : 15);
        b.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        b.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(grande ? 32 : 23));
        if (grande) {
            g.setColor(ORO);
            g.setStroke(dp(3), 0xFFFFF1B8);
        } else {
            g.setColor(0xAA0B2416);
            g.setStroke(dp(2), ORO);
        }
        b.setBackground(g);
        b.setStateListAnimator(null);
        return b;
    }

    static void pantallaCompleta(Activity a) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            a.getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = a.getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    /** Fondo animado: degradado de bosque, colinas y luciérnagas doradas que flotan. */
    static final class Fondo extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] x = new float[40], y = new float[40], fase = new float[40], vel = new float[40];
        private long inicio = System.currentTimeMillis();

        Fondo(Context c) {
            super(c);
            Random r = new Random(7);
            for (int i = 0; i < x.length; i++) {
                x[i] = r.nextFloat(); y[i] = r.nextFloat();
                fase[i] = r.nextFloat() * 6.28f; vel[i] = 0.01f + r.nextFloat() * 0.03f;
            }
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            float t = (System.currentTimeMillis() - inicio) / 1000f;
            p.setShader(new LinearGradient(0, 0, 0, h, 0xFF2C7A4E, VERDE_OSCURO, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            // colinas
            for (int capa = 0; capa < 3; capa++) {
                p.setColor(capa == 0 ? 0xFF174A2E : capa == 1 ? 0xFF113A24 : 0xFF0A2617);
                float base = h * (0.62f + capa * 0.12f), amp = h * 0.06f, desp = t * (4 + capa * 6);
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(0, h);
                for (int i = 0; i <= 40; i++) {
                    float xx = w * i / 40f;
                    path.lineTo(xx, base + amp * (float) Math.sin((xx + desp) / (w * 0.18f) + capa));
                }
                path.lineTo(w, h);
                path.close();
                c.drawPath(path, p);
            }
            // luciérnagas
            for (int i = 0; i < x.length; i++) {
                float yy = ((y[i] - t * vel[i]) % 1f + 1f) % 1f;
                float xx = x[i] + 0.02f * (float) Math.sin(t * 0.7f + fase[i]);
                float brillo = 0.5f + 0.5f * (float) Math.sin(t * 2f + fase[i]);
                p.setColor(Color.argb((int) (60 + 150 * brillo), 255, 220, 110));
                c.drawCircle(xx * w, yy * h, 2f + 3f * brillo, p);
            }
            postInvalidateOnAnimation();
        }
    }
}
