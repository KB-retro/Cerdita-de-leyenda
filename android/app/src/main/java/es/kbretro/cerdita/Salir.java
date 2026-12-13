package es.kbretro.cerdita;

import android.os.Bundle;
import android.view.View;

/** «Salir» del lanzador, con el aspecto de Gráficos: salir de Zelda HD o volver. */
public class Salir extends Marco {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        montar("Salir", "✥ Elegir    Ⓐ Activar    Ⓑ Volver", true);
        salir.setVisibility(View.GONE);   // aquí «✕ Salir» del pie se confundiría con la tarjeta
        lista.addView(nota("¿Salir de Zelda HD?"));
        View si = tarjeta("✕", false, "Salir", "Cierra Zelda HD.", null, () -> {
            setResult(RESULT_OK);
            finish();
        });
        View no = tarjeta("◀", false, "Volver", "Vuelve al menú principal.", null, this::finish);
        lista.addView(si);
        lista.addView(no);
        si.requestFocus();
    }
}
