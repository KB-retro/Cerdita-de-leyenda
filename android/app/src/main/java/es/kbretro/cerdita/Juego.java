package es.kbretro.cerdita;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.Toast;

import org.libsdl.app.SDLActivity;

/** La partida: SDL + Zelda3 HD (libmain.so), con botones en pantalla y menú rápido en el botón Atrás. */
public class Juego extends SDLActivity {
    // Órdenes para el bucle del juego (tools/patches/zelda3-android.patch)
    static final int PAUSA = 1, SEGUIR = 2, REINICIAR = 3, SALIR = 4, CAPTURA = 5,
        ESCALADO_NO = 6, ESCALADO_SI = 7, RECARGAR_SHADER = 8, TONO = 0x300, GUARDAR = 0x100, CARGAR = 0x200;
    // Ranuras de estado: saves/save1..save19.sav = «Ranura 2-20» del menú del juego (la 1, save0, es la del
    // autoguardado)
    static final int PRIMERA_RANURA = 1, RANURAS = 20;
    /** Ranura (save0-19) que cargar al empezar: «Seguir» del lanzador. */
    static final String EXTRA_ESTADO = "estado";

    static native void nativeCommand(int cmd);

    private Mando mando;
    private Mapa.Control mapa;
    private android.widget.TextView flotante;
    private boolean menuAbierto;

    @Override protected String[] getLibraries() { return new String[] { "SDL2", "main" }; }

    @Override protected String[] getArguments() {
        return new String[] { Datos.carpeta(this).getAbsolutePath() };
    }

    /** La actividad en marcha y el último mando usado (-1: táctil): para la vibración que pide el juego. */
    private static volatile Juego activo;
    private static volatile int ultimoMando = -1;

