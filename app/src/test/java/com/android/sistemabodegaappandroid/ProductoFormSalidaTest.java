package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Salida al pulgar de las dos pantallas de tarea.
 *
 * Alta de producto: Cancelar (52dp) pegado a Guardar (56dp) en el pie fijo.
 * Alta de proveedor: Volver y Guardar viven en un pie fijo, visibles sin
 * desplazar el formulario. Cancelar y Volver cierran la pantalla, igual que la
 * flecha de la barra.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w390dp-h844dp-xhdpi")
public class ProductoFormSalidaTest {

    private static final int ANCHO = 780;
    private static final int ALTO = 1688;

    /** Cancelar cierra el alta de producto. */
    @Test
    public void cancelarCierraElFormularioDeProducto() {
        PantallaDePrueba pantalla = Robolectric.buildActivity(PantallaDePrueba.class)
                .setup().get();
        pantalla.setContentView(R.layout.activity_producto_form);

        View cancelar = pantalla.findViewById(R.id.btnCancelarProducto);
        assertNotNull("falta el botón Cancelar del pie", cancelar);
        assertEquals("52dp de alto", 52 * 2, cancelar.getLayoutParams().height);

        ProductoFormActivity.conectarCancelar(pantalla);

        assertTrue("Cancelar debe ser tocable", cancelar.performClick());
        assertTrue("Cancelar debe cerrar la pantalla", pantalla.isFinishing());
    }

    /** Cancelar y Guardar comparten fila en el pie fijo del producto. */
    @Test
    public void cancelarYGuardarCompartenElPieDelProducto() {
        View raiz = medir(R.layout.activity_producto_form);

        View cancelar = raiz.findViewById(R.id.btnCancelarProducto);
        View guardar = raiz.findViewById(R.id.btnGuardarProducto);
        assertNotNull(cancelar);
        assertNotNull(guardar);
        assertTrue("los dos botones del pie son hermanos",
                cancelar.getParent() == guardar.getParent());
        assertTrue("el pie no debe desplazarse con el formulario",
                !(cancelar.getParent() instanceof NestedScrollView));

        LinearLayout.LayoutParams pc =
                (LinearLayout.LayoutParams) cancelar.getLayoutParams();
        LinearLayout.LayoutParams pg = (LinearLayout.LayoutParams) guardar.getLayoutParams();
        assertEquals("Cancelar pesa 1", 1f, pc.weight, 0f);
        assertEquals("Guardar pesa 2", 2f, pg.weight, 0f);
        assertEquals("aire de 8dp entre los dos", 8 * 2, pc.getMarginEnd());
        assertEquals("Guardar mantiene 56dp", 56 * 2, pg.height);

        // Ambos caben en la pantalla sin desplazarse.
        assertTrue(yAbsoluto(guardar) + guardar.getHeight() <= ALTO);
    }

    /** El pie de proveedor se ve completo sin desplazar el formulario. */
    @Test
    public void elPieDelProveedorEsVisibleSinDesplazarse() {
        View raiz = medir(R.layout.activity_proveedor_form);

        View pie = raiz.findViewById(R.id.pieAccionesProveedor);
        View guardar = raiz.findViewById(R.id.btnGuardarProveedor);
        View volver = raiz.findViewById(R.id.btnVolver);
        View scroll = raiz.findViewById(R.id.scrollProveedorForm);

        assertNotNull("falta el pie fijo del proveedor", pie);
        assertNotNull(guardar);
        assertNotNull(volver);
        assertNotNull(scroll);

        assertFalse("Guardar ya no debe vivir dentro del scroll",
                guardar.getParent() instanceof NestedScrollView);
        assertEquals("Volver mide 52dp", 52 * 2, volver.getLayoutParams().height);
        assertEquals("Guardar mide 56dp", 56 * 2, guardar.getLayoutParams().height);

        int abajoPie = yAbsoluto(pie) + pie.getHeight();
        assertEquals("el pie llega al borde inferior", ALTO, abajoPie, 1);
        int abajoGuardar = yAbsoluto(guardar) + guardar.getHeight();
        assertTrue("Guardar se ve sin desplazarse", abajoGuardar <= ALTO);
        assertTrue("el scroll termina donde empieza el pie",
                yAbsoluto(scroll) + scroll.getHeight() <= yAbsoluto(pie) + 1);
    }

    /** Una sola copia de Guardar: el pie no duplica el botón del scroll. */
    @Test
    public void elPieDelProveedorTieneUnaSolaCopiaDeGuardar() {
        View raiz = medir(R.layout.activity_proveedor_form);
        assertEquals("Guardar proveedor debe existir una sola vez", 1,
                contarPorId(raiz, R.id.btnGuardarProveedor));
        assertEquals("Volver debe existir una sola vez", 1,
                contarPorId(raiz, R.id.btnVolver));
    }

    /** Volver cierra el alta de proveedor. */
    @Test
    public void volverCierraElFormularioDeProveedor() {
        PantallaDePrueba pantalla = Robolectric.buildActivity(PantallaDePrueba.class)
                .setup().get();
        pantalla.setContentView(R.layout.activity_proveedor_form);

        View volver = pantalla.findViewById(R.id.btnVolver);
        assertNotNull("falta el botón Volver del pie", volver);

        ProveedorFormActivity.conectarVolver(pantalla);

        assertTrue("Volver debe ser tocable", volver.performClick());
        assertTrue("Volver debe cerrar la pantalla", pantalla.isFinishing());
    }

    /** Infla, mide y coloca el layout real a tamaño de pantalla. */
    private View medir(int layout) {
        View raiz = Robolectric.buildActivity(PantallaDePrueba.class).setup().get()
                .getLayoutInflater().inflate(layout, null, false);
        raiz.measure(View.MeasureSpec.makeMeasureSpec(ANCHO, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(ALTO, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, ANCHO, ALTO);
        return raiz;
    }

    /** Cuenta cuántas vistas del árbol llevan ese id (detecta duplicados). */
    private static int contarPorId(View raiz, int id) {
        if (raiz == null) {
            return 0;
        }
        int total = raiz.getId() == id ? 1 : 0;
        if (raiz instanceof android.view.ViewGroup) {
            android.view.ViewGroup grupo = (android.view.ViewGroup) raiz;
            for (int i = 0; i < grupo.getChildCount(); i++) {
                total += contarPorId(grupo.getChildAt(i), id);
            }
        }
        return total;
    }

    /** Posición vertical acumulada hasta la raíz, sin depender de la ventana. */
    private static int yAbsoluto(View vista) {
        int y = 0;
        View actual = vista;
        while (actual != null) {
            y += actual.getTop();
            actual = actual.getParent() instanceof View ? (View) actual.getParent() : null;
        }
        return y;
    }

    /** Anfitrión mínimo: solo aporta una Activity con tema Material 3. */
    public static class PantallaDePrueba extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle estado) {
            super.onCreate(estado);
        }
    }
}
