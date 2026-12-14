package es.kbretro.cerdita;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Pantallas del lanzador con el aspecto de Opciones (Gráficos, Backup, Salir): fondo, título en una pestaña dorada,
 * panel azul con marco de oro, tarjetas que se eligen y, abajo, la ayuda de los botones y «✕ Salir».
 */
abstract class Marco extends Activity {
    protected Fondo fondo;
    protected LinearLayout lista;
    private ScrollView scroll;

    /** Foco en la tarjeta y el panel arriba del todo (o en el principio de la tarjeta, si queda más abajo):
     *  al pedir el foco el ScrollView enseñaba la tarjeta entera y, si era larga, empezaba abajo del todo. */
    protected void enfocar(View v) {
        v.requestFocus();
        lista.post(() -> {
            v.requestFocus();   // otra vez ya colocada (si no, a veces se quedaba en «✕ Salir»)
            int top = v.getTop();
            scroll.scrollTo(0, top + dp(40) <= scroll.getHeight() ? 0 : top);
        });
    }
    protected Button salir;

    /** Monta la pantalla; el contenido va en {@link #lista}. */
    protected void montar(String titulo, String ayudaTexto) { montar(titulo, ayudaTexto, false); }

    /** compacto: el panel mide lo que su contenido (no toda la altura) y la pantalla va centrada. */
    protected void montar(String titulo, String ayudaTexto, boolean compacto) {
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

        TextView t = Ui.texto(this, titulo, 15, 0xFF2A1A04, true);
        t.setPadding(dp(14), dp(5), dp(14), dp(5));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Ui.ORO_CLARO, Ui.ORO });
        g.setCornerRadius(dp(8));
        t.setBackground(g);
        t.setShadowLayer(0, 0, 0, 0);
        LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lt.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(t, lt);

        FrameLayout panel = new FrameLayout(this);
        panel.setBackground(Ui.marco(this, Ui.AZUL, 10));
        panel.setPadding(dp(6), dp(6), dp(6), dp(6));
        ScrollView scroll = new ScrollView(this);
        scroll.setFocusable(false);   // el foco, a las tarjetas: el panel entero no se resalta
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(8), dp(4), dp(8), dp(8));
        scroll.addView(lista);
        this.scroll = scroll;
        panel.addView(scroll);
        LinearLayout.LayoutParams lp = compacto
            ? new LinearLayout.LayoutParams(Math.min(dp(560), getResources().getDisplayMetrics().widthPixels - 4 * m), ViewGroup.LayoutParams.WRAP_CONTENT)
            : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(0, dp(8), 0, dp(8));
        if (compacto) {
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            col.setGravity(Gravity.CENTER_VERTICAL);
        }
        col.addView(panel, lp);

        LinearLayout pie = pie(this, ayudaTexto, this::finish);
        salir = (Button) pie.getTag();
        col.addView(pie, pieParams());

        raiz.addView(col);
        setContentView(raiz);
        Ui.pantallaCompleta(this);
    }

    /**
     * Abajo: la ayuda de los botones (solo informa: no coge el foco) y «✕ Salir», al que se baja con el mando
     * para salir sin pulsar Ⓑ.
     */
    static LinearLayout pie(Activity a, String ayudaTexto, Runnable alSalir) {
        TextView ayuda = Ui.ayudaBotones(a, ayudaTexto);
        ayuda.setFocusable(false);
        ayuda.setClickable(false);
        LinearLayout pie = new LinearLayout(a);
        pie.setGravity(Gravity.CENTER_VERTICAL);
        pie.addView(ayuda);
        Button b = Ui.boton(a, "✕ Salir", false);
        b.setOnClickListener(v -> alSalir.run());
        LinearLayout.LayoutParams ls = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 34));
        ls.leftMargin = Ui.dp(a, 10);
        pie.addView(b, ls);
        pie.setClipChildren(false);
        pie.setClipToPadding(false);
        pie.setTag(b);
        return pie;
    }

    static LinearLayout.LayoutParams pieParams() {
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        la.gravity = Gravity.CENTER_HORIZONTAL;
        return la;
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        if (fondo != null) fondo.setActivo(true);
        Melodia.sonar(this);
    }

    @Override protected void onPause() {
        super.onPause();
        if (fondo != null) fondo.setActivo(false);
        Melodia.pausar();
    }

    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }

    /**
     * Una tarjeta que se elige: marca (◉/○ u otro símbolo), nombre, «Activado» si toca, descripción y, si hay,
     * una lista de puntos (en dos columnas si hay sitio).
     */
    protected View tarjeta(String marca, boolean activo, String nombre, String descripcion, String[] puntos, Runnable accion) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(12), dp(10), dp(12), dp(12));

        LinearLayout cab = new LinearLayout(this);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        TextView mk = Ui.texto(this, marca, 20, activo ? Ui.ORO : Ui.GRIS, true);
        mk.setPadding(0, 0, dp(10), 0);
        mk.setMinWidth(dp(20));
        cab.addView(mk);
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

        if (descripcion != null) {
            TextView d = Ui.texto(this, descripcion, 15, Ui.CREMA, false);
            d.setPadding(dp(30), dp(4), 0, dp(4));
            t.addView(d);
        }

        if (puntos != null && puntos.length > 0) {
            int columnas = puntos.length > 4 && getResources().getConfiguration().screenWidthDp >= 560 ? 2 : 1;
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
        }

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
        if (accion != null) {
            t.setFocusable(true);
            t.setClickable(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) t.setDefaultFocusHighlightEnabled(false);
            t.setOnFocusChangeListener((x, f) -> x.setBackground(f ? sel : normal));
            t.setOnClickListener(v -> accion.run());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        t.setLayoutParams(lp);
        return t;
    }

    protected View nota(String s) {
        TextView t = Ui.texto(this, s, 13, Ui.GRIS, false);
        t.setPadding(dp(8), dp(8), dp(8), dp(2));
        return t;
    }

    protected int dp(float v) { return Ui.dp(this, v); }
}
