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
    static final int PAUSA = 1, SEGUIR = 2, REINICIAR = 3, SALIR = 4, GUARDAR = 0x100, CARGAR = 0x200;
    static final int RANURA = 1; // la 0 es la del autoguardado

    static native void nativeCommand(int cmd);

    private Mando mando;
    private Mapa.Control mapa;
    private android.widget.TextView flotante;
    private boolean menuAbierto;

    @Override protected String[] getLibraries() { return new String[] { "SDL2", "main" }; }

    @Override protected String[] getArguments() {
        return new String[] { Datos.carpeta(this).getAbsolutePath() };
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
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
        mapa = new Mapa.Control(this);   // mapa en la segunda pantalla (AYN Thor…), si la hay
        Consola.maximaFrecuencia(this);   // 120 Hz en la Odin 2 Portal (con "Fluidez por encima de 60 Hz")
        Ui.pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        if (mapa != null) mapa.empezar();
    }

    @Override protected void onPause() {
        if (mapa != null) mapa.parar();
        super.onPause();
    }

    private static boolean esMando(InputDevice d, int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            || (d != null && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD);
    }

    private void usandoMando() {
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
            if (deMando) usandoMando();
            return true;
        }
        if (deMando) usandoMando();
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (esMando(e.getDevice(), e.getSource())) usandoMando();
        return super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        // Tocar la pantalla vuelve a mostrar los botones si estaban ocultos por usar un mando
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
        String[] items = {
            "Continuar",
            "Opciones del juego (mejoras HD, shaders, controles…)",
            "Guardar estado",
            "Cargar estado",
            botones ? "Ocultar botones en pantalla" : "Mostrar botones en pantalla",
            "Reiniciar",
            "Volver al lanzador",
        };
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Pausa")
            .setItems(items, (dlg, i) -> {
                switch (i) {
                    case 1: seguir(); Mando.pulsar(android.view.KeyEvent.KEYCODE_ESCAPE); return;
                    case 2: nativeCommand(GUARDAR + RANURA); aviso("Estado guardado"); break;
                    case 3: nativeCommand(CARGAR + RANURA); break;
                    case 4: if (mando != null) mando.setVisibility(botones ? Mando.GONE : Mando.VISIBLE); break;
                    case 5: confirmar("¿Reiniciar la partida? Se pierde lo no guardado.", () -> nativeCommand(REINICIAR)); return;
                    case 6: confirmar("¿Volver al lanzador? Se pierde lo no guardado"
                            + (autoguardado() ? " (el autoguardado lo guarda)." : "."),
                            () -> nativeCommand(SALIR)); return;
                }
                seguir();
            })
            .setOnCancelListener(dlg -> seguir())
            .create();
        d.show();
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
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Al cerrar la pausa o volver a la app: otra vez sin reloj ni batería (SDL también las toca). */
    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }
}
