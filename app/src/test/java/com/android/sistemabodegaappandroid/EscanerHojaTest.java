package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Hoja del producto escaneado: las cuatro acciones miden 48 dp y existe una
 * salida explícita que no registra nada.
 *
 * Antes las tres acciones quedaban en 40 dp (80 px medidos) y no había ningún
 * control para cerrar la hoja y volver a la cámara.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xhdpi")
public class EscanerHojaTest {

    private View inflarHoja() {
        Context ctx = new ContextThemeWrapper(RuntimeEnvironment.getApplication(),
                R.style.Theme_SistemaBodegaAppAndroid);
        return LayoutInflater.from(ctx).inflate(R.layout.dialog_producto_escaneado, null, false);
    }

    @Test
    public void lasCuatroAccionesMiden48DpYHaySalidaExplicita() {
        View hoja = inflarHoja();

        hoja.measure(
                View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        hoja.layout(0, 0, hoja.getMeasuredWidth(), hoja.getMeasuredHeight());

        int[] ids = {R.id.btnEscaneadoEntrada, R.id.btnEscaneadoSalida,
                R.id.btnEscaneadoVerDetalle, R.id.btnEscaneadoCerrar};
        String[] nombres = {"entrada", "salida", "ver detalle", "seguir escaneando"};

        for (int i = 0; i < ids.length; i++) {
            View boton = hoja.findViewById(ids[i]);
            assertNotNull("falta la acción de " + nombres[i], boton);
            assertEquals("la acción de " + nombres[i] + " debe medir 48 dp (96 px a xhdpi)",
                    96, boton.getHeight());
        }

        TextView cerrar = hoja.findViewById(R.id.btnEscaneadoCerrar);
        assertFalse("la salida explícita necesita texto visible",
                cerrar.getText().toString().trim().isEmpty());
    }
}
