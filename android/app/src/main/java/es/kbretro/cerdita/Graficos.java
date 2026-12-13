package es.kbretro.cerdita;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * «Gráficos» del lanzador, con el aspecto de Opciones (fondo, marco azul y oro, ayuda de botones abajo):
 * dos estilos, Clásico y HD, cada uno con su descripción. Al elegir uno se aplica al momento
 * (Ajustes.estilo cambia solo esas opciones del zelda3.ini).
 */
public class Graficos extends Activity {
    private static final String[] MEJORAS_HD = {
        "Mundo continuo", "HUD de GBA", "Iluminación dinámica", "Modo 7 mejorado",
        "Trifuerza y cristales en 3D", "Efecto de calor y llamas", "Rayos de sol por las ventanas",
        "Brillo de los objetos recibidos", "Lluvia y relámpagos mejorados", "Niebla mejorada",
        "Agua y cascadas realistas", "Distinguir remolinos de Zoras", "Desenfoque tras menús y diálogos",
        "Sombras de personajes y enemigos", "Habitación bajo los pozos",
    };
    private static final String[] CLASICO = {
        "Paso de zona clásico (con transiciones rápidas)", "HUD clásico", "Sin efectos gráficos mejorados",
        "Se mantienen las mejoras de calidad de vida",
    };

    private Fondo fondo;
    private LinearLayout lista;
    private int actual = -1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout raiz = new FrameLayout(this);
        fondo = new Fondo(this);
        raiz.addView(fondo);
        View velo = new View(this);
        velo.setBackgroundColor(0x88000010);
        raiz.addView(velo);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int m = dp(14);
        col.setPadding(m * 2, m, m * 2, m);

