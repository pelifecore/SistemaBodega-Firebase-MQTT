package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.ui.BarcodeScannerActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Registro directo desde el escáner (CU-07).
 *
 * Antes los tres botones del panel abrían el formulario del producto: el
 * escáner no registraba nada y había que editar a mano. Ahora Entrada y Salida
 * abren el diálogo de movimiento ya preseleccionado, Ver detalle sigue abriendo
 * el formulario y, al registrar, el escáner vuelve a leer en vez de cerrarse.
 *
 * La actividad no se levanta: su onCreate pide sesión cifrada con keystore y en
 * la JVM no está disponible (igual que en RenderPantallasTest). Se prueba el
 * mapeo de botones y, como el resto de la suite, los contratos entre archivos.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EscannerRegistroDirectoTest {

    @Test
    public void entradaYSalidaSeMapeanASuTipoDeMovimiento() {
        assertEquals("el botón Entrada registra una ENTRADA",
                TipoMovimiento.ENTRADA,
                BarcodeScannerActivity.tipoDeMovimiento(R.id.btnEscaneadoEntrada));
        assertEquals("el botón Salida registra una SALIDA",
                TipoMovimiento.SALIDA,
                BarcodeScannerActivity.tipoDeMovimiento(R.id.btnEscaneadoSalida));
        assertNull("Ver detalle no es un movimiento",
                BarcodeScannerActivity.tipoDeMovimiento(R.id.btnEscaneadoVerDetalle));
    }

    @Test
    public void alRegistrarElEscanerSigueLeyendoEnVezDeCerrarse() throws IOException {
        String metodo = metodo(leer("BarcodeScannerActivity.java"), "private void abrirMovimiento(");
        assertTrue("al registrar hay que volver a escuchar la cámara",
                metodo.contains("reanudarEscaneo()"));
        assertFalse("registrar un movimiento no puede cerrar el escáner",
                metodo.contains("finish()"));
        assertTrue("el aviso se muestra al usuario", metodo.contains("msg_movimiento_escaneado_ok"));
    }

    @Test
    public void verDetalleMantieneElFormularioDelProducto() throws IOException {
        String fuente = leer("BarcodeScannerActivity.java");
        String detalle = bloqueDeBoton(fuente, "btnDetalle.setOnClickListener");
        assertTrue("Ver detalle sigue abriendo el formulario",
                detalle.contains("abrirFormularioYFinalizar("));
        assertFalse("Entrada ya no abre el formulario",
                lineaDe(fuente, "btnEntrada.setOnClickListener").contains("abrirFormularioYFinalizar("));
        assertFalse("Salida ya no abre el formulario",
                lineaDe(fuente, "btnSalida.setOnClickListener").contains("abrirFormularioYFinalizar("));
    }

    /** Línea completa donde aparece el marcador. */
    private String lineaDe(String fuente, String marcador) {
        int i = fuente.indexOf(marcador);
        assertTrue("no se encontró: " + marcador, i >= 0);
        int fin = fuente.indexOf('\n', i);
        return fuente.substring(i, fin > i ? fin : fuente.length());
    }

    @Test
    public void elEscanerTieneProveedorYSesionParaElMovimiento() throws IOException {
        String fuente = leer("BarcodeScannerActivity.java");
        assertTrue("falta el DAO de proveedores", fuente.contains("proveedorDao = new ProveedorDao(dbHelper)"));
        assertTrue("falta la sesión para el historial",
                fuente.contains("sessionManager = new SessionManager(this)"));
    }

    @Test
    public void elAvisoDeMovimientoRegistradoExiste() {
        String aviso = RuntimeEnvironment.getApplication()
                .getString(R.string.msg_movimiento_escaneado_ok, "Agua mineral");
        assertNotNull(aviso);
        assertTrue("el aviso debe nombrar el producto actualizado", aviso.contains("Agua mineral"));
    }

    // --- helpers ---

    private String bloqueDeBoton(String fuente, String inicio) {
        int i = fuente.indexOf(inicio);
        assertTrue("no se encontró el botón: " + inicio, i >= 0);
        int fin = fuente.indexOf("});", i);
        assertTrue("no se encontró el cierre del listener: " + inicio, fin > i);
        return fuente.substring(i, fin);
    }

    private String metodo(String fuente, String inicio) {
        int i = fuente.indexOf(inicio);
        assertTrue("no se encontró el método: " + inicio, i >= 0);
        int fin = fuente.indexOf("\n    }", i);
        assertTrue("no se encontró el cierre del método: " + inicio, fin > i);
        return fuente.substring(i, fin);
    }

    private String leer(String nombre) throws IOException {
        Path raiz = Paths.get(System.getProperty("user.dir")).resolve("src/main/java");
        Path archivo = Files.walk(raiz)
                .filter(p -> p.getFileName().toString().equals(nombre))
                .findFirst().orElse(null);
        assertNotNull("Archivo no encontrado: " + nombre, archivo);
        return new String(Files.readAllBytes(archivo), StandardCharsets.UTF_8);
    }
}
