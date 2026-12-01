package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.android.sistemabodegaappandroid.ui.BarcodeScannerActivity;
import com.android.sistemabodegaappandroid.ui.InformesActivity;
import com.android.sistemabodegaappandroid.ui.MasActivity;
import com.android.sistemabodegaappandroid.util.BarraInferior;
import com.android.sistemabodegaappandroid.util.Permisos;
import com.google.android.material.card.MaterialCardView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * La barra inferior compartida en las pantallas de nivel superior.
 *
 * Comprueba lo que pide el usuario: la barra está en Productos, Informes y
 * «Más» (no solo en el inicio), el destino activo queda resaltado, los cinco
 * destinos se pueden tocar y el rol sin permiso no ve el destino que le falta.
 *
 * La evaluación de permisos se inyecta con la misma semántica que
 * {@link Permisos#tiene}: la sesión real va cifrada con el keystore y en la
 * JVM no se puede abrir (por eso el resto de las pruebas leen el código como
 * texto). El mapeo destino → permiso y el ocultarlo sí son de la barra, y es
 * lo que se verifica acá.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BarraInferiorTest {

    /** Lo que ve un rol administrador. */
    private static final String ADMIN = "USUARIOS,PRODUCTOS,CATEGORIAS,PROVEEDORES,MOVIMIENTOS,INFORMES";

    /** Un rol que solo mantiene categorías: sin productos, movimientos ni informes. */
    private static final String SIN_INVENTARIO = "CATEGORIAS";

    private static final int[] DESTINOS = {
            R.id.navProductos, R.id.navMovimientos, R.id.navEscanear,
            R.id.navInformes, R.id.navMas
    };

    private static final int[] FONDOS = {R.id.fondoNavProductos, R.id.fondoNavInformes, R.id.fondoNavMas};
    private static final int[] ETIQUETAS = {R.id.txtNavProductos, R.id.txtNavInformes, R.id.txtNavMas};

    /** Actividad mínima: a la barra solo le hace falta un contexto de activity. */
    public static class ActividadDePrueba extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle estado) {
            super.onCreate(estado);
        }
    }

    private ActividadDePrueba actividad;

    @Before
    public void preparar() {
        actividad = Robolectric.buildActivity(ActividadDePrueba.class).setup().get();
    }

    @Test
    public void laBarraEstaPresenteEnProductosInformesYMas() {
        assertBarraCompleta(conectar(R.layout.activity_productos, BarraInferior.PRODUCTOS, ADMIN));
        assertBarraCompleta(conectar(R.layout.activity_informes, BarraInferior.INFORMES, ADMIN));
        assertBarraCompleta(conectar(R.layout.activity_mas, BarraInferior.MAS, ADMIN));
    }

    @Test
    public void elDestinoActivoQuedaResaltado() {
        assertActivo(R.layout.activity_productos, BarraInferior.PRODUCTOS,
                R.id.fondoNavProductos, R.id.txtNavProductos);
        assertActivo(R.layout.activity_informes, BarraInferior.INFORMES,
                R.id.fondoNavInformes, R.id.txtNavInformes);
        assertActivo(R.layout.activity_mas, BarraInferior.MAS,
                R.id.fondoNavMas, R.id.txtNavMas);
    }

    @Test
    public void losCincoItemsSonTocablesYSabenADondeVan() {
        View raiz = conectar(R.layout.activity_productos, BarraInferior.PRODUCTOS, ADMIN);
        Class<?>[] pantallas = {ProductosActivity.class, InformesActivity.class,
                BarcodeScannerActivity.class, InformesActivity.class, MasActivity.class};

        for (int i = 0; i < DESTINOS.length; i++) {
            View item = raiz.findViewById(DESTINOS[i]);
            assertTrue("el destino " + nombreDe(raiz, DESTINOS[i]) + " no es tocable",
                    item.performClick());

            if (i == 0) {
                // Es el destino en el que ya se está: no apila otra activity.
                assertNull("el destino actual no debe abrir otra pantalla",
                        Shadows.shadowOf(actividad).getNextStartedActivity());
                continue;
            }
            Intent intento = Shadows.shadowOf(actividad).getNextStartedActivity();
            assertNotNull("al tocar " + nombreDe(raiz, DESTINOS[i]) + " debe abrirse su pantalla",
                    intento);
            assertEquals(pantallas[i].getName(), intento.getComponent().getClassName());
        }
    }

    @Test
    public void elRolSinPermisoOcultaElItemCorrespondiente() {
        View raiz = conectar(R.layout.activity_mas, BarraInferior.MAS, SIN_INVENTARIO);

        assertEquals("sin PRODUCTOS no entra al catálogo",
                View.GONE, raiz.findViewById(R.id.navProductos).getVisibility());
        assertEquals("sin MOVIMIENTOS no entra al historial",
                View.GONE, raiz.findViewById(R.id.navMovimientos).getVisibility());
        assertEquals("el escáner también depende de PRODUCTOS",
                View.GONE, raiz.findViewById(R.id.navEscanear).getVisibility());
        assertEquals("sin INFORMES no entra a informes",
                View.GONE, raiz.findViewById(R.id.navInformes).getVisibility());
        assertEquals("«Más» queda siempre: también lleva al cierre de sesión",
                View.VISIBLE, raiz.findViewById(R.id.navMas).getVisibility());

        // Con los permisos del inventario, los mismos destinos vuelven a verse.
        View permitido = conectar(R.layout.activity_mas, BarraInferior.MAS, ADMIN);
        for (int id : DESTINOS) {
            assertEquals("con permiso el destino " + nombreDe(permitido, id) + " se muestra",
                    View.VISIBLE, permitido.findViewById(id).getVisibility());
        }
    }

    /** Barra completa, en el 40 % inferior (zona del pulgar) y sin ocultar nada. */
    private void assertBarraCompleta(View raiz) {
        View barra = raiz.findViewById(R.id.barraInferior);
        assertNotNull("falta la barra compartida", barra);
        for (int id : DESTINOS) {
            assertNotNull("falta el destino " + nombreDe(raiz, id), raiz.findViewById(id));
            assertEquals("el destino " + nombreDe(raiz, id) + " debe estar visible",
                    View.VISIBLE, raiz.findViewById(id).getVisibility());
        }

        medir(raiz);
        assertTrue("la barra debe quedar en la mitad de abajo de la pantalla (top="
                        + topAbsoluto(barra, raiz) + ")",
                topAbsoluto(barra, raiz) >= raiz.getHeight() * 0.6);
    }

    /** Top de una vista medido desde la raíz, que es donde se ve en pantalla. */
    private static int topAbsoluto(View vista, View raiz) {
        int top = 0;
        View actual = vista;
        while (actual != null && actual != raiz) {
            top += actual.getTop();
            actual = (View) actual.getParent();
        }
        return top;
    }

    /** En la JVM el negrita de la fuente se lee por getStyle(), no por isBold(). */
    private static boolean enNegrita(TextView texto) {
        Typeface fuente = texto.getTypeface();
        return fuente != null && (fuente.getStyle() & Typeface.BOLD) != 0;
    }

    /** El activo va con primary_container y negrita; el resto, transparente. */
    private void assertActivo(int layout, String destino, int fondoActivo, int textoActivo) {
        View raiz = conectar(layout, destino, ADMIN);
        int contenedor = ContextCompat.getColor(raiz.getContext(), R.color.primary_container);

        for (int i = 0; i < FONDOS.length; i++) {
            MaterialCardView fondo = raiz.findViewById(FONDOS[i]);
            boolean activo = FONDOS[i] == fondoActivo;
            assertEquals("fondo de " + nombreDe(raiz, FONDOS[i]),
                    activo ? contenedor : Color.TRANSPARENT,
                    fondo.getCardBackgroundColor().getDefaultColor());

            TextView etiqueta = raiz.findViewById(ETIQUETAS[i]);
            assertEquals("etiqueta de " + nombreDe(raiz, ETIQUETAS[i])
                            + " (style=" + etiqueta.getTypeface().getStyle() + ")",
                    activo, enNegrita(etiqueta));
        }
        TextView activa = raiz.findViewById(textoActivo);
        assertTrue("la etiqueta activa (" + nombreDe(raiz, textoActivo)
                        + ", style=" + activa.getTypeface().getStyle() + ") va en negrita",
                enNegrita(activa));

        // Los cinco textos siguen en el color de su sección, a plena saturación.
        assertEquals(raiz.getContext().getColor(R.color.seccion_productos),
                ((TextView) raiz.findViewById(R.id.txtNavProductos)).getCurrentTextColor());
        assertEquals(raiz.getContext().getColor(R.color.seccion_movimientos),
                ((TextView) raiz.findViewById(R.id.txtNavMovimientos)).getCurrentTextColor());
        assertEquals(raiz.getContext().getColor(R.color.text_secondary),
                ((TextView) raiz.findViewById(R.id.txtNavEscanear)).getCurrentTextColor());
        assertEquals(raiz.getContext().getColor(R.color.seccion_informes),
                ((TextView) raiz.findViewById(R.id.txtNavInformes)).getCurrentTextColor());
        assertEquals(raiz.getContext().getColor(R.color.seccion_mas),
                ((TextView) raiz.findViewById(R.id.txtNavMas)).getCurrentTextColor());
    }

    /**
     * Por defecto la barra evalúa los permisos con la sesión de MainActivity;
     * como esa sesión no se puede abrir en la JVM, el código lo dice explícito.
     */
    @Test
    public void porDefectoLosPermisosLosEvaluaLaSesionDeMainActivity() throws Exception {
        String codigo = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/android/sistemabodegaappandroid/util/BarraInferior.java")),
                StandardCharsets.UTF_8);

        assertTrue("la barra debe reusar la evaluación de permisos de MainActivity",
                codigo.contains("MainActivity::mostrarSegunPermiso"));
        assertTrue("MainActivity sigue evaluando contra la sesión cifrada",
                new String(Files.readAllBytes(Paths.get(
                        "src/main/java/com/android/sistemabodegaappandroid/MainActivity.java")),
                        StandardCharsets.UTF_8).contains("tienePermiso"));
    }

    private View conectar(int layout, String destino, String permisosDelRol) {
        View raiz = inflar(layout);
        BarraInferior.conectar(actividad, raiz, destino, permisosDe(permisosDelRol));
        return raiz;
    }

    /** Misma semántica que la sesión real, sin el keystore de por medio. */
    private static BarraInferior.AplicadorDePermisos permisosDe(String permisosDelRol) {
        return (item, permiso) -> item.setVisibility(
                Permisos.tiene(permisosDelRol, permiso) ? View.VISIBLE : View.GONE);
    }

    private static View inflar(int layout) {
        Context tema = new android.view.ContextThemeWrapper(
                RuntimeEnvironment.getApplication(), R.style.Theme_SistemaBodegaAppAndroid);
        return LayoutInflater.from(tema).inflate(layout, null, false);
    }

    /** Mide y ubica como una pantalla de 390x844 dp @2x, igual que las capturas. */
    private static void medir(View raiz) {
        int ancho = 780;
        int alto = 1688;
        raiz.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, ancho, alto);
    }

    private static String nombreDe(View raiz, int id) {
        return raiz.getResources().getResourceEntryName(id);
    }
}
