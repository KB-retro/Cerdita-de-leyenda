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
        ESCALADO_NO = 6, ESCALADO_SI = 7, RECARGAR_SHADER = 8, GUARDAR = 0x100, CARGAR = 0x200;
    // Ranuras de estado: saves/save1..save19.sav = «Ranura 2-20» del menú del juego (la 1, save0, es la del
    // autoguardado)
    static final int RANURAS = 20;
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

    /** Lo que el menú del juego pide a la app (hd_menu.c del parche, Host_PortAction), desde el hilo del juego. */
    static void accionPort(int accion) {
        Juego j = activo;
        if (j != null) j.runOnUiThread(() -> j.accion(accion));
    }

    /** Para el menú del juego: 1 hay botones en pantalla, 2 se ven, 4 hay segunda pantalla, 8 su mapa está puesto. */
    static int estadoPort() {
        Juego j = activo;
        if (j == null) return 0;
        // el menú lo pide en cada imagen: la segunda pantalla (llamada al sistema) se mira cada 2 s
        long ahora = android.os.SystemClock.uptimeMillis();
        if (ahora - segundaDesde > 2000) {
            segundaDesde = ahora;
            segunda = j.mapa != null && j.mapa.haySegunda();
        }
        int e = 0;
        if (j.mando != null) e |= 1;
        if (j.mando != null && j.mando.getVisibility() == Mando.VISIBLE) e |= 2;
        if (segunda) e |= 4;
        if (Mapa.activado(j)) e |= 8;
        return e;
    }

    private static volatile boolean segunda;
    private static volatile long segundaDesde = -10000;

    private void accion(int accion) {
        switch (accion) {
            case 1: captura(); break;   // el menú ya se cerró: la imagen es la del juego
            case 2:   // mostrar u ocultar los botones en pantalla
                if (mando != null) {
                    mando.setVisibility(mando.getVisibility() == Mando.VISIBLE ? Mando.GONE : Mando.VISIBLE);
                }
                break;
            case 3:   // colocar los botones: la partida en pausa hasta «Listo»
                if (mando == null || menuAbierto) break;
                menuAbierto = true;
                nativeCommand(PAUSA);
                mando.setVisibility(Mando.VISIBLE);
                mando.editar(this::seguir);
                break;
            case 4: {  // mapa de la segunda pantalla
                java.io.File f = Mapa.sinMapa(this);
                try { if (Mapa.activado(this)) f.createNewFile(); else f.delete(); } catch (java.io.IOException ignored) { }
                if (mapa != null) mapa.aplicar();
                break;
            }
            case 5:   // reiniciar, preguntando
                if (menuAbierto) break;
                menuAbierto = true;
                nativeCommand(PAUSA);
                confirmar("¿Reiniciar la partida? Se pierde lo no guardado.", () -> nativeCommand(REINICIAR));
                break;
        }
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
        // «Seguir» del lanzador: el estado más reciente (el juego espera a sus primeras imágenes para cargarlo)
        int estado = getIntent().getIntExtra(EXTRA_ESTADO, -1);
        try {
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
        return t;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        boolean deMando = esMando(e.getDevice(), e.getSource());
        // Solo Atrás (botón o gesto) = menú del juego, como Esc en el port de PC (abre y cierra el menú HD).
        // Todo lo del port está en ese menú, cada cosa en su sección (accionPort / estadoPort).
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK && mando != null && mando.editando()) {
            if (e.getAction() == KeyEvent.ACTION_UP) mando.terminarEdicion();   // Atrás = «Listo»
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && !menuAbierto) Mando.pulsar(KeyEvent.KEYCODE_ESCAPE);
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