        // cabecera: el título como la pestaña elegida de Opciones
        TextView titulo = Ui.texto(this, "Gráficos", 15, 0xFF2A1A04, true);
        titulo.setPadding(dp(14), dp(5), dp(14), dp(5));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Ui.ORO_CLARO, Ui.ORO });
        g.setCornerRadius(dp(8));
        titulo.setBackground(g);
        titulo.setShadowLayer(0, 0, 0, 0);
        LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lt.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(titulo, lt);

        FrameLayout panel = new FrameLayout(this);
        panel.setBackground(Ui.marco(this, Ui.AZUL, 10));
        panel.setPadding(dp(6), dp(6), dp(6), dp(6));
        ScrollView scroll = new ScrollView(this);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(8), dp(4), dp(8), dp(8));
        scroll.addView(lista);
        panel.addView(scroll);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(0, dp(8), 0, dp(8));
        col.addView(panel, lp);

        TextView ayuda = Ui.ayudaBotones(this, "✥ Elegir    Ⓐ Activar    Ⓑ Volver");
        ayuda.setOnClickListener(v -> finish());
        LinearLayout pie = new LinearLayout(this);
        pie.setGravity(Gravity.CENTER_VERTICAL);
        pie.addView(ayuda);
        android.widget.Button salir = Ui.boton(this, "✕ Salir", false);
        salir.setOnClickListener(v -> finish());
        salir.setFocusable(false);
        LinearLayout.LayoutParams ls = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        ls.leftMargin = dp(10);
        pie.addView(salir, ls);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        la.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(pie, la);

        raiz.addView(col);
        setContentView(raiz);
        Ui.pantallaCompleta(this);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        fondo.setActivo(true);
        Melodia.sonar(this);
        try {
            Ajustes.prepararIni(this);
            actual = Ajustes.estilo(Ajustes.abrir(this));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo leer zelda3.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        construir(actual == 0 ? 0 : 1);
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

    private void construir(int enfocar) {
        lista.removeAllViews();
        if (actual < 0) lista.addView(nota("Ahora tienes ajustes personalizados (cambiados a mano en Opciones o en el "
            + "menú del juego). Elige un estilo para volver a él."));
        View clasico = tarjeta(0, "Clásico", "Su aspecto original con ligeros retoques de calidad de vida.", CLASICO);
        View hd = tarjeta(1, "HD", "Lo mejor de Zelda3 HD. Lleva estas mejoras:", MEJORAS_HD);
        lista.addView(clasico);
        lista.addView(hd);
        lista.addView(nota("Cada opción se puede cambiar luego por separado en Opciones o en el menú del juego."));
        (enfocar == 0 ? clasico : hd).requestFocus();
    }

    /** Un estilo: ◉/○, nombre, «Activado» si es el actual, descripción y lista de lo que lleva. */
    private View tarjeta(int modo, String nombre, String descripcion, String[] puntos) {
        boolean activo = actual == modo;
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(12), dp(10), dp(12), dp(12));

        LinearLayout cab = new LinearLayout(this);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        TextView marca = Ui.texto(this, activo ? "◉" : "○", 20, activo ? Ui.ORO : Ui.GRIS, true);
        marca.setPadding(0, 0, dp(10), 0);
        cab.addView(marca);
        cab.addView(Ui.texto(this, nombre, 20, activo ? Ui.ORO_CLARO : Ui.CREMA, true),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (activo) {
            TextView on = Ui.texto(this, "Activado", 13, 0xFF2A1A04, true);
            on.setPadding(dp(10), dp(3), dp(10), dp(3));
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Ui.ORO_CLARO, Ui.ORO });
            g.setCornerRadius(dp(8));
            on.setBackground(g);
            on.setShadowLayer(0, 0, 0, 0);
            cab.addView(on);
        }
        t.addView(cab);

        TextView d = Ui.texto(this, descripcion, 15, Ui.CREMA, false);
        d.setPadding(dp(30), dp(4), 0, dp(4));
        t.addView(d);

        // lo que lleva, en dos columnas si hay sitio
        int columnas = getResources().getConfiguration().screenWidthDp >= 560 ? 2 : 1;
        int filas = (puntos.length + columnas - 1) / columnas;
        LinearLayout tabla = new LinearLayout(this);
        tabla.setPadding(dp(30), 0, 0, 0);
        for (int c = 0; c < columnas; c++) {
            LinearLayout cc = new LinearLayout(this);
            cc.setOrientation(LinearLayout.VERTICAL);
            for (int i = c * filas; i < Math.min(puntos.length, (c + 1) * filas); i++) {
                TextView p = Ui.texto(this, "✦ " + puntos[i], 13, Ui.GRIS, false);
                p.setPadding(0, dp(1), dp(8), dp(1));
                cc.addView(p);
            }
            tabla.addView(cc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        t.addView(tabla);

        // marco propio: oro si es el activo; con el foco, la banda azul clara de Opciones
        GradientDrawable normal = new GradientDrawable();
        normal.setCornerRadius(dp(10));
        normal.setColor(activo ? 0x40E8C25A : 0x200A1230);
        normal.setStroke(dp(activo ? 2 : 1), activo ? Ui.ORO : 0x55FFF1C8);
        GradientDrawable sel = new GradientDrawable();
        sel.setCornerRadius(dp(10));
        sel.setColor(Ui.AZUL_SEL);
        sel.setStroke(dp(2), Ui.ORO);
        t.setBackground(normal);
        t.setFocusable(true);
        t.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) t.setDefaultFocusHighlightEnabled(false);
        t.setOnFocusChangeListener((x, f) -> x.setBackground(f ? sel : normal));
        t.setOnClickListener(v -> elegir(modo));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void elegir(int modo) {
        try {
            Ini ini = Ajustes.abrir(this);
            Ajustes.estilo(ini, modo == 1);
            ini.guardar();
            actual = modo;
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        construir(modo);
    }

    private View nota(String s) {
        TextView t = Ui.texto(this, s, 13, Ui.GRIS, false);
        t.setPadding(dp(8), dp(8), dp(8), dp(2));
        return t;
    }

    private int dp(float v) { return Ui.dp(this, v); }
}
