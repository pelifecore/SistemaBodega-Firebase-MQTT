package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Botón de baja lógica del formulario de producto en edición (RF-08).
 *
 * El botón ya no se cuelga del pie fijo: ahí competía con Cancelar (peso 1) y
 * Guardar (peso 2) y, al medirse a MATCH_PARENT dentro de la fila horizontal,
 * los dejaba a los dos en cero. Ahora vive al final de la sección de
 * movimientos, mide 48dp y se lee en stock_critico (6.86:1 sobre blanco) en
 * vez del ámbar accent (1.58:1).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w390dp-h844dp-xhdpi")
public class ProductoFormEdicionTest {

    private static final int ANCHO = 780;
    private static final int ALTO = 1688;

    /** El botón de baja se monta en movimientos, mide 48dp y no rompe el pie. */
    @Test
    public void elBotonDeBajaViveEnMovimientosYNoRobaElPie() {
        PantallaProducto pantalla = montarPantalla();
        View raiz = pantalla.findViewById(R.id.rootProductoForm);
        View movimientos = raiz.findViewById(R.id.layoutMovimientos);
        assertNotNull("falta la sección de movimientos", movimientos);

        MaterialButton btn = pantalla.crearBotonDeshabilitarProducto();
        assertNotNull("el método debe devolver el botón montado", btn);

        medir(raiz);

        assertEquals("el id se conserva", R.id.btnDeshabilitarProducto, btn.getId());
        assertEquals("48dp de alto", 96, btn.getHeight());
        assertEquals("el botón cuelga de layoutMovimientos", movimientos, btn.getParent());

        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) btn.getLayoutParams();
        assertEquals("ocupa el ancho de la sección",
                ViewGroup.LayoutParams.MATCH_PARENT, params.width);
        assertEquals("16dp de aire arriba", 32, params.topMargin);

        // El pie recupera su ancho: Cancelar y Guardar vuelven a medir.
        View guardar = raiz.findViewById(R.id.btnGuardarProducto);
        View cancelar = raiz.findViewById(R.id.btnCancelarProducto);
        assertTrue("Guardar debe medir al menos 300 px, mide " + guardar.getWidth(),
                guardar.getWidth() >= 300);
        assertTrue("Cancelar debe medir al menos 200 px, mide " + cancelar.getWidth(),
                cancelar.getWidth() >= 200);
        assertEquals("el pie conserva solo sus dos botones", 2,
                ((ViewGroup) guardar.getParent()).getChildCount());
    }

    /** El texto del botón se lee sobre blanco: contraste WCAG AA o mejor. */
    @Test
    public void elTextoDelBotonDeBajaSuperaElContrasteMinimo() {
        PantallaProducto pantalla = montarPantalla();
        MaterialButton btn = pantalla.crearBotonDeshabilitarProducto();
        assertNotNull(btn);
        medir(pantalla.findViewById(R.id.rootProductoForm));

        double contraste = contrasteConBlanco(btn.getCurrentTextColor());
        assertTrue("el texto debe superar 4.5:1, mide " + contraste,
                contraste >= 4.5);
    }

    /** Infla el formulario en una pantalla que no toca base ni sesión. */
    private PantallaProducto montarPantalla() {
        // Solo create(): onCreate monta el layout; sin start() no se toca el
        // FragmentManager, que la Activity real inicializa en su onCreate.
        PantallaProducto pantalla = Robolectric.buildActivity(PantallaProducto.class)
                .create().get();
        // En edición la sección de movimientos está visible.
        View movimientos = pantalla.findViewById(R.id.layoutMovimientos);
        assertNotNull(movimientos);
        movimientos.setVisibility(View.VISIBLE);
        return pantalla;
    }

    /** Mide y coloca la raíz al tamaño de la pantalla de referencia. */
    private static void medir(View raiz) {
        raiz.measure(View.MeasureSpec.makeMeasureSpec(ANCHO, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(ALTO, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, ANCHO, ALTO);
    }

    /**
     * Contraste WCAG 2.x de un color opaco contra blanco.
     * Luminancia relativa: canales linealizados, luego 0.2126 R + 0.7152 G +
     * 0.0722 B; el contraste es (L1 + 0.05) / (L2 + 0.05).
     */
    private static double contrasteConBlanco(int color) {
        double luminancia = luminanciaRelativa(color);
        double blanco = 1.0;
        return (blanco + 0.05) / (luminancia + 0.05);
    }

    private static double luminanciaRelativa(int color) {
        double r = canalLineal((color >> 16) & 0xFF);
        double g = canalLineal((color >> 8) & 0xFF);
        double b = canalLineal(color & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double canalLineal(int componente) {
        double c = componente / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /**
     * Anfitrión mínimo: monta el layout real con el tema de la app, pero sin
     * pasar por onCreate de la Activity (la base y la sesión cifrada con
     * keystore no existen en la JVM).
     */
    public static class PantallaProducto extends ProductoFormActivity {
        @Override
        protected void onCreate(Bundle estado) {
            setContentView(R.layout.activity_producto_form);
        }
    }
}
