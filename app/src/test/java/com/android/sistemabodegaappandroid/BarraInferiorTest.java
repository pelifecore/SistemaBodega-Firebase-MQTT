package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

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
import java.util.ArrayList;
import java.util.List;

/**
 * La barra inferior única en las cuatro pantallas de nivel superior.
 *
 * Fija las decisiones que rechazó QA: cinco destinos en orden fijo con Inicio
 * primero y el escáner al centro; exactamente un destino activo por pantalla;
 * un solo lenguaje de color (activo primary/white, inactivo text_secondary);
 * un destino sin permiso deshabilitado en su hueco, nunca oculto; y una pila
 * controlada (CLEAR_TOP + SINGLE_TOP) en vez de activities apiladas.
 *
 * La evaluación de permisos se inyecta con la misma semántica que la sesión
 * real: las preferencias van cifradas con el keystore y en la JVM no se pueden
 * abrir. El mapeo destino → permiso y el cómo se aplica sí son de la barra, y
 * es lo que se verifica acá.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BarraInferiorTest {

    /** Lo que ve un rol administrador. */
    private static final String ADMIN = "USUARIOS,PRODUCTOS,CATEGORIAS,PROVEEDORES,MOVIMIENTOS,INFORMES";

    /** Un rol que solo mantiene categorías: sin productos, movimientos ni informes. */
    private static final String SIN_INVENTARIO = "CATEGORIAS";

    /** Orden fijo de los cinco huecos de la barra. */
    private static final int[] DESTINOS = {
            R.id.navInicio, R.id.navProductos, R.id.navEscanear,
            R.id.navInformes, R.id.navMas
    };

    private static final int[] FONDOS = {
            R.id.fondoNavInicio, R.id.fondoNavProductos, R.id.fondoNavInformes, R.id.fondoNavMas
    };
    private static final int[] ICONOS = {
            R.id.iconoNavInicio, R.id.iconoNavProductos, R.id.iconoNavInformes, R.id.iconoNavMas
    };
    private static final int[] ETIQUETAS = {
            R.id.txtNavInicio, R.id.txtNavProductos, R.id.txtNavInformes, R.id.txtNavMas
    };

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
    public void laBarraEstaPresenteEnLasCuatroPantallas() {
        assertBarraCompleta(conectar(R.layout.activity_main, BarraInferior.INICIO, ADMIN));
        assertBarraCompleta(conectar(R.layout.activity_productos, BarraInferior.PRODUCTOS, ADMIN));
        assertBarraCompleta(conectar(R.layout.activity_informes, BarraInferior.INFORMES, ADMIN));
        assertBarraCompleta(conectar(R.layout.activity_mas, BarraInferior.MAS, ADMIN));
    }

    /** Cinco huecos, en orden fijo: Inicio, Productos, Escanear, Informes, Más. */
    @Test
    public void losCincoDestinosVanEnOrdenFijoConInicioPrimero() {
        View raiz = conectar(R.layout.activity_productos, BarraInferior.PRODUCTOS, ADMIN);
        View barra = raiz.findViewById(R.id.barraInferior);
        assertNotNull("falta la barra compartida", barra);

        List<Integer> encontrados = new ArrayList<>();
        for (int i = 0; i < ((ViewGroup) barra).getChildCount(); i++) {
            encontrados.add(((ViewGroup) barra).getChildAt(i).getId());
        }

        assertEquals("la barra debe tener los cinco destinos, ni uno más",
                DESTINOS.length, encontrados.size());
        for (int i = 0; i < DESTINOS.length; i++) {
            assertEquals("destino en la posición " + i, DESTINOS[i],
                    encontrados.get(i).intValue());
        }
    }

    @Test
    public void cadaPantallaMarcaExactamenteUnDestinoActivo() {
        assertActivo(R.layout.activity_main, BarraInferior.INICIO,
                R.id.fondoNavInicio, R.id.txtNavInicio);
        assertActivo(R.layout.activity_productos, BarraInferior.PRODUCTOS,
                R.id.fondoNavProductos, R.id.txtNavProductos);
        assertActivo(R.layout.activity_informes, BarraInferior.INFORMES,
                R.id.fondoNavInformes, R.id.txtNavInformes);
        assertActivo(R.layout.activity_mas, BarraInferior.MAS,
                R.id.fondoNavMas, R.id.txtNavMas);
    }

    /** El escáner es acción: nunca compite con la pastilla del destino activo. */
    @Test
    public void elEscanearNoSeMarcaActivoNunca() {
        for (String destino : new String[]{BarraInferior.INICIO, BarraInferior.PRODUCTOS,
                BarraInferior.INFORMES, BarraInferior.MAS}) {
            View raiz = conectar(R.layout.activity_mas, destino, ADMIN);

            MaterialCardView circulo = raiz.findViewById(R.id.fondoNavEscanear);
            assertEquals("el círculo del escáner conserva el amarillo de marca",
                    ContextCompat.getColor(raiz.getContext(), R.color.accent),
                    circulo.getCardBackgroundColor().getDefaultColor());
            assertEquals("el escáner no lleva elevación", 0f, circulo.getCardElevation(), 0f);

            TextView etiqueta = raiz.findViewById(R.id.txtNavEscanear);
            assertEquals("la etiqueta del escáner es neutra",
                    ContextCompat.getColor(raiz.getContext(), R.color.text_secondary),
                    etiqueta.getCurrentTextColor());
            assertFalse("el escáner nunca va en negrita",
                    enNegrita(etiqueta));

            ImageView icono = raiz.findViewById(R.id.iconoNavEscanear);
            assertEquals("el icono del escáner va en tinta",
                    ContextCompat.getColor(raiz.getContext(), R.color.text_primary),
                    icono.getImageTintList().getDefaultColor());
        }
    }

    @Test
    public void losCincoItemsSonTocablesYSabenADondeVan() {
        View raiz = conectar(R.layout.activity_productos, BarraInferior.PRODUCTOS, ADMIN);
        Class<?>[] pantallas = {MainActivity.class, ProductosActivity.class,
                BarcodeScannerActivity.class, InformesActivity.class, MasActivity.class};

        for (int i = 0; i < DESTINOS.length; i++) {
            View item = raiz.findViewById(DESTINOS[i]);
            assertTrue("el destino " + nombreDe(raiz, DESTINOS[i]) + " no es tocable",
                    item.performClick());

            if (i == 1) {
                // Es el destino en el que ya se está: no apila otra activity.
                assertNull("el destino actual no debe abrir otra pantalla",
                        Shadows.shadowOf(actividad).getNextStartedActivity());
                continue;
            }
            Intent intento = Shadows.shadowOf(actividad).getNextStartedActivity();
            assertNotNull("al tocar " + nombreDe(raiz, DESTINOS[i]) + " debe abrirse su pantalla",
                    intento);
            assertEquals(pantallas[i].getName(), intento.getComponent().getClassName());
            assertTrue("la barra no debe apilar: falta CLEAR_TOP",
                    (intento.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
            assertTrue("la barra no debe duplicar la pantalla: falta SINGLE_TOP",
                    (intento.getFlags() & Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0);
        }
    }

    /** Sin permiso el hueco sigue ahí: se deshabilita, no se oculta. */
    @Test
    public void elRolSinPermisoDeshabilitaElItemSinOcultarlo() {
        View raiz = conectar(R.layout.activity_mas, BarraInferior.MAS, SIN_INVENTARIO);

        int[] sinPermiso = {R.id.navProductos, R.id.navEscanear, R.id.navInformes};
        for (int id : sinPermiso) {
            View item = raiz.findViewById(id);
            assertEquals("el hueco " + nombreDe(raiz, id) + " no debe desaparecer",
                    View.VISIBLE, item.getVisibility());
            assertFalse("el destino " + nombreDe(raiz, id) + " debe quedar deshabilitado",
                    item.isEnabled());
            assertEquals("el destino " + nombreDe(raiz, id) + " va atenuado a 0.38",
                    0.38f, item.getAlpha(), 0.001f);
            assertNotNull("falta la descripción de sin permiso en "
                            + nombreDe(raiz, id),
                    item.getContentDescription());
            assertTrue("la descripción debe decir que falta el permiso ("
                            + item.getContentDescription() + ")",
                    item.getContentDescription().toString().contains("sin permiso"));
        }

        // Inicio y «Más» no dependen de un módulo: siempre habilitados.
        assertEquals(View.VISIBLE, raiz.findViewById(R.id.navInicio).getVisibility());
        assertTrue(raiz.findViewById(R.id.navInicio).isEnabled());
        assertTrue(raiz.findViewById(R.id.navMas).isEnabled());

        // Con los permisos del inventario, los mismos huecos vuelven a habilitarse.
        View permitido = conectar(R.layout.activity_mas, BarraInferior.MAS, ADMIN);
        for (int id : DESTINOS) {
            View item = permitido.findViewById(id);
            assertEquals("con permiso el destino " + nombreDe(permitido, id) + " se muestra",
                    View.VISIBLE, item.getVisibility());
            assertTrue("con permiso el destino " + nombreDe(permitido, id) + " se habilita",
                    item.isEnabled());
            assertEquals(1f, item.getAlpha(), 0.001f);
        }
    }

    /** La barra vive en un solo layout: el inicio no conserva una copia. */
    @Test
    public void elInicioUsaElIncludeYNoUnaCopiaDeLaBarra() throws Exception {
        String inicio = leer("src/main/res/layout/activity_main.xml");
        assertTrue("el inicio debe incluir la barra compartida",
                inicio.contains("@layout/include_barra_inferior"));
        assertFalse("el inicio no puede redeclarar los destinos",
                inicio.contains("@+id/navInicio") || inicio.contains("@+id/navProductos"));
        assertFalse("el inicio no puede redeclarar la barra",
                inicio.contains("@+id/barraInferior"));

        String include = leer("src/main/res/layout/include_barra_inferior.xml");
        String[] orden = {"navInicio", "navProductos", "navEscanear", "navInformes", "navMas"};
        int anterior = -1;
        for (String destino : orden) {
            int posicion = include.indexOf("@+id/" + destino + "\"");
            assertTrue("falta " + destino + " en la barra única", posicion > anterior);
            anterior = posicion;
        }
        assertFalse("la barra ya no tiene un destino de movimientos",
                include.contains("navMovimientos"));
    }

    /**
     * Por defecto la barra consulta la sesión de MainActivity; como esa sesión
     * no se puede abrir en la JVM, el código lo dice explícito.
     */
    @Test
    public void porDefectoLosPermisosLosEvaluaLaSesionDeMainActivity() throws Exception {
        String codigo = leer("src/main/java/com/android/sistemabodegaappandroid/util/BarraInferior.java");
        assertTrue("la barra debe reusar la evaluación de permisos de MainActivity",
                codigo.contains("MainActivity.tienePermiso"));
        assertTrue("MainActivity sigue evaluando contra la sesión cifrada",
                leer("src/main/java/com/android/sistemabodegaappandroid/MainActivity.java")
                        .contains("tienePermiso"));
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

    /**
     * El activo va con pastilla primary, icono blanco y etiqueta primary en
     * negrita; el resto, icono y etiqueta en text_secondary y sin negrita.
     * Es un solo lenguaje de color: no quedan colores por sección.
     */
    private void assertActivo(int layout, String destino, int fondoActivo, int textoActivo) {
        View raiz = conectar(layout, destino, ADMIN);
        int primario = ContextCompat.getColor(raiz.getContext(), R.color.primary);
        int secundario = ContextCompat.getColor(raiz.getContext(), R.color.text_secondary);
        int blanco = ContextCompat.getColor(raiz.getContext(), R.color.white);

        for (int i = 0; i < FONDOS.length; i++) {
            boolean activo = FONDOS[i] == fondoActivo;

            MaterialCardView fondo = raiz.findViewById(FONDOS[i]);
            assertEquals("fondo de " + nombreDe(raiz, FONDOS[i]),
                    activo ? primario : Color.TRANSPARENT,
                    fondo.getCardBackgroundColor().getDefaultColor());
            assertEquals("la pastilla mide 64x32dp",
                    64, dp(raiz, fondo.getLayoutParams().width));
            assertEquals(32, dp(raiz, fondo.getLayoutParams().height));

            ImageView icono = raiz.findViewById(ICONOS[i]);
            assertEquals("icono de " + nombreDe(raiz, ICONOS[i]),
                    activo ? blanco : secundario,
                    icono.getImageTintList().getDefaultColor());

            TextView etiqueta = raiz.findViewById(ETIQUETAS[i]);
            assertEquals("etiqueta de " + nombreDe(raiz, ETIQUETAS[i]),
                    activo ? primario : secundario, etiqueta.getCurrentTextColor());
            assertEquals("negrita de " + nombreDe(raiz, ETIQUETAS[i]) + " (style="
                            + etiqueta.getTypeface().getStyle() + ")",
                    activo, enNegrita(etiqueta));
        }
        assertTrue("la etiqueta activa (" + nombreDe(raiz, textoActivo) + ") va en negrita",
                enNegrita((TextView) raiz.findViewById(textoActivo)));
    }

    private static int dp(View vista, int px) {
        return Math.round(px / vista.getResources().getDisplayMetrics().density);
    }

    private View conectar(int layout, String destino, String permisosDelRol) {
        View raiz = inflar(layout);
        BarraInferior.conectar(actividad, raiz, destino, permisosDe(permisosDelRol));
        return raiz;
    }

    /** Misma semántica que la sesión real, sin el keystore de por medio. */
    private static BarraInferior.AplicadorDePermisos permisosDe(String permisosDelRol) {
        return (item, permiso) -> BarraInferior.habilitar(item,
                Permisos.tiene(permisosDelRol, permiso));
    }

    private static View inflar(int layout) {
        Context tema = new android.view.ContextThemeWrapper(
                RuntimeEnvironment.getApplication(), R.style.Theme_SistemaBodegaAppAndroid);
        return LayoutInflater.from(tema).inflate(layout, null, false);
    }

    private static String leer(String ruta) throws Exception {
        return new String(Files.readAllBytes(Paths.get(ruta)), StandardCharsets.UTF_8);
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
