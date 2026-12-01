package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.ui.adapter.ProductoAdapter;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;

/**
 * Semáforo de stock del listado de productos (RF-04), medido por contraste.
 *
 * El estado ámbar era el único ilegible: la píldora se rellenaba con accent
 * #F6C90E y heredaba el texto blanco de item_producto.xml, 1.58:1. Justo el
 * estado que el operario necesita leer para reponer. Acá se fija que el texto
 * de la píldora cambia con el relleno y que cada estado supera WCAG AA (4.5:1).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w390dp-h844dp-xhdpi")
public class ProductoStockSemaforoTest {

    private static final int AMBAR = 0xFFF6C90E;
    private static final int TINTA = 0xFF22282A;
    private static final int BLANCO = 0xFFFFFFFF;
    private static final int ROJO = 0xFFB01E28;
    private static final int VERDE = 0xFF136B39;

    @Test
    public void stockBajoPintaTextoDeTintaSobreAmbarLegible() {
        View fila = bindear(producto(3, 5));

        TextView pildora = fila.findViewById(R.id.tvStockProducto);
        assertEquals("el relleno ámbar se mantiene", AMBAR, fondo(pildora));
        assertEquals("sobre ámbar el texto debe ser tinta", TINTA, pildora.getCurrentTextColor());
        assertContraste(pildora, "stock bajo");

        // La etiqueta complementaria vive sobre el blanco de la tarjeta: tinta,
        // no accent (que sobre blanco mide 1.58:1).
        TextView etiqueta = fila.findViewById(R.id.tvStockBajo);
        assertEquals(View.VISIBLE, etiqueta.getVisibility());
        assertEquals(TINTA, etiqueta.getCurrentTextColor());
        assertEquals("la etiqueta conserva 12sp", sp(12f), etiqueta.getTextSize(), 0.5f);
        assertTrue("la etiqueta conserva negrita",
                (etiqueta.getTypeface().getStyle() & android.graphics.Typeface.BOLD) != 0);
    }

    @Test
    public void sinStockPintaTextoBlancoSobreRojoLegible() {
        View fila = bindear(producto(0, 5));

        TextView pildora = fila.findViewById(R.id.tvStockProducto);
        assertEquals(ROJO, fondo(pildora));
        assertEquals(BLANCO, pildora.getCurrentTextColor());
        assertContraste(pildora, "sin stock");
    }

    @Test
    public void stockSobreElMinimoPintaTextoBlancoSobreVerdeLegible() {
        View fila = bindear(producto(20, 5));

        TextView pildora = fila.findViewById(R.id.tvStockProducto);
        assertEquals(VERDE, fondo(pildora));
        assertEquals(BLANCO, pildora.getCurrentTextColor());
        assertContraste(pildora, "stock disponible");
    }

    /** Color efectivo del relleno de la píldora (backgroundTint del adaptador). */
    private int fondo(TextView pildora) {
        ColorStateList tint = pildora.getBackgroundTintList();
        assertTrue("la píldora debe tener relleno por backgroundTint", tint != null);
        return tint.getDefaultColor();
    }

    /** Contrasta el texto con el relleno y exige el mínimo AA de texto normal. */
    private void assertContraste(TextView pildora, String estado) {
        double razon = contraste(pildora.getCurrentTextColor(), fondo(pildora));
        assertTrue(String.format("contraste insuficiente en %s: %.2f:1", estado, razon),
                razon >= 4.5);
    }

    private static double contraste(int uno, int otro) {
        double a = luminancia(uno);
        double b = luminancia(otro);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminancia(int color) {
        return 0.2126 * canal(Color.red(color))
                + 0.7152 * canal(Color.green(color))
                + 0.0722 * canal(Color.blue(color));
    }

    private static double canal(int componente) {
        double s = componente / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    private static Producto producto(int stock, int minimo) {
        return new Producto(1, "SKU-001", "Arroz", "Bolsa 1 kg", 800.0, 1200.0,
                stock, minimo, 1, 1, 1, "Alimentos", "Proveedor SpA");
    }

    private float sp(float valor) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, valor,
                contexto().getResources().getDisplayMetrics());
    }

    private Context contexto() {
        return new ContextThemeWrapper(RuntimeEnvironment.getApplication(),
                R.style.Theme_SistemaBodegaAppAndroid);
    }

    /** Infla la fila con el adaptador real y la dispone dentro de un RecyclerView. */
    private View bindear(Producto producto) {
        ProductoAdapter adapter = new ProductoAdapter(null);
        Context ctx = contexto();
        RecyclerView lista = new RecyclerView(ctx);
        lista.setLayoutManager(new LinearLayoutManager(ctx));
        lista.setAdapter(adapter);
        adapter.submitList(Collections.singletonList(producto));

        // El diff de ListAdapter corre en un hilo aparte y publica el resultado
        // en el main looper: se drena hasta que la lista esté disponible.
        long limite = System.currentTimeMillis() + 3000;
        while (adapter.getItemCount() == 0 && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle();
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        assertEquals("el adaptador no publicó la lista a tiempo", 1, adapter.getItemCount());

        int ancho = Math.round(dp(390f));
        int alto = Math.round(dp(844f));
        lista.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY));
        lista.layout(0, 0, ancho, alto);

        View fila = lista.getChildAt(0);
        assertTrue("el RecyclerView no bindeó la fila", fila != null);
        return fila;
    }

    private float dp(float valor) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor,
                contexto().getResources().getDisplayMetrics());
    }
}
