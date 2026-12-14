package es.kbretro.cerdita;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Opciones con las mismas secciones, el mismo orden y los mismos textos que el menú de opciones del
 * juego de Zelda3 HD (src/hd_menu.c, con sus traducciones al español). Leen y escriben el mismo
 * zelda3.ini que el menú del juego, clave a clave: lo que se cambia en un sitio aparece en el otro.
 * Con mando se usan como el menú del juego: cruceta arriba/abajo elige, izquierda/derecha o A cambia,
 * L/R cambia de sección y B vuelve.
 */
public class Opciones extends Activity {
    private static final String[] SECCIONES = { "General", "Gráficos", "Interfaz", "Juego", "Objetos", "Audio", "Controles", "Créditos" };
    private static final String[] NO_SI = { "No", "Sí" };

    private Ini ini;
    private int seccion;
    private static final String[] TRUCOS = { "OneHitKill", "InfiniteLife", "InfiniteMagic", "InfiniteRupees", "InfiniteBombs", "InfiniteArrows" };
    private static final String[] NOMBRES_TRUCOS = { "Matar de un golpe", "Vida infinita", "Magia infinita", "Rupias infinitas",
        "Bombas infinitas", "Flechas infinitas" };
    private LinearLayout lista, pestanas;
    private ScrollView scroll;
    private Fondo fondo;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Releen el valor de cada fila: una opción puede cambiar otras (HUD moderno ↔ HUD GBA…). */
    private final List<Runnable> refrescos = new ArrayList<>();

    /** Una opción: nombre, valores que se muestran y cómo se lee y se guarda. */
    private static final class Op {
        final String nombre;
        final String[] valores;
        final IntSupplier leer;
        final IntConsumer escribir;
        Op(String n, String[] v, IntSupplier l, IntConsumer e) { nombre = n; valores = v; leer = l; escribir = e; }
    }

    /** Fila de acción (un botón dentro de la lista). */
    private static final class Accion {
        final String nombre;
        final Runnable hacer;
        Accion(String n, Runnable r) { nombre = n; hacer = r; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        seccion = b != null ? b.getInt("seccion", 0) : getIntent().getIntExtra("seccion", 0);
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

        // cabecera: L ◀ secciones ▶ R, como el cambio de página del menú del juego
        LinearLayout cab = new LinearLayout(this);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = Ui.texto(this, "L ◀", 16, Ui.ORO, true);
        l.setPadding(0, 0, dp(8), 0);
        l.setOnClickListener(v -> cambiarSeccion(-1));
        cab.addView(l);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        pestanas = new LinearLayout(this);
        hs.addView(pestanas);
        cab.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView r = Ui.texto(this, "▶ R", 16, Ui.ORO, true);
        r.setPadding(dp(8), 0, 0, 0);
        r.setOnClickListener(v -> cambiarSeccion(1));
        cab.addView(r);
        col.addView(cab);

        // panel con el marco del menú del juego
        FrameLayout panel = new FrameLayout(this);
        panel.setBackground(Ui.marco(this, Ui.AZUL, 10));
        panel.setPadding(dp(6), dp(6), dp(6), dp(6));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setFocusable(false);   // el foco, a las opciones: el panel entero no se resalta
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(8), dp(4), dp(8), dp(8));
        scroll.addView(lista);
        panel.addView(scroll);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(0, dp(8), 0, dp(8));
        col.addView(panel, lp);

        // abajo: la ayuda de los botones (sin foco) y, a su lado, «Salir» de las opciones (vuelve al lanzador)
        col.addView(Marco.pie(this, "✥ Elegir    ◀ ▶ / Ⓐ Cambiar    L / R Sección    Ⓑ Volver", this::finish), Marco.pieParams());

        raiz.addView(col);
        setContentView(raiz);
        Ui.pantallaCompleta(this);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("seccion", seccion);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.pantallaCompleta(this);
        fondo.setActivo(true);
        Melodia.sonar(this);
        // releer el ini: puede haberlo cambiado el menú del juego
        try {
            Ajustes.prepararIni(this);
            ini = Ajustes.abrir(this);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo leer zelda3.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        construir(true);
    }

    @Override protected void onPause() {
        super.onPause();
        fondo.setActivo(false);
        Melodia.pausar();
    }

