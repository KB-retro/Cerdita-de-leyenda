package es.kbretro.cerdita;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

/**
 * «Gráficos» del lanzador, con el aspecto de Opciones (fondo, marco azul y oro, ayuda de botones abajo):
 * dos estilos, Clásico y HD, cada uno con su descripción. Al elegir uno se aplica al momento
 * (Ajustes.estilo cambia solo esas opciones del zelda3.ini).
 */
public class Graficos extends Marco {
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
        construir(actual == 0 ? 0 : 1);
    }

    private void construir(int enfocar) {
        lista.removeAllViews();
        if (actual < 0) lista.addView(nota("Ahora tienes ajustes personalizados (cambiados a mano en Opciones o en el "
            + "menú del juego). Elige un estilo para volver a él."));
        View clasico = tarjeta(actual == 0 ? "◉" : "○", actual == 0, "Clásico", "Su aspecto original con ligeros retoques de calidad de vida.", CLASICO, () -> elegir(0));
        View hd = tarjeta(actual == 1 ? "◉" : "○", actual == 1, "HD", "Lo mejor de Zelda3 HD. Lleva estas mejoras:", MEJORAS_HD, () -> elegir(1));
        lista.addView(clasico);
        lista.addView(hd);
        lista.addView(nota("Cada opción se puede cambiar luego por separado en Opciones o en el menú del juego."));
        (enfocar == 0 ? clasico : hd).requestFocus();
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

}