    /**
     * La vibración del juego (Host_Rumble, nivel de «Vibración del mando» del menú del juego), desde el hilo del
     * juego: SDL2 no hace vibrar los mandos en Android. Al mando que se está usando si tiene motor; si no, al del
     * dispositivo (táctil o consolas cuyo mando integrado no vibra), salvo con un mando externo sin motor.
     */
    @SuppressWarnings("deprecation")
    static void vibrar(int ms, float fuerza) {
        Juego j = activo;
        if (j == null || ms <= 0 || fuerza < 0.02f) return;
        android.os.Vibrator v = null;
        int id = ultimoMando;
        if (id >= 0) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null) {
                android.os.Vibrator dv = d.getVibrator();
                if (dv != null && dv.hasVibrator()) v = dv;
                else if (android.os.Build.VERSION.SDK_INT >= 29 && d.isExternal()) return;
            }
        }
        if (v == null) v = (android.os.Vibrator) j.getSystemService(VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        ms = Math.min(ms, 1500);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                int amp = android.os.VibrationEffect.DEFAULT_AMPLITUDE;
                if (v.hasAmplitudeControl()) amp = Math.max(1, Math.min(255, Math.round(fuerza * 255)));
                else ms = Math.max(10, Math.round(ms * Math.min(1f, fuerza * 1.5f)));   // sin fuerza: más corta
                v.vibrate(android.os.VibrationEffect.createOneShot(ms, amp));
            } else {
                v.vibrate(Math.max(10, Math.round(ms * Math.min(1f, fuerza * 1.5f))));
            }
        } catch (RuntimeException ignored) { }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        activo = this;
        if (mLayout != null) {
            mando = new Mando(this);
            mando.setVisibility(Ajustes.botonesAlEmpezar(this) ? Mando.VISIBLE : Mando.GONE);
            mLayout.addView(mando, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            flotante = botonFlotante();
            flotante.setVisibility(Consola.hayMando() ? android.view.View.GONE : android.view.View.VISIBLE);
            int lado = Ui.dp(this, 40);
            android.widget.RelativeLayout.LayoutParams lf = new android.widget.RelativeLayout.LayoutParams(lado, lado);
            lf.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
            lf.addRule(android.widget.RelativeLayout.ALIGN_PARENT_LEFT);
            lf.topMargin = Ui.dp(this, 10);
            lf.leftMargin = Ui.dp(this, 10);
            mLayout.addView(flotante, lf);
        }
        // brillo y contraste guardados; «Seguir» del lanzador: el estado más reciente (el juego espera a
        // sus primeras imágenes para cargarlo)
        int[] t = tono(this);
        int estado = getIntent().getIntExtra(EXTRA_ESTADO, -1);
        try {
            if (t[0] != 4 || t[1] != 4) nativeCommand(TONO + t[0] * 16 + t[1]);
            if (estado >= 0 && estado < RANURAS) nativeCommand(CARGAR + estado);
        } catch (UnsatisfiedLinkError ignored) { }
        mapa = new Mapa.Control(this);   // mapa en la segunda pantalla (AYN Thor…), si la hay
        Consola.maximaFrecuencia(this);   // 120 Hz en la Odin 2 Portal (con "Fluidez por encima de 60 Hz")
        Ui.pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        registerReceiver(bateria, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        escucharTemperatura(true);
        Ui.pantallaCompleta(this);
        if (mapa != null) mapa.empezar();
    }

    @Override protected void onPause() {
        try { unregisterReceiver(bateria); } catch (IllegalArgumentException ignored) { }
        escucharTemperatura(false);
        if (mapa != null) mapa.parar();
        super.onPause();
    }

    private static boolean esMando(InputDevice d, int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            || (d != null && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD);
    }

    private void usandoMando(int id) {
        ultimoMando = id;
        if (mando != null && mando.editando()) return;
        if (mando != null && mando.getVisibility() == Mando.VISIBLE) mando.setVisibility(Mando.GONE);
        if (flotante != null && flotante.getVisibility() == android.view.View.VISIBLE) flotante.setVisibility(android.view.View.GONE);
    }

    /** Botón flotante del menú del juego, para jugar en el móvil sin mando (toque = menú, mantener = pausa). */
    private android.widget.TextView botonFlotante() {
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText("☰");
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
        t.setTextColor(Ui.CREMA);
        t.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(0x99101C44);
        g.setStroke(Ui.dp(this, 2), Ui.ORO);
        t.setBackground(g);
        t.setAlpha(0.7f);
        t.setOnClickListener(v -> { if (!menuAbierto) Mando.pulsar(KeyEvent.KEYCODE_ESCAPE); });
        t.setOnLongClickListener(v -> { menuRapido(); return true; });
        return t;
    }

    private long atrasDesde;
    private boolean atrasLargo;

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        boolean deMando = esMando(e.getDevice(), e.getSource());
        // Solo Atrás (botón o gesto) = menú rápido del juego, como Esc en el port de PC (abre y cierra el menú HD).
        // Mantenerlo pulsado abre la pausa del lanzador (estados, botones, volver al lanzador).
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK && mando != null && mando.editando()) {
            if (e.getAction() == KeyEvent.ACTION_UP) mando.terminarEdicion();   // Atrás = «Listo»
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) { atrasLargo = false; atrasDesde = e.getEventTime(); }
                else if (!atrasLargo && e.getEventTime() - atrasDesde >= 600) { atrasLargo = true; menuRapido(); }
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                if (!atrasLargo && !menuAbierto) {
                    if (e.getEventTime() - atrasDesde >= 600) menuRapido();
                    else Mando.pulsar(KeyEvent.KEYCODE_ESCAPE);
                }
                atrasLargo = false;
            }
            if (deMando) usandoMando(e.getDeviceId());
            return true;
        }
        if (deMando) usandoMando(e.getDeviceId());
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (esMando(e.getDevice(), e.getSource())) usandoMando(e.getDeviceId());
        return super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        // Tocar la pantalla vuelve a mostrar los botones si estaban ocultos por usar un mando
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) ultimoMando = -1;
        if (flotante != null && e.getActionMasked() == MotionEvent.ACTION_DOWN) flotante.setVisibility(android.view.View.VISIBLE);
        if (mando != null && mando.getVisibility() != Mando.VISIBLE && Ajustes.botones(this)
                && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mando.setVisibility(Mando.VISIBLE);
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    private void menuRapido() {
        if (menuAbierto) return;
        menuAbierto = true;
        if (mando != null) mando.soltarTodo();
        nativeCommand(PAUSA);
        boolean botones = mando != null && mando.getVisibility() == Mando.VISIBLE;
        java.util.List<String> items = new java.util.ArrayList<>();
        java.util.List<Runnable> hacer = new java.util.ArrayList<>();
        items.add("Continuar"); hacer.add(this::seguir);
        items.add("Opciones del juego (mejoras HD, shaders, controles…)");
        hacer.add(() -> { seguir(); Mando.pulsar(KeyEvent.KEYCODE_ESCAPE); });
        items.add("Captura de pantalla"); hacer.add(this::captura);
        boolean entero = escaladoEntero();
        items.add(entero ? "Escalado entero (píxeles exactos): sí" : "Escalado entero (píxeles exactos): no");
        hacer.add(() -> { escaladoEntero(!entero); seguir(); });
        String shader = shaderActual();
        if (Intensidad.propio(shader)) {
            int n = Intensidad.nivel(this);
            items.add("Intensidad del shader: " + Intensidad.NIVELES[n]);
            hacer.add(() -> {
                try { Intensidad.fijar(this, (n + 1) % Intensidad.NIVELES.length); } catch (java.io.IOException ignored) { }
                nativeCommand(RECARGAR_SHADER);
                seguir();
                aviso("Intensidad del shader: " + Intensidad.NIVELES[Intensidad.nivel(this)]);
            });
        }
        items.add("Brillo y contraste…"); hacer.add(this::brilloContraste);
        items.add("Guardar estado…"); hacer.add(() -> ranuras(true));
        items.add("Cargar estado…"); hacer.add(() -> ranuras(false));
        if (mando != null) {
            items.add(botones ? "Ocultar botones en pantalla" : "Mostrar botones en pantalla");
            hacer.add(() -> { mando.setVisibility(botones ? Mando.GONE : Mando.VISIBLE); seguir(); });
            items.add("Colocar botones en pantalla");
            hacer.add(() -> mando.editar(this::seguir));   // la partida sigue en pausa hasta «Listo»
        }
        if (mapa != null && mapa.haySegunda()) {
            boolean activo = Mapa.activado(this);
            items.add(activo ? "Quitar el mapa de la segunda pantalla" : "Mapa en la segunda pantalla");
            hacer.add(() -> {
                java.io.File f = Mapa.sinMapa(this);
                try { if (activo) f.createNewFile(); else f.delete(); } catch (java.io.IOException ignored) { }
                mapa.aplicar();
                seguir();
            });
        }
        items.add("Reiniciar");
        hacer.add(() -> confirmar("¿Reiniciar la partida? Se pierde lo no guardado.", () -> nativeCommand(REINICIAR)));
        items.add("Volver al lanzador");
        hacer.add(() -> confirmar("¿Volver al lanzador? Se pierde lo no guardado"
            + (autoguardado() ? " (el autoguardado lo guarda)." : "."), () -> nativeCommand(SALIR)));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(tituloPausa())
            .setItems(items.toArray(new String[0]), (dlg, i) -> hacer.get(i).run())
            .setOnCancelListener(dlg -> seguir())
            .show();
    }

    private String shaderActual() {
        try { return Ajustes.abrir(this).get("Graphics", "Shader", ""); } catch (java.io.IOException e) { return ""; }
    }

    /** Brillo y contraste (0-8, 4 = tal cual) en tono.txt: los aplica el juego (opengl.c del parche). */
    static int[] tono(android.content.Context c) {
        int[] t = { 4, 4 };
        java.io.File f = new java.io.File(Datos.carpeta(c), "tono.txt");
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
            String[] p = r.readLine().trim().split("\\s+");
            for (int i = 0; i < 2; i++) t[i] = Math.max(0, Math.min(8, Integer.parseInt(p[i])));
        } catch (Exception ignored) { }
        return t;
    }

    private void guardarTono(int[] t) {
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(Datos.carpeta(this), "tono.txt"))) {
            o.write((t[0] + " " + t[1]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException ignored) { }
    }

    /** Dos barras abajo y sin oscurecer: el juego (en pausa) se redibuja con cada cambio. */
    private void brilloContraste() {
        int[] t = tono(this);
        android.widget.LinearLayout caja = new android.widget.LinearLayout(this);
        caja.setOrientation(android.widget.LinearLayout.VERTICAL);
        int m = Ui.dp(this, 18);
        caja.setPadding(m, Ui.dp(this, 6), m, 0);
        String[] nombres = { "Brillo", "Contraste" };
        for (int i = 0; i < 2; i++) {
            final int cual = i;
            android.widget.TextView nombre = Ui.texto(this, "", 14, Ui.CREMA, false);
            android.widget.SeekBar barra = new android.widget.SeekBar(this);
            barra.setMax(8);
            barra.setProgress(t[i]);
            Runnable rotulo = () -> nombre.setText(nombres[cual] + ": " + (t[cual] == 4 ? "normal" : (t[cual] > 4 ? "+" : "") + (t[cual] - 4)));
            rotulo.run();
            barra.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean deUsuario) {
                    t[cual] = v;
                    rotulo.run();
                    nativeCommand(TONO + t[0] * 16 + t[1]);
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
                @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
            });
            caja.addView(nombre);
            caja.addView(barra);
            barras[i] = barra;
        }
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Brillo y contraste")
            .setView(caja)
            .setPositiveButton("Listo", (x, w) -> { guardarTono(t); seguir(); })
            .setNeutralButton("Normal", null)
            .setOnCancelListener(x -> { guardarTono(t); seguir(); })
            .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            barras[0].setProgress(4);
            barras[1].setProgress(4);
        }));
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setGravity(android.view.Gravity.BOTTOM);
            w.setDimAmount(0f);
        }
        d.show();
    }

    private final android.widget.SeekBar[] barras = new android.widget.SeekBar[2];

    /** [Graphics] IntegerScale del zelda3.ini (el parche lo lee al empezar; la orden lo cambia ya). */
    private boolean escaladoEntero() {
        try { return Ajustes.abrir(this).getBool("Graphics", "IntegerScale", false); } catch (java.io.IOException e) { return false; }
    }

    /** Píxeles exactos: el mayor múltiplo entero de la imagen del juego que cabe (algo más de borde, nada deformado). */
    private void escaladoEntero(boolean si) {
        try {
            Ini ini = Ajustes.abrir(this);
            ini.set("Graphics", "IntegerScale", si ? "1" : "0");
            ini.guardar();
        } catch (java.io.IOException ignored) { }
        nativeCommand(si ? ESCALADO_SI : ESCALADO_NO);
    }

    /** «Pausa · 21:34 · 🔋 76 %»: el juego va a pantalla completa, sin la barra con la hora y la batería. */
    private String tituloPausa() {
        String t = "Pausa  ·  " + android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date());
        android.content.Intent b = registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int nivel = b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1), escala = b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            if (nivel >= 0 && escala > 0)
                t += "  ·  🔋 " + (nivel * 100 / escala) + " %" + (b.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0 ? " ⚡" : "");
        }
        return t;
    }

    /** La imagen del juego tal cual (sin la pausa encima) a la galería, en PNG. */
    private void captura() {
        Captura.archivo(this).delete();
        nativeCommand(CAPTURA);   // el juego la escribe antes de seguir (las órdenes van en cola)
        seguir();
        new Thread(() -> {
            String msg;
            try { msg = "Captura guardada en " + Captura.guardar(this); }
            catch (Exception e) { msg = "No se pudo guardar la captura: " + e.getMessage(); }
            String m = msg;
            runOnUiThread(() -> aviso(m));
        }, "captura").start();
    }

    // ---- batería baja: aviso y estado guardado (al 15 % y al 5 %, sin cargar) ----
    private int avisosBateria;
    private boolean avisadoCalor, termicoCaliente;
    private Object escuchaTermica;   // PowerManager.OnThermalStatusChangedListener (Android 10+)

    /** Temperatura del sistema (Android 10+): «grave» o más = aviso; vuelve a avisar tras enfriarse. */
    private void escucharTemperatura(boolean si) {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        if (pm == null) return;
        if (si && escuchaTermica == null) {
            android.os.PowerManager.OnThermalStatusChangedListener l = estado -> {
                termicoCaliente = estado >= android.os.PowerManager.THERMAL_STATUS_SEVERE;
                if (termicoCaliente) calor("El sistema avisa de temperatura alta");
                else if (estado < android.os.PowerManager.THERMAL_STATUS_MODERATE) avisadoCalor = false;
            };
            escuchaTermica = l;
            pm.addThermalStatusListener(getMainExecutor(), l);
        } else if (!si && escuchaTermica != null) {
            pm.removeThermalStatusListener((android.os.PowerManager.OnThermalStatusChangedListener) escuchaTermica);
            escuchaTermica = null;
        }
    }

    /** El dispositivo se calienta demasiado: pausa y aviso (una vez hasta que se enfríe). */
    private void calor(String detalle) {
        if (avisadoCalor || menuAbierto || isFinishing()) return;
        if (mando != null && mando.editando()) return;
        avisadoCalor = true;
        menuAbierto = true;
        if (mando != null) mando.soltarTodo();
        nativeCommand(PAUSA);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("🌡 El dispositivo está muy caliente")
            .setMessage(detalle + ". Conviene dejarlo enfriar un rato; la partida está en pausa.")
            .setPositiveButton("Seguir jugando", (d, w) -> seguir())
            .setNegativeButton("Abrir la pausa", (d, w) -> { menuAbierto = false; menuRapido(); })
            .setOnCancelListener(d -> seguir())
            .show();
    }
    private final android.content.BroadcastReceiver bateria = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, android.content.Intent i) {
            int nivel = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int escala = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            boolean cargando = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0;
            int temp = i.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0);   // décimas de °C
            if (temp >= 450) calor(String.format(java.util.Locale.getDefault(), "La batería está a %.0f °C", temp / 10f));
            else if (temp > 0 && temp < 420 && !termicoCaliente) avisadoCalor = false;
            if (nivel < 0 || escala <= 0) return;
            int pct = nivel * 100 / escala;
            if (cargando || pct > 15) { avisosBateria = 0; return; }
            int toca = pct <= 5 ? 2 : 1;
            if (avisosBateria >= toca) return;
            avisosBateria = toca;
            // ranura 1, la del autoguardado («Continuar donde lo dejaste»); solo jugando: en el título o la
            // selección de partida se guardaría esa pantalla encima de la partida
            int[] e = new int[10];
            try { Mapa.nativeEstado(e); } catch (UnsatisfiedLinkError x) { e[0] = 0; }
            boolean jugando = e[0] != 0;
            if (jugando) nativeCommand(GUARDAR);
            android.widget.Toast.makeText(Juego.this, "🔋 Batería baja (" + pct + " %)"
                + (jugando ? ": estado guardado en la ranura 1" : ""), android.widget.Toast.LENGTH_LONG).show();
        }
    };

    /** Elegir ranura para guardar o cargar un estado (con su fecha; cargar pide confirmación). */
    private void ranuras(boolean guardar) {
        java.io.File dir = Datos.saves(this);
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT);
        // cargar también de la ranura 1 (autoguardado y batería baja); guardar, de la 2 en adelante
        int desde = guardar ? PRIMERA_RANURA : 0, n = RANURAS - desde;
        String[] items = new String[n];
        boolean[] llena = new boolean[n];
        for (int k = 0; k < n; k++) {
            java.io.File f = new java.io.File(dir, "save" + (desde + k) + ".sav");
            llena[k] = f.isFile();
            items[k] = "Ranura " + (desde + k + 1) + (desde + k == 0 ? " (automática)" : "") + "  ·  "
                + (llena[k] ? df.format(new java.util.Date(f.lastModified())) : "vacía");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(guardar ? "Guardar estado en…" : "Cargar estado de…")
            .setItems(items, (dlg, k) -> {
                int ranura = desde + k;
                String nombre = "la ranura " + (ranura + 1);
                if (guardar) {
                    Runnable g = () -> { nativeCommand(GUARDAR + ranura); aviso("Estado guardado en " + nombre); };
                    if (llena[k]) confirmar("¿Guardar encima de " + nombre + "?", g);
                    else { g.run(); seguir(); }
                } else if (!llena[k]) {
                    aviso("La " + nombre.substring(3) + " está vacía");
                    ranuras(false);
                } else {
                    confirmar("¿Cargar " + nombre + "? Se pierde lo no guardado.", () -> nativeCommand(CARGAR + ranura));
                }
            })
            .setOnCancelListener(dlg -> seguir())
            .show();
    }

    private void confirmar(String texto, Runnable si) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setMessage(texto)
            .setPositiveButton("Sí", (d, w) -> { menuAbierto = false; nativeCommand(SEGUIR); si.run(); })
            .setNegativeButton("No", (d, w) -> seguir())
            .setOnCancelListener(d -> seguir())
            .show();
    }

    private void seguir() {
        menuAbierto = false;
        nativeCommand(SEGUIR);
        Ui.pantallaCompleta(this);
    }

    private boolean autoguardado() {
        try { return Ajustes.abrir(this).getBool("General", "Autosave", false); } catch (Exception e) { return false; }
    }

    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override protected void onDestroy() {
        super.onDestroy();
        // Proceso propio (:juego): al salir se cierra entero para empezar limpio la próxima vez
        if (activo == this) activo = null;
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Al cerrar la pausa o volver a la app: otra vez sin reloj ni batería (SDL también las toca). */
    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }
}