    // Trucos escondidos: se desbloquean con un código de mando clásico (↑ ↑ ↓ ↓ L R L R B A) o tocando 7 veces
    // «Créditos»; luego salen siempre en General (prefs «trucos»), y también si alguno está puesto en el ini
    private static final int[] CODIGO = { KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A };
    private int codigo, tragar = -1, toquesCreditos;

    private boolean trucosVisibles() {
        if (Ajustes.prefs(this).getBoolean("trucos", false)) return true;
        for (String k : TRUCOS) if (ini.getBool("Cheats", k, false)) return true;
        return false;
    }

    private void desbloquearTrucos() {
        toquesCreditos = 0;
        if (!Ajustes.prefs(this).getBoolean("trucos", false))
            Toast.makeText(this, "¡Trucos desbloqueados! Están en General", Toast.LENGTH_LONG).show();
        Ajustes.prefs(this).edit().putBoolean("trucos", true).apply();
        seccion = 0;
        construir(true);
    }

    /** Sigue el código; true si la tecla es el B o el A del final (no hacen lo suyo: B saldría de Opciones). */
    private boolean seguirCodigo(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == tragar) {
            if (e.getAction() == KeyEvent.ACTION_UP) tragar = -1;
            return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) return false;
        if (k == CODIGO[codigo]) codigo++;
        else codigo = k == CODIGO[0] ? (codigo == 2 ? 2 : 1) : 0;   // (↑ ↑ ↑: siguen valiendo los dos últimos)
        if (codigo < CODIGO.length - 2) return false;
        if (k != KeyEvent.KEYCODE_BUTTON_B && k != KeyEvent.KEYCODE_BUTTON_A) return false;
        tragar = k;
        if (codigo == CODIGO.length) { codigo = 0; desbloquearTrucos(); }
        return true;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (seguirCodigo(e)) return true;
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1
                || k == KeyEvent.KEYCODE_PAGE_UP || k == KeyEvent.KEYCODE_PAGE_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                cambiarSeccion(k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_PAGE_UP ? -1 : 1);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void cambiarSeccion(int d) {
        seccion = (seccion + d + SECCIONES.length) % SECCIONES.length;
        construir(true);
    }

    // ------------------------------------------------------------------ construcción

    private void construir(boolean enfocar) {
        pestanas.removeAllViews();
        for (int i = 0; i < SECCIONES.length; i++) {
            TextView t = Ui.texto(this, SECCIONES[i], 15, i == seccion ? 0xFF2A1A04 : Ui.CREMA, true);
            t.setPadding(dp(12), dp(5), dp(12), dp(5));
            if (i == seccion) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Ui.ORO_CLARO, Ui.ORO });
                g.setCornerRadius(dp(8));
                t.setBackground(g);
                t.setShadowLayer(0, 0, 0, 0);
            }
            int idx = i;
            t.setOnClickListener(v -> {
                // sin mando: tocar 7 veces seguidas la pestaña «Créditos» ya abierta desbloquea los trucos
                if (idx == seccion && idx == SECCIONES.length - 1 && ++toquesCreditos >= 7) desbloquearTrucos();
                else if (idx != seccion) toquesCreditos = 0;
                seccion = idx;
                construir(true);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(dp(2), 0, dp(2), 0);
            pestanas.addView(t, p);
        }
        View sel = pestanas.getChildAt(seccion);
        pestanas.post(() -> ((HorizontalScrollView) pestanas.getParent()).smoothScrollTo(Math.max(0, sel.getLeft() - dp(40)), 0));

        lista.removeAllViews();
        refrescos.clear();
        View primera = null;
        for (Object o : opciones(seccion)) {
            View v;
            if (o instanceof String) v = cabecera((String) o);
            else if (o instanceof Op) v = fila((Op) o);
            else if (o instanceof Accion) v = accion((Accion) o);
            else v = nota(((CharSequence) o).toString());
            lista.addView(v);
            if (primera == null && v.isFocusable()) primera = v;
        }
        scroll.scrollTo(0, 0);
        if (enfocar && primera != null) primera.requestFocus();
    }

    private View cabecera(String s) {
        TextView t = Ui.texto(this, s, 14, Ui.ORO, true);
        t.setLetterSpacing(0.06f);
        t.setPadding(dp(6), dp(12), dp(6), dp(3));
        return t;
    }

    private View nota(String s) {
        TextView t = Ui.texto(this, s, 13, Ui.GRIS, false);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        return t;
    }

