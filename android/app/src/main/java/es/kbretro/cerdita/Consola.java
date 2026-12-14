package es.kbretro.cerdita;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.InputDevice;
import android.view.Window;
import android.view.WindowManager;

import java.util.Locale;

/**
 * Qué aparato es: consola portátil con mando integrado (AYN Odin, Anbernic, Retroid…) o móvil, qué chip
 * gráfico lleva (Adreno de Snapdragon o Mali de MediaTek/Exynos/Tensor) y cómo es su pantalla.
 */
final class Consola {
    private Consola() {}

    static final int ADRENO = 0, MALI = 1, OTRA_GPU = 2;

    private static String fab() { return (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT); }

    /** Fabricantes de consolas Android con mando integrado. */
    static boolean esPortatil() {
        String f = fab(), m = Build.MODEL.toLowerCase(Locale.ROOT);
        return f.contains("ayn") || f.contains("anbernic") || f.contains("retroid") || f.contains("ayaneo")
            || f.contains("powkiddy") || f.contains("gpd") || f.contains("abernic") || f.contains("miyoo")
            || m.contains("odin") || m.startsWith("rg") || m.contains("pocket") || m.contains("thor");
    }

    /** Hay un mando conectado o integrado. */
    static boolean hayMando() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            int s = d.getSources();
            if ((s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) return true;
        }
        return false;
    }

    static int gpu() {
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31) soc = (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL).toLowerCase(Locale.ROOT);
        String hw = (soc + " " + Build.HARDWARE + " " + Build.BOARD).toLowerCase(Locale.ROOT);
        if (hw.contains("qualcomm") || hw.contains("qcom") || hw.contains("sm8") || hw.contains("sm7")
                || hw.contains("sm6") || hw.contains("kalama") || hw.contains("taro") || hw.contains("lahaina")
                || hw.contains("pineapple") || hw.contains("msm")) return ADRENO;
        if (hw.contains("mediatek") || hw.contains("mt6") || hw.contains("mt8") || hw.contains("exynos")
                || hw.contains("samsung") || hw.contains("google") || hw.contains("tensor") || hw.contains("unisoc")
                || hw.contains("rockchip") || hw.contains("rk3") || hw.contains("allwinner")) return MALI;
        return OTRA_GPU;
    }

    /** Gráfica MediaTek o inferior (no Adreno): en el estilo «HD» va sin agua mejorada (a 60 FPS con mucha
     *  agua la RG477M bajaba a ~50: el agua sola tardaba ~14 ms de los 16,7). */
    static boolean aguaLigera() { return gpu() != ADRENO; }

    static String nombreGpu() {
        switch (gpu()) {
            case ADRENO: return "Snapdragon · Adreno";
            case MALI: return "Mali";
            default: return "GPU " + Build.HARDWARE;
        }
    }

    static String nombre() {
        String m = Build.MODEL;
        String f = Build.MANUFACTURER;
        if (m.toLowerCase(Locale.ROOT).startsWith(f.toLowerCase(Locale.ROOT))) return m;
        return f.substring(0, 1).toUpperCase(Locale.ROOT) + f.substring(1) + " " + m;
    }

    /** Ancho / alto de la pantalla en horizontal (4:3 = 1,33; 16:9 = 1,78). */
    static float proporcion(Context c) {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(dm);
        float a = Math.max(dm.widthPixels, dm.heightPixels), b = Math.max(1, Math.min(dm.widthPixels, dm.heightPixels));
        return a / b;
    }

    /** Formato de imagen (Ajustes.FORMATOS) que llena la pantalla sin estirar. */
    static int formatoPantalla(Context c) {
        float r = proporcion(c);
        if (r < 1.22f) return Ajustes.SIN_BANDAS;      // 1:1 (RG Rotate, RG Cube…): la imagen original 8:7, la más cuadrada
        if (r < 1.42f) return 0;      // 4:3 (RG477M, RG405M, Retroid Pocket Mini…)
        if (r < 1.56f) return 1;      // 3:2
        if (r < 1.70f) return 2;      // 16:10
        if (r < 1.90f) return 3;      // 16:9 (Odin 2 Portal…)
        return 4;                     // 18:9 o más (móviles)
    }

    /** Los hercios más altos que admite la pantalla. */
    static float hz(Context c) {
        Display d = ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
        float r = d.getRefreshRate();
        if (Build.VERSION.SDK_INT >= 23)
            for (Display.Mode m : d.getSupportedModes()) r = Math.max(r, m.getRefreshRate());
        return r;
    }

    /**
     * Frecuencia de la pantalla al jugar. Sin «Fluidez por encima de 60 Hz» (ni la página negra/blanca, que pide
     * 100 Hz o más) el juego va a 60 imágenes por segundo: se pide un modo de 60 Hz a la misma resolución, para que
     * el VSync marque el paso. A 120 Hz el juego se pasaba esperando con SDL_Delay entre refrescos y daba tirones
     * (en la RG477M iba a unos 43 FPS). Con la fluidez, el modo con más hercios (120 Hz en la Odin 2 Portal).
     */
    static void frecuenciaJuego(Activity a, boolean alta) {
        if (Build.VERSION.SDK_INT < 23) return;
        Window w = a.getWindow();
        Display d = a.getWindowManager().getDefaultDisplay();
        Display.Mode actual = d.getMode(), mejor = null;
        for (Display.Mode m : d.getSupportedModes()) {
            if (m.getPhysicalWidth() != actual.getPhysicalWidth() || m.getPhysicalHeight() != actual.getPhysicalHeight()) continue;
            if (alta) {
                if (mejor == null || m.getRefreshRate() > mejor.getRefreshRate() + 0.5f) mejor = m;
            } else if (m.getRefreshRate() > 59f && m.getRefreshRate() < 61f) {
                mejor = m;
            }
        }
        WindowManager.LayoutParams lp = w.getAttributes();
        if (mejor != null) lp.preferredDisplayModeId = mejor.getModeId();
        if (!alta) lp.preferredRefreshRate = 60f;
        w.setAttributes(lp);
    }

    static String resumen(Context c) {
        StringBuilder s = new StringBuilder(nombre());
        s.append(" · ").append(nombreGpu());
        s.append(" · ").append(Ajustes.FORMATOS[formatoPantalla(c)]);
        s.append(" · ").append(Math.round(hz(c))).append(" Hz");
        if (esPortatil() || hayMando()) s.append(" · mando");
        return s.toString();
    }
}
