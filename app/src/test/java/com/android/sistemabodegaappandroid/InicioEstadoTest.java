package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.ui.InformesActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Invariantes del inicio de estado, de la barra única y de las raíces.
 *
 * Igual que el resto de las pruebas de navegación, lee los archivos del
 * proyecto como texto: corre en JVM, sin emulador ni keystore. Cada prueba fija
 * una decisión para que no se pierda en el próximo refactor. Las acciones de
 * las filas se prueban inflando el layout real: MainActivity no se puede
 * levantar porque la sesión cifrada necesita el keystore.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class InicioEstadoTest {

    /** Actividad mínima con el tema real para inflar el inicio y tocar filas. */
    public static class ActividadDePrueba extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            setTheme(R.style.Theme_SistemaBodegaAppAndroid);
            super.onCreate(savedInstanceState);
        }
    }

    private static final String LAYOUT_INICIO = "activity_main.xml";
    private static final String LAYOUT_MAS = "activity_mas.xml";
    private static final String LAYOUT_BARRA = "include_barra_inferior.xml";
    private static final String LAYOUT_PRODUCTOS = "activity_productos.xml";
    private static final String LAYOUT_INFORMES = "activity_informes.xml";

    private AppCompatActivity actividad() {
        return Robolectric.buildActivity(ActividadDePrueba.class).setup().get();
    }

    /**
     * Tocar una fila de «Reponer hoy» abre el diálogo del producto de esa fila.
     *
     * Se usa el mismo método que enlaza la pantalla real: la fila del layout y
     * el producto de su índice, no una copia de la lógica en la prueba.
     */
    @Test
    public void tocarUnaFilaDeReponerAbreElDialogoDeSuProducto() {
        AppCompatActivity actividad = actividad();
        actividad.setContentView(R.layout.activity_main);

        View fila = actividad.findViewById(R.id.filaReponer2);
        assertNotNull(fila);

        Producto sal = new Producto();
        sal.setIdProducto(42);
        sal.setNombre("Sal de mesa 1 kg");
        sal.setStockActual(1);
        sal.setStockMinimo(3);

        MainActivity.conectarFilaReponer(actividad, fila, sal, new ArrayList<>(), null, null, null);
        assertTrue("la fila entera debe ser tocable", fila.isClickable());

        fila.performClick();

        AlertDialog dialogo = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull("tocar la fila abre el diálogo de movimiento", dialogo);
        assertTrue("el diálogo queda visible", dialogo.isShowing());

        TextView titulo = dialogo.findViewById(androidx.appcompat.R.id.alertTitle);
        assertNotNull(titulo);
        assertTrue("el diálogo es del producto de esa fila",
                titulo.getText().toString().contains("Sal de mesa 1 kg"));

        TextView stock = dialogo.findViewById(R.id.tvStockActualDialog);
        assertNotNull(stock);
        assertTrue("el diálogo trae el stock del producto tocado",
                stock.getText().toString().contains("1"));
    }

    /** Tocar un movimiento del día abre Informes en la pestaña de historial. */
    @Test
    public void tocarUnaFilaDeMovimientosAbreInformesEnHistorial() {
        AppCompatActivity actividad = actividad();
        actividad.setContentView(R.layout.activity_main);

        View fila = actividad.findViewById(R.id.filaMov1);
        assertNotNull(fila);

        MainActivity.conectarFilaMovimiento(actividad, fila);
        fila.performClick();

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertNotNull("tocar el movimiento abre una pantalla", abierto);
        assertNotNull(abierto.getComponent());
        assertEquals("va a Informes", InformesActivity.class.getName(),
                abierto.getComponent().getClassName());
        assertEquals("abre la pestaña de historial", 1,
                abierto.getIntExtra(InformesActivity.EXTRA_TAB, 0));
    }

    /** Las cifras accionables abren el catálogo; la crítica no finge ser botón. */
    @Test
    public void lasCifrasDelResumenLlevanAlCatalogoSalvoLaCritica() {
        AppCompatActivity actividad = actividad();
        actividad.setContentView(R.layout.activity_main);

        View conStock = actividad.findViewById(R.id.resumenConStock);
        View total = actividad.findViewById(R.id.resumenTotal);
        View critico = actividad.findViewById(R.id.resumenCritico);

        assertTrue("«Con stock» es tocable", conStock.isClickable());
        assertTrue("«Productos» es tocable", total.isClickable());
        assertFalse("«Stock crítico» no tiene filtro: no debe parecer botón",
                critico.isClickable());

        MainActivity.conectarResumen(actividad);
        conStock.performClick();
        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertNotNull(abierto);
        assertEquals(ProductosActivity.class.getName(),
                abierto.getComponent().getClassName());
    }

    /** El inicio muestra las cuatro zonas del diseño, en orden. */
    @Test
    public void elInicioTieneLasZonasDelDiseno() throws IOException {
        String layout = leer(buscarArchivo(LAYOUT_INICIO));

        int reponer = layout.indexOf("@+id/tvTituloReponer");
        int movimientos = layout.indexOf("@+id/tvTituloMovimientos");
        int resumen = layout.indexOf("@+id/tvResumenConStock");
        int aviso = layout.indexOf("@+id/avisoCalidadDatos");

        assertTrue("Falta la cabecera con el logo", layout.contains("@+id/ivLogoMarca"));
        assertTrue("Falta «Reponer hoy»", reponer > 0);
        assertTrue("Falta «Movimientos de hoy»", movimientos > reponer);
        assertTrue("El resumen va después de los movimientos", resumen > movimientos);
        assertTrue("El aviso de calidad de datos va al final", aviso > resumen);
    }

    /** Hay una sola barra: el inicio la incluye, no la redeclara. */
    @Test
    public void laBarraEsUnSoloIncludeEnTodasLasPantallas() throws IOException {
        String inicio = leer(buscarArchivo(LAYOUT_INICIO));
        assertTrue("El inicio debe incluir la barra compartida",
                inicio.contains("@layout/include_barra_inferior"));
        assertFalse("El inicio no puede redeclarar la barra",
                inicio.contains("@+id/barraInferior"));
        assertFalse("El inicio no puede redeclarar los destinos",
                inicio.contains("@+id/navInicio") || inicio.contains("@+id/navProductos"));

        for (String pantalla : new String[]{LAYOUT_PRODUCTOS, LAYOUT_INFORMES, LAYOUT_MAS}) {
            assertTrue(pantalla + " debe usar la barra compartida",
                    leer(buscarArchivo(pantalla)).contains("@layout/include_barra_inferior"));
        }
    }

    /** Cinco destinos en orden fijo: Inicio, Productos, Escanear, Informes, Más. */
    @Test
    public void laBarraTieneCincoDestinosConInicioPrimeroYEscanerAlCentro() throws IOException {
        String layout = leer(buscarArchivo(LAYOUT_BARRA));

        String[] destinos = {"navInicio", "navProductos", "navEscanear",
                "navInformes", "navMas"};
        int anterior = -1;
        for (String destino : destinos) {
            int posicion = layout.indexOf("@+id/" + destino + "\"");
            assertTrue("Falta el destino " + destino + " o está fuera de orden", posicion > anterior);
            anterior = posicion;
        }

        assertEquals("El escáner va en el tercer lugar de cinco",
                2, indexOf(destinos, "navEscanear"));
        assertFalse("La barra ya no tiene un destino de movimientos",
                layout.contains("navMovimientos"));
    }

    /** La barra mide 80dp, con iconos de 24dp y etiquetas de 12sp. */
    @Test
    public void laBarraRespetaLasMedidasDelDiseno() throws IOException {
        String layout = leer(buscarArchivo(LAYOUT_BARRA));

        assertTrue("La barra debe medir 80dp",
                Pattern.compile("android:id=\"@\\+id/barraInferior\"[\\s\\S]{0,400}?"
                        + "android:layout_height=\"80dp\"").matcher(layout).find());
        assertTrue("Las etiquetas van a 12sp", layout.contains("android:textSize=\"12sp\""));
        assertFalse("Ya no quedan etiquetas de 11sp", layout.contains("android:textSize=\"11sp\""));
        assertTrue("Los iconos van a 24dp", layout.contains("android:layout_width=\"24dp\""));
        assertTrue("Falta el divisor de 1dp", layout.contains("android:layout_height=\"1dp\""));
        assertTrue("El divisor usa el token outline",
                layout.contains("android:background=\"@color/outline\""));
    }

    /** El activo es una pastilla sólida primary; los inactivos, text_secondary. */
    @Test
    public void elDestinoActivoUsaLaPastillaPrimary() throws IOException {
        String layout = leer(buscarArchivo(LAYOUT_BARRA));
        String codigo = leer(buscarArchivo("BarraInferior.java"));

        assertTrue("La pastilla mide 64x32dp", layout.contains("android:layout_width=\"64dp\"")
                && layout.contains("android:layout_height=\"32dp\""));
        assertTrue("La pastilla tiene radio 16dp",
                layout.contains("app:cardCornerRadius=\"16dp\""));
        assertTrue("Los destinos inactivos van en text_secondary",
                layout.contains("app:tint=\"@color/text_secondary\"")
                        && layout.contains("android:textColor=\"@color/text_secondary\""));

        // El estado activo lo pinta el código: pastilla primary e icono blanco.
        assertTrue("El activo debe pintarse con primary", codigo.contains("R.color.primary"));
        assertTrue("El icono activo va en blanco", codigo.contains("R.color.white"));

        for (String seccion : new String[]{"seccion_productos", "seccion_movimientos",
                "seccion_informes", "seccion_mas"}) {
            assertFalse("La barra no usa el color de sección " + seccion,
                    layout.contains(seccion));
            assertFalse("La barra no usa el color de sección " + seccion,
                    codigo.contains(seccion));
        }
    }

    /** Ningún layout nuevo escribe colores ni textos literales. */
    @Test
    public void losLayoutsUsanTokensYStrings() throws IOException {
        for (String nombre : new String[]{LAYOUT_INICIO, LAYOUT_MAS, LAYOUT_BARRA}) {
            String layout = leer(buscarArchivo(nombre));
            assertFalse(nombre + " tiene colores en hexadecimal",
                    Pattern.compile("\"#[0-9A-Fa-f]{3,8}\"").matcher(layout).find());

            Matcher textos = Pattern.compile("android:text=\"([^\"]*)\"").matcher(layout);
            while (textos.find()) {
                String valor = textos.group(1);
                assertTrue(nombre + " escribe texto literal: " + valor,
                        valor.startsWith("@string/"));
            }
        }
    }

    /** El inicio se alimenta de la base real y la barra respeta los permisos. */
    @Test
    public void elInicioLeeLaBaseYLaBarraRespetaPermisos() throws IOException {
        String codigo = leer(buscarArchivo("MainActivity.java"));

        assertTrue("Falta el stock bajo", codigo.contains("getProductosStockBajo()"));
        assertTrue("Faltan los movimientos del día",
                codigo.contains("getHistorialMovimientosGeneral("));
        assertTrue("Faltan los conteos del inventario", codigo.contains("getAllProductos()"));
        assertTrue("No cuenta los productos sin costo", codigo.contains("getPrecioCosto()"));
        assertTrue("No filtra los movimientos por el día de hoy",
                codigo.contains("startsWith(hoy)"));
        assertTrue("MainActivity evalúa la sesión cifrada", codigo.contains("tienePermiso"));

        String barra = leer(buscarArchivo("BarraInferior.java"));
        assertTrue(barra.contains("Permisos.PRODUCTOS"));
        assertTrue(barra.contains("Permisos.INFORMES"));
        assertTrue("Un destino sin permiso se deshabilita, no se oculta",
                barra.contains("setEnabled") && !barra.contains("setVisibility(View.GONE)"));
        assertTrue("El destino actual no debe apilar otra pantalla",
                barra.contains("FLAG_ACTIVITY_CLEAR_TOP")
                        && barra.contains("FLAG_ACTIVITY_SINGLE_TOP"));
    }

    /**
     * Las tres raíces no llevan flecha de subida: un destino de primer nivel se
     * abandona por la barra, no volviendo atrás. Informes abre su historial por
     * extra, no por la barra.
     */
    @Test
    public void lasPantallasRaizNoTienenFlechaDeAtras() throws IOException {
        for (String layout : new String[]{LAYOUT_PRODUCTOS, LAYOUT_INFORMES}) {
            String xml = leer(buscarArchivo(layout));
            assertFalse(layout + " conserva navigationIcon",
                    xml.contains("app:navigationIcon"));
            assertFalse(layout + " conserva el tint de la flecha",
                    xml.contains("navigationIconTint"));
        }

        String productos = leer(buscarArchivo("ProductosActivity.java"));
        String informes = leer(buscarArchivo("InformesActivity.java"));
        assertFalse("ProductosActivity no debe cerrar desde una flecha",
                productos.contains("setNavigationOnClickListener"));
        assertFalse("InformesActivity no debe cerrar desde una flecha",
                informes.contains("setNavigationOnClickListener"));
        assertTrue("InformesActivity acepta abrir una pestaña concreta",
                informes.contains("EXTRA_TAB"));
    }

    /** «Más» existe, está declarada en el manifiesto y lleva el cierre de sesión. */
    @Test
    public void masActivityEstaRegistradaYCierraSesion() throws IOException {
        Path actividad = buscarArchivo("MasActivity.java");
        assertNotNull("No se encontró MasActivity", actividad);
        String codigo = leer(actividad);

        assertTrue(codigo.contains("logoutUser()"));
        assertTrue(codigo.contains("MODULO_PROVEEDORES"));
        assertTrue(codigo.contains("MODULO_CATEGORIAS"));
        assertTrue(codigo.contains("MODULO_UBICACION"));
        assertTrue(codigo.contains("MODULO_USUARIOS"));
        assertTrue(codigo.contains("aplicarPermisosDeMas"));

        String manifiesto = leer(buscarArchivo("AndroidManifest.xml"));
        assertTrue("MasActivity no está declarada en el manifiesto",
                manifiesto.contains(".ui.MasActivity"));
    }

    /** Las capturas nuevas se generan desde los layouts reales. */
    @Test
    public void seRenderizanInicioYMas() throws IOException {
        String test = leer(buscarArchivo("RenderPantallasTest.java"));
        assertTrue(test.contains("R.layout.activity_main"));
        assertTrue(test.contains("R.layout.activity_mas"));
        assertTrue(test.contains("\"02-inicio\""));
        assertTrue(test.contains("\"10-mas\""));
    }

    private static int indexOf(String[] valores, String buscado) {
        for (int i = 0; i < valores.length; i++) {
            if (valores[i].equals(buscado)) {
                return i;
            }
        }
        return -1;
    }

    private static Path buscarArchivo(String nombre) throws IOException {
        Path raiz = Paths.get("").toAbsolutePath();
        try (java.util.stream.Stream<Path> rutas = Files.walk(raiz)) {
            return rutas.filter(p -> p.getFileName().toString().equals(nombre))
                    .findFirst()
                    .orElseThrow(() -> new IOException("No se encontró " + nombre));
        }
    }

    private static String leer(Path archivo) throws IOException {
        return new String(Files.readAllBytes(archivo), StandardCharsets.UTF_8);
    }
}