    private View fila(Op op) {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(10), 0, dp(4), 0);
        f.setMinimumHeight(dp(42));
        TextView nombre = Ui.texto(this, op.nombre, 16, Ui.CREMA, false);
        f.addView(nombre, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView izq = Ui.texto(this, "◀", 15, Ui.ORO, true), der = Ui.texto(this, "▶", 15, Ui.ORO, true);
        TextView valor = Ui.texto(this, "", 16, Ui.ORO_CLARO, true);
        valor.setGravity(Gravity.CENTER);
        valor.setMinWidth(dp(150));
        izq.setPadding(dp(12), dp(8), dp(6), dp(8));
        der.setPadding(dp(6), dp(8), dp(12), dp(8));
        f.addView(izq); f.addView(valor); f.addView(der);
        int[] i = { Math.max(0, Math.min(op.valores.length - 1, op.leer.getAsInt())) };
        valor.setText(op.valores[i[0]]);
        Runnable releer = () -> {
            i[0] = Math.max(0, Math.min(op.valores.length - 1, op.leer.getAsInt()));
            valor.setText(op.valores[i[0]]);
        };
        refrescos.add(releer);
        IntConsumer paso = d -> {
            i[0] = (i[0] + d + op.valores.length) % op.valores.length;
            op.escribir.accept(i[0]);
            guardar();
            // el valor puede haberse ajustado (p. ej. música sin pistas) y con él otras opciones
            for (Runnable x : new ArrayList<>(refrescos)) x.run();
            valor.setAlpha(0.3f);
            valor.animate().alpha(1f).setDuration(140).start();
        };
        izq.setOnClickListener(v -> paso.accept(-1));
        der.setOnClickListener(v -> paso.accept(1));
        f.setOnClickListener(v -> paso.accept(1));
        f.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_DPAD_LEFT && k != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) paso.accept(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            return true;
        });
        seleccionable(f);
        return f;
    }

    private View accion(Accion a) {
        TextView t = Ui.texto(this, "▸ " + a.nombre, 16, Ui.ORO, true);
        t.setPadding(dp(10), dp(10), dp(10), dp(10));
        t.setMinimumHeight(dp(42));
        t.setOnClickListener(v -> a.hacer.run());
        seleccionable(t);
        return t;
    }

    /** Fila seleccionable: banda azul clara como el cursor del menú del juego. */
    private void seleccionable(View v) {
        v.setFocusable(true);
        v.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        GradientDrawable sel = new GradientDrawable();
        sel.setCornerRadius(dp(8));
        sel.setColor(Ui.AZUL_SEL);
        sel.setStroke(dp(2), Ui.ORO);
        v.setOnFocusChangeListener((x, f) -> x.setBackground(f ? sel : null));
    }

    private void guardar() {
        try { ini.guardar(); } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ opciones

    /** Claves del ini de la sección que se está construyendo (para «Restablecer esta sección»). */
    private final List<String[]> claves = new ArrayList<>();

    private Op si(String sec, String clave, String nombre, boolean def) {
        claves.add(new String[] { sec, clave });
        return new Op(nombre, NO_SI, () -> ini.getBool(sec, clave, def) ? 1 : 0, v -> {
            ini.set(sec, clave, v == 1);
            dependencias(clave, v == 1);
        });
    }

    /** Lo mismo que hace el menú del juego (hd_menu.c, Activate) al cambiar estas opciones. */
    private void dependencias(String clave, boolean si) {
        final String F = "Features";
        switch (clave) {
            case "ModernHud": if (si) ini.set(F, "GbaHud", false); break;               // no los dos HUD
            case "GbaHud": if (si) ini.set(F, "ModernHud", false); break;
            case "ModernDungeonMap": if (si) ini.set(F, "ImprovedDungeonMap", false); break;
            case "ImprovedDungeonMap": if (si) ini.set(F, "ModernDungeonMap", false); break;
            case "ItemSwitchLR": if (!si) ini.set(F, "ItemSwitchLRLimit", false); break;
            // sin Mundo continuo, con bandas (todo menos 8:7): transiciones rápidas
            case "ContinuousWorld": if (!si && Ajustes.formato(ini) != Ajustes.SIN_BANDAS) ini.set(F, "FastTransitions", true); break;
        }
    }

    /** Disposición del mando ([GamepadMap] Controls, como «Disposición del mando» del menú del juego, hd_menu.c
     *  PadLayout): Nintendo = por letra, Xbox = por posición; «Personalizado» si se cambiaron a mano. */
    private Op botonesMando() {
        claves.add(new String[] { "GamepadMap", "Controls" });
        return new Op("Disposición del mando", new String[] { "Nintendo", "Xbox", "Personalizado" }, () -> {
            String v = ini.get("GamepadMap", "Controls", Ajustes.POR_LETRA).replace(" ", "");
            if (v.equalsIgnoreCase(Ajustes.POR_LETRA.replace(" ", ""))) return 0;
            if (v.equalsIgnoreCase(Ajustes.POR_POSICION.replace(" ", ""))) return 1;
            return 2;
        }, i -> ini.set("GamepadMap", "Controls", i == 1 ? Ajustes.POR_POSICION : Ajustes.POR_LETRA));
    }

    private Op lista(String sec, String clave, String nombre, String[] mostrados, String[] valoresIni, int def) {
        claves.add(new String[] { sec, clave });
        return new Op(nombre, mostrados, () -> {
            String v = ini.get(sec, clave, null);
            if (v == null) return def;
            for (int i = 0; i < valoresIni.length; i++) if (valoresIni[i].equalsIgnoreCase(v.trim())) return i;
            return def;
        }, i -> ini.set(sec, clave, valoresIni[i]));
    }

    private List<Object> opciones(int s) {
        List<Object> o = new ArrayList<>();
        claves.clear();
        final String G = "General", GR = "Graphics", F = "Features", S = "Sound";
        switch (s) {
            case 0: // General (en Android siempre a pantalla completa y al formato de la pantalla)
                o.add("Rendimiento");
                o.add(si(G, "VSync", "VSync", true));
                o.add("Idioma");
                o.add(idioma());
                // los trucos de Zelda3 HD que no necesitan teclado ([Cheats] del zelda3.ini; los de tecla, no),
                // escondidos hasta meter el código (seguirCodigo)
                if (trucosVisibles()) {
                    o.add("Trucos");
                    o.add(normal("Para ir rápido a una parte del juego. Se aplican al empezar la partida."));
                    for (int i = 0; i < TRUCOS.length; i++) o.add(si("Cheats", TRUCOS[i], NOMBRES_TRUCOS[i], false));
                }
                o.add("Ajustes por defecto");
                o.add(normal("Restablece todos los ajustes por defecto (los del juego y los botones en pantalla). Las partidas no se tocan."));
                o.add(new Accion("Restablecer los ajustes por defecto", () -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setMessage("¿Restablecer los ajustes por defecto? Las partidas no se tocan.")
                    .setPositiveButton("Restablecer", (d, w) -> {
                        try {
                            Ajustes.restaurar(this);
                            ini = Ajustes.abrir(this);
                            construir(true);
                            Toast.makeText(this, "Ajustes por defecto restablecidos", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton("Cancelar", null)
                    .show()));
                break;
            case 1: // Gráficos
                o.add("Aspecto HD");
                o.add(si(GR, "HighRefreshInterpolation", "Fluidez por encima de 60 Hz", false));
                o.add(si(GR, "DynamicLighting", "Iluminación dinámica", false));
                o.add(si(GR, "EnhancedMode7", "Mode7 mejorado", true));
                o.add(si(GR, "SharpTriforce", "Trifuerza y cristales en 3D", true));
                o.add("Shader");
                o.add(lista(GR, "Shader", "Shader", new String[] { "Ninguno", "Four Swords", "CRT MIT", "Líneas de escaneo", "Escalado nítido (tipo FSR)",
                        "Pantalla LCD", "Pixel art suave", "Color de tele" },
                    new String[] { "", "shaders/foursword/foursword.glslp", "shaders/crt-mit/crt-mit.glslp",
                        "shaders/scanlines/scanlines.glslp", "shaders/nitido/nitido.glslp",
                        "shaders/lcd/lcd.glslp", "shaders/suave/suave.glslp", "shaders/tele/tele.glslp" }, 0));
                // las del port en el menú del juego (parche, hd_menu.c): solo los shaders propios tienen intensidad
                o.add(lista(GR, "ShaderStrength", "Intensidad del shader", new String[] { "Suave", "Media", "Fuerte" }, new String[] { "1", "2", "3" }, 1));
                o.add("Imagen");
                o.add(si(GR, "IntegerScale", "Escalado entero (píxeles exactos)", false));
                o.add(lista(GR, "Brightness", "Brillo", new String[] { "-4", "-3", "-2", "-1", "Normal", "+1", "+2", "+3", "+4" }, new String[] { "-4", "-3", "-2", "-1", "0", "1", "2", "3", "4" }, 4));
                o.add(lista(GR, "Contrast", "Contraste", new String[] { "-4", "-3", "-2", "-1", "Normal", "+1", "+2", "+3", "+4" }, new String[] { "-4", "-3", "-2", "-1", "0", "1", "2", "3", "4" }, 4));
                o.add(si(GR, "ShowFps", "Contador de FPS", false));
                o.add("Estilo y colores");
                o.add(si(GR, "OfficialArtwork", "Aspecto de las ilustraciones oficiales", false));
                o.add(si(GR, "BlondLink", "Link rubio", false));
                o.add(si(GR, "TriforceTitle", "Título \"La Trifuerza de los Dioses\"", false));
                o.add("Efectos");
                o.add(si(GR, "FxHeatAndFlames", "Efecto de calor y llamas", false));
                o.add(si(GR, "FxWindowRays", "Rayos de sol por las ventanas", false));
                o.add(si(GR, "FxItemGlow", "Brillo de los objetos recibidos", false));
                o.add(si(GR, "FxRain", "Lluvia y relámpagos mejorados", false));
                o.add(si(GR, "FxForestFog", "Niebla mejorada", false));
                o.add(si(GR, "FxWater", "Agua y cascadas realistas", false));
                o.add(si(GR, "FxWhirlpoolGlow", "Distinguir remolinos de Zoras", false));
                o.add(si(GR, "FxMenuBlur", "Desenfoque tras menús y diálogos", false));
                o.add(si(GR, "FxSpriteShadows", "Sombras de personajes y enemigos", false));
                o.add(si(GR, "FxPitDepth", "Habitación bajo los pozos", false));
                o.add(si(GR, "DimFlashes", "Menos destellos (VC)", false));
                o.add(si(GR, "DimFlashesGba", "Menos destellos (GBA)", false));
                break;
            case 2: // Interfaz
                o.add("HUD");
                o.add(si(F, "ModernHud", "HUD moderno", false));
                o.add(si(F, "GbaHud", "HUD GBA", false));
                o.add(si(F, "DungeonNames", "Nombres de las mazmorras", false));
                o.add(si(GR, "FxButtonHints", "Ayudas de botones", false));
                o.add(si(F, "ShowMaxItemsInYellow", "Indicar recursos al máximo", false));
                o.add("Mapas");
                o.add(si(F, "ImprovedWorldMap", "Mapa mejorado", false));
                o.add(si(F, "ImprovedDungeonMap", "Mapa de mazmorras mejorado", false));
                o.add(si(F, "ModernDungeonMap", "Mapa de mazmorras moderno", false));
                o.add(si(F, "ProgressiveMap", "Mapa progresivo", false));
                o.add(si(F, "LakeClearing", "Mapa como A Link Between Worlds", false));
                o.add("Diálogos");
                o.add(lista(F, "TextSpeed", "Velocidad", new String[] { "Original", "Rápida manteniendo A o B", "Instantáneo" }, new String[] { "0", "1", "2" }, 0));
                o.add(si(GR, "HdText", "Texto de diálogo nítido", false));
                o.add(si(GR, "ModernText", "Texto moderno", false));
                break;
            case 3: // Juego
                o.add("Mundo y transiciones");
                o.add(si(F, "FastTransitions", "Transiciones rápidas", false));
                o.add(si(F, "ContinuousWorld", "Mundo continuo", false));
                o.add(si(GR, "FxSoftIris", "Círculo de transición suave", false));
                o.add("Movimiento y viaje");
                o.add(si(F, "TurnWhileDashing", "Girar mientras se corre", false));
                o.add(si(F, "MirrorToDarkworld", "Espejo al Mundo de las Tinieblas", false));
                o.add(si(F, "BirdTravelPoint9", "Punto de viaje 9", false));
                o.add("Mazmorras");
                o.add(si(F, "IcePalaceGba", "Palacio 6 como en GBA", false));
                o.add("Partidas e inicio");
                o.add(si(G, "Autosave", "Continuar donde lo dejaste", false));
                o.add(si(F, "SkipIntroOnKeypress", "Saltar la intro con un botón", true));
                o.add(si(F, "SaveHeartsAndMagic", "Guardar corazones y magia", false));
                o.add("Correcciones");
                o.add(si(F, "MiscBugFixes", "Correcciones menores varias", false));
                o.add(si(F, "GameChangingBugFixes", "Correcciones importantes", false));
                o.add(si(F, "GbaMinorFixes", "Correcciones varias de GBA", false));
                break;
            case 4: // Objetos
                o.add("Selección de objetos");
                o.add(si(F, "ItemOnX", "Botón X para objetos", false));
                o.add(normal("Con el menú de objetos (START) abierto, mantén X y elige un objeto: X lo usa. El mapa pasa a SELECT."));
                o.add(si(F, "ItemSwitchLR", "Cambiar objetos con L y R", false));
                o.add(si(F, "ItemOnLR", "Botones L y R para objetos", false));
                o.add(si(F, "ItemSwitchLRLimit", "L/R solo en los 4 primeros objetos", false));
                o.add(si(F, "ModernItemMenu", "Menú de objetos moderno", false));
                o.add(si(F, "ExtendedInventory", "Inventario ampliado", false));
                o.add("Interacción con el entorno");
                o.add(si(F, "SwordAndItemsInteraction", "Espada y objetos como en GBA", false));
                o.add(si(F, "FsaItems", "Objetos como en FSA", false));
                o.add(si(F, "BurnAndFreezeInteraction", "Interacción de fuego y hielo", false));
                o.add(si(F, "StuckArrows", "Flechas clavadas en las paredes", false));
                o.add(si(F, "EnchantedRocks", "Rocas encantadas", false));
                o.add("Objetos y combate");
                o.add(si(F, "ItemsRefillResources", "Los objetos recargan recursos", false));
                o.add(si(F, "GoldPotion", "Poción dorada", false));
                o.add(si(F, "GbaEnemyDamage", "Daño de enemigos como en GBA", false));
                o.add(si(F, "HurricaneSpin", "Giro huracán", false));
                o.add(si(F, "MoreActiveBombs", "Más bombas activas", false));
                o.add(si(F, "CarryMoreRupees", "Cartera más grande", false));
                break;
            case 5: // Audio
                o.add("Salida");
                o.add(si(S, "Mute", "Silencio", false));
                o.add(si(S, "EnableAudio", "Activar audio", true));
                o.add(lista(S, "Volume", "Volumen", porcentajes(), valores0a100(), 10));
                if (Ajustes.musica(ini) == 0) {
                    String[] f = { "48000", "44100", "32000", "22050", "11025" };
                    o.add(lista(S, "AudioFreq", "Frecuencia", f, f, 1));
                }
                String[] buf = { "512", "1024", "2048", "4096" };
                o.add(lista(S, "AudioSamples", "Buffer", buf, buf, 0));
                o.add(lista(S, "AudioChannels", "Canales", new String[] { "Mono", "Estéreo" }, new String[] { "1", "2" }, 1));
                o.add("Música y sonidos");
                o.add(si(S, "AlbwMusic", "Música como en A Link Between Worlds", true));
                o.add(si(F, "DisableLowHealthBeep", "Sin pitido de vida baja", false));
                if (Datos.pistasMsu(this) > 0) {
                    o.add("Música MSU");
                    o.add(new Op("Activar MSU", NO_SI, () -> Ajustes.musica(ini) != 0 ? 1 : 0, v -> {
                        Ajustes.setMusica(this, ini, v == 0 ? 0 : Math.max(1, Ajustes.musicaPorDefecto(this)));
                        ui.post(() -> construir(false));
                    }));
                    if (Ajustes.musica(ini) != 0) {
                        boolean opuz = "opuz".equals(Datos.formatoMsu(this));
                        o.add(new Op("Versión MSU", opuz ? new String[] { "OPUZ", "OPUZ Deluxe" } : new String[] { "MSU", "MSU Deluxe" },
                            () -> Ajustes.musica(ini) == 2 ? 1 : 0, v -> Ajustes.setMusica(this, ini, v + 1)));
                        o.add(si(S, "ResumeMSU", "Reanudar MSU", false));
                    }
                }
                break;
            case 6: // Controles (los botones se cambian dentro del juego, en su menú de Controles)
                o.add(botonesMando());
                o.add(normal("Nintendo: cada botón hace lo que dice su letra (A acción, B espada, X mapa, Y objeto). Xbox: "
                    + "los botones en el sitio del mando de Super Nintendo (el de abajo, espada). También en el menú del juego."));
                o.add(lista(F, "Rumble", "Vibración del mando", new String[] { "Apagado", "Suave", "Media", "Fuerte" }, new String[] { "0", "1", "2", "3" }, 2));
                o.add(new Accion("Restaurar teclas predeterminadas", () -> {
                    try { Ajustes.restaurarTeclas(this, ini); ini = Ajustes.abrir(this); Toast.makeText(this, "Teclas predeterminadas", Toast.LENGTH_SHORT).show(); }
                    catch (Exception e) { Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
                }));
                break;
        }
        if (s < 7) {
            List<String[]> estas = new ArrayList<>(claves);
            int sec = s;
            o.add(new Accion("Restablecer esta sección", () -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("¿Restablecer las opciones de «" + SECCIONES[sec] + "» a sus valores por defecto?")
                .setPositiveButton("Restablecer", (d, w) -> restablecer(sec, estas))
                .setNegativeButton("Cancelar", null)
                .show()));
        }
        switch (s) {
            case 7: // Créditos (orden pedido por el usuario)
                o.add("The Legend of Zelda: A Link to the Past HD Android Edition");
                o.add(normal("@Cerebrosolido"));
                o.add("Zelda3");
                o.add(normal("snesrev y colaboradores."));
                o.add("Zelda3 HD");
                o.add(normal("ghost19880 y arcadematicas."));
                o.add("The Legend of Zelda: A Link to the Past");
                o.add(normal("© 1991 Nintendo."));
                // aviso de la licencia MIT del código del mapa (obligatorio al distribuirlo)
                o.add(normal("Incluye código con licencia MIT de Dj0-ops (Zelda3-3dsport)."));
                break;
        }
        return o;
    }

    private void restablecer(int sec, List<String[]> estas) {
        try {
            Ini def = Ajustes.plantilla(this);
            for (String[] k : estas) {
                String v = def.get(k[0], k[1], null);
                if (v == null) ini.quitar(k[0], k[1]); else ini.set(k[0], k[1], v);
            }
            if (sec == 0) { // idioma: el de los datos
                if (Datos.tieneEspanol(this)) ini.set("General", "Language", "es"); else ini.quitar("General", "Language");
            } else if (sec == 5) { // música: MSU si la app trae pistas
                Ajustes.setMusica(this, ini, Ajustes.musicaPorDefecto(this));
                String r = def.get("Sound", "ResumeMSU", null);
                if (r != null) ini.set("Sound", "ResumeMSU", r);
            } else if (sec == 6) {
                Ajustes.restaurarTeclas(this, ini);
            }
            guardar();
            Ajustes.prepararIni(this);
            ini = Ajustes.abrir(this);
            construir(true);
            Toast.makeText(this, SECCIONES[sec] + ": valores por defecto", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Texto normal (no cabecera) en la lista. */
    private static CharSequence normal(String s) { return new android.text.SpannableString(s); }

    private Op idioma() {
        List<String> cod = Datos.idiomas(this);
        String[] c = cod.toArray(new String[0]);
        String[] n = new String[c.length];
        for (int i = 0; i < c.length; i++) n[i] = Ajustes.nombreIdioma(c[i]);
        return new Op("Idioma", n, () -> {
            String v = ini.get("General", "Language", "us");
            if (v.isEmpty()) v = "us";
            for (int i = 0; i < c.length; i++) if (c[i].equalsIgnoreCase(v)) return i;
            return 0;
        }, i -> {
            if (c[i].equals("us")) ini.quitar("General", "Language"); else ini.set("General", "Language", c[i]);
        });
    }

    private static String[] porcentajes() { return porcentajesDesde(0); }

    private static String[] porcentajesDesde(int desde) {
        int[] v = pasos(desde, desde == 60 ? 150 : 100, 10);
        String[] r = new String[v.length];
        for (int i = 0; i < v.length; i++) r[i] = v[i] + " %";
        return r;
    }

    private static int[] pasos(int a, int b, int p) {
        int[] r = new int[(b - a) / p + 1];
        for (int i = 0; i < r.length; i++) r[i] = a + i * p;
        return r;
    }

    private static String[] valores0a100() {
        String[] r = new String[11];
        for (int i = 0; i <= 10; i++) r[i] = String.valueOf(i * 10);
        return r;
    }

    private int dp(float v) { return Ui.dp(this, v); }

    /** Al volver de un diálogo, del selector de archivos o de otra app: otra vez sin barras. */
    @Override public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) Ui.pantallaCompleta(this);
    }
}
