package es.kbretro.cerdita;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

/**
 * «Gráficos» del lanzador, con el aspecto de Opciones (fondo, marco azul y oro, ayuda de botones abajo):
 * tres estilos, Clásico, HD y HD+, cada uno con su descripción. Al elegir uno se aplica al momento
 * (Ajustes.estilo cambia solo esas opciones del zelda3.ini).
 */
public class Graficos extends Marco {
    private static final String[] MEJORAS_HD = {
        "Mundo continuo", "HUD de GBA", "Iluminación dinámica", "Modo 7 mejorado",
        "Trifuerza y cristales en 3D", "Efecto de calor y llamas", "Rayos de sol por las ventanas",
        "Brillo de los objetos recibidos", "Lluvia y relámpagos mejorados", "Niebla mejorada",
        "Agua y cascadas realistas", "Distinguir remolinos de Zoras", "Desenfoque tras menús y diálogos",
        "Sombras de personajes y enemigos", "Habitación bajo los pozos", "A 60 FPS",
    };
    private static final String[] MEJORAS_HD_MAS = {
        "Todo lo de HD", "Fluidez por encima de 60 Hz: hasta 120 FPS en pantallas de 120 Hz",
    };
    private static final String[] CLASICO = {
        "Paso de zona clásico (con transiciones rápidas)", "HUD clásico", "Sin efectos gráficos mejorados",
        "Se mantienen las mejoras de calidad de vida",
    };

    private int actual = -1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        montar("Gráficos", "✥ Elegir    Ⓐ Activar    Ⓑ Volver");
    }

    @Override protected void onResume() {
        super.onResume();
        try {
            Ajustes.prepararIni(this);
            actual = Ajustes.estilo(Ajustes.abrir(this));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo leer zelda3.ini: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        construir(actual < 0 ? Ajustes.HD : actual);
    }

    private View estilo(int modo, String titulo, String texto, String[] puntos) {
        return tarjeta(actual == modo ? "◉" : "○", actual == modo, titulo, texto, puntos, () -> elegir(modo));
    }

    private void construir(int enfocar) {
        lista.removeAllViews();
        if (actual < 0) lista.addView(nota("Ahora tienes ajustes personalizados (cambiados a mano en Opciones o en el "
            + "menú del juego). Elige un estilo para volver a él."));
        View clasico = estilo(Ajustes.CLASICO, "Clásico", "Para dispositivos de gama baja. Su aspecto original con ligeros retoques de calidad de vida:", CLASICO);
        boolean ligera = Consola.aguaLigera();
        View hd = estilo(Ajustes.HD, "HD", "Para dispositivos de gama media o MediaTek. Lo mejor de Zelda3 HD:", ligera ? sinAgua(MEJORAS_HD) : MEJORAS_HD);
        View hdMas = estilo(Ajustes.HD_MAS, "HD+", "Para dispositivos de gama alta, Snapdragon 8 Gen 2 o superior:", ligera ? conAgua(MEJORAS_HD_MAS) : MEJORAS_HD_MAS);
        lista.addView(clasico);
        lista.addView(hd);
        lista.addView(hdMas);
        lista.addView(nota("Cada opción se puede cambiar luego por separado en Opciones o en el menú del juego."));
        enfocar(enfocar == Ajustes.CLASICO ? clasico : enfocar == Ajustes.HD ? hd : hdMas);
    }

    private static final String AGUA = "Agua y cascadas realistas";

    /** «HD» en una gráfica MediaTek o inferior: sin el agua mejorada (Ajustes.estilo). */
    private static String[] sinAgua(String[] l) {
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        for (String s : l) if (!s.equals(AGUA)) r.add(s);
        r.add(r.size() - 1, "Sin agua mejorada en esta gráfica (MediaTek o inferior)");
        return r.toArray(new String[0]);
    }

    /** «HD+» en esa gráfica: lo de HD y además el agua mejorada. */
    private static String[] conAgua(String[] l) {
        String[] r = java.util.Arrays.copyOf(l, l.length + 1);
        r[l.length] = AGUA;
        return r;
    }

    private void elegir(int modo) {
        try {
            Ini ini = Ajustes.abrir(this);
            Ajustes.estilo(ini, modo);
            ini.guardar();
            actual = modo;
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        construir(modo);
    }

}
