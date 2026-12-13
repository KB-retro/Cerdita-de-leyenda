package es.kbretro.cerdita;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.TextView;

/**
 * Aspecto común del lanzador y las opciones: los marcos azul y oro del menú de opciones del juego,
 * botones, iconos y el realce de la selección con mando.
 */
final class Ui {
    private Ui() {}

    static final int ORO = 0xFFE8C25A, ORO_CLARO = 0xFFFFE9A8, CREMA = 0xFFF5EBD0, GRIS = 0xFF9AA0B8;
    static final int AZUL = 0xF0101C44, AZUL_OSCURO = 0xF0080E26, AZUL_SEL = 0xFF2A4A9A;

    static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    static Typeface serif() { return Typeface.create(Typeface.SERIF, Typeface.BOLD); }

    /** Marco como el de los menús del juego: borde oscuro, filete de oro y línea clara por dentro. */
    static Drawable marco(Context c, int relleno, float radio) {
        GradientDrawable fuera = new GradientDrawable();
        fuera.setCornerRadius(dp(c, radio + 3));
        fuera.setColor(0xFF04060F);
        GradientDrawable oro = new GradientDrawable();
        oro.setCornerRadius(dp(c, radio + 1.5f));
        oro.setColor(ORO);
        GradientDrawable dentro = new GradientDrawable();
        dentro.setCornerRadius(dp(c, radio));
        dentro.setColor(relleno);
        dentro.setStroke(dp(c, 1), 0x66FFF1C8);
        LayerDrawable l = new LayerDrawable(new Drawable[] { fuera, oro, dentro });
        int a = dp(c, 1.5f), b = dp(c, 3.5f);
        l.setLayerInset(1, a, a, a, a);
        l.setLayerInset(2, b, b, b, b);
        return l;
    }

    static TextView texto(Context c, String s, float sp, int color, boolean negrita) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (negrita) t.setTypeface(serif());
        t.setShadowLayer(dp(c, 2), 0, dp(c, 1), Color.BLACK);
        return t;
    }

    static Button boton(Context c, String s, boolean grande) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(grande ? 0xFF2A1A04 : CREMA);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, grande ? 24 : 15);
        b.setTypeface(serif());
        b.setLetterSpacing(grande ? 0.08f : 0f);
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        if (grande) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFFFFE9A8, ORO, 0xFFB8862E });
            g.setCornerRadius(dp(c, 14));
            g.setStroke(dp(c, 2.5f), 0xFF5A3A08);
            b.setBackground(g);
        } else {
            b.setBackground(marco(c, AZUL, 10));
        }
        b.setStateListAnimator(null);
        foco(b, grande ? 14 : 10);
        return b;
    }

    /** Botón de la fila de abajo: icono grande y nombre debajo, como los accesos de Mewgatitos. */
    static Button icono(Context c, String simbolo, String nombre) {
        Button b = new Button(c);
        b.setText(simbolo + "\n" + nombre);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(CREMA);
        b.setLineSpacing(dp(c, 2), 1f);
        b.setBackground(marco(c, 0xD0101C44, 12));
        b.setPadding(dp(c, 2), dp(c, 6), dp(c, 2), dp(c, 4));
        b.setStateListAnimator(null);
        foco(b, 12);
        return b;
    }

    /**
     * Acceso del lanzador con el arte de @Cerebrosolido (res/drawable-nodpi/icono_*.png y placa_*.png): la imagen
     * de «lado» px de alto (y el ancho que le toque) con el nombre debajo (sin nombre si es null). Sin fondo propio: el marco va en la imagen.
     * Seleccionado con el mando, un brillo dorado que sigue el reborde del icono (late suavemente).
     */
    static Button iconoArte(Context c, int imagen, String nombre, int lado) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setBackground(null);
        b.setMinWidth(0); b.setMinHeight(0); b.setMinimumWidth(0); b.setMinimumHeight(0);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        if (nombre != null) {
            b.setText(nombre);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setTextColor(CREMA);
            b.setShadowLayer(dp(c, 3), 0, dp(c, 1), Color.BLACK);
            b.setCompoundDrawablePadding(dp(c, 1));
        } else {
            b.setText("");
            b.setTextSize(TypedValue.COMPLEX_UNIT_PX, 1);
            b.setIncludeFontPadding(false);
        }
        int m = (int) Math.ceil(lado * 0.1f);       // sitio para el brillo
        b.setPadding(m, m, m, nombre != null ? 0 : m);
        Brillo d = new Brillo(c, imagen);
        d.setBounds(0, 0, Math.round(lado * d.img.getWidth() / (float) d.img.getHeight()), lado);   // alto «lado»
        b.setCompoundDrawables(null, d, null, null);
        brilloAlFoco(b, () -> (Brilla) b.getCompoundDrawables()[1]);
        return b;
    }

    /** Lo que brilla al seleccionarlo con el mando. */
    interface Brilla { float nivel(); void nivel(float n); }

    /** Con el foco, el brillo late (0,55-1) y el botón crece un 5 %; sin él, se apaga. */
    static void brilloAlFoco(View b, java.util.function.Supplier<Brilla> d) {
        b.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) b.setDefaultFocusHighlightEnabled(false);
        android.animation.ValueAnimator[] anim = new android.animation.ValueAnimator[1];
        b.setOnFocusChangeListener((x, f) -> {
            if (anim[0] != null) anim[0].cancel();
            if (f) {
                anim[0] = android.animation.ValueAnimator.ofFloat(0.55f, 1f);
                anim[0].setDuration(700);
                anim[0].setRepeatMode(android.animation.ValueAnimator.REVERSE);
                anim[0].setRepeatCount(android.animation.ValueAnimator.INFINITE);
            } else {
                anim[0] = android.animation.ValueAnimator.ofFloat(d.get().nivel(), 0f);
                anim[0].setDuration(150);
            }
            anim[0].addUpdateListener(v -> {
                d.get().nivel((float) v.getAnimatedValue());
                x.invalidate();
            });
            anim[0].start();
            x.animate().scaleX(f ? 1.05f : 1f).scaleY(f ? 1.05f : 1f).setDuration(110).start();
        });
    }

    /** Cambia la imagen de un iconoArte (el altavoz de la música según el volumen) sin perder el brillo. */
    static void cambiarImagen(Button b, int imagen) {
        Drawable[] ds = b.getCompoundDrawables();
        Brillo viejo = (Brillo) ds[1];
        Brillo d = new Brillo(b.getContext(), imagen);
        d.setBounds(viejo.getBounds());
        d.nivel = viejo.nivel;
        b.setCompoundDrawables(null, d, null, null);
    }

    /** La imagen y, detrás, su brillo: el contorno del icono difuminado hacia fuera, en dorado. */
    static final class Brillo extends Drawable implements Brilla {
        final android.graphics.Bitmap img, halo;
        final int ox, oy;
        float nivel;
        final android.graphics.Paint pi = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        final android.graphics.Paint ph = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);

        @Override public float nivel() { return nivel; }
        @Override public void nivel(float n) { nivel = n; invalidateSelf(); }

        Brillo(Context c, int imagen) {
            img = android.graphics.BitmapFactory.decodeResource(c.getResources(), imagen);
            android.graphics.Paint blur = new android.graphics.Paint();
            blur.setMaskFilter(new android.graphics.BlurMaskFilter(img.getHeight() * 0.06f, android.graphics.BlurMaskFilter.Blur.OUTER));
            int[] off = new int[2];
            halo = img.extractAlpha(blur, off);
            ox = off[0]; oy = off[1];
            ph.setColor(0xFFFFE070);
        }

        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            if (nivel > 0.01f) {
                float s = b.width() / (float) img.getWidth();
                ph.setAlpha(Math.round(255 * Math.min(1f, nivel)));
                c.save();
                c.translate(b.left, b.top);
                c.scale(s, s);
                c.drawBitmap(halo, ox, oy, ph);
                c.drawBitmap(halo, ox, oy, ph);      // dos veces: más intenso cerca del borde
                c.restore();
            }
            c.drawBitmap(img, null, b, pi);
        }

        @Override public void setAlpha(int a) { pi.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { pi.setColorFilter(f); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * Selección con mando o teclado: halo dorado y un pequeño aumento. Se dibuja encima (foreground) para
     * no tapar el fondo propio de cada botón.
     */
    static void foco(View v, float radio) {
        Context c = v.getContext();
        v.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        GradientDrawable halo = new GradientDrawable();
        halo.setCornerRadius(dp(c, radio + 3));
        halo.setStroke(dp(c, 4), 0x88FFD070);
        GradientDrawable borde = new GradientDrawable();
        borde.setCornerRadius(dp(c, radio));
        borde.setStroke(dp(c, 2.5f), Color.WHITE);
        LayerDrawable m = new LayerDrawable(new Drawable[] { halo, borde });
        int in = dp(c, 3);
        m.setLayerInset(1, in, in, in, in);
        View.OnFocusChangeListener previo = v.getOnFocusChangeListener();
        v.setOnFocusChangeListener((x, f) -> {
            if (previo != null) previo.onFocusChange(x, f);
            if (Build.VERSION.SDK_INT >= 23) x.setForeground(f ? m : null);
            x.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(110).start();
        });
    }

    static boolean esAceptar(int k) {
        return k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
            || k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_SPACE;
    }

    static boolean esAtras(int k) {
        return k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE;
    }

    /** Texto de ayuda de los botones al pie, como las ayudas de botones del juego. */
    static TextView ayudaBotones(Context c, String s) {
        TextView t = texto(c, s, 13, CREMA, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 12), dp(c, 4), dp(c, 12), dp(c, 4));
        t.setBackground(marco(c, 0xC0080E26, 8));
        return t;
    }

    static void pantallaCompleta(Activity a) {
        android.view.Window w = a.getWindow();
        // sin reloj ni batería: pantalla completa también para SDL, y bajo el notch
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) {
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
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
}
