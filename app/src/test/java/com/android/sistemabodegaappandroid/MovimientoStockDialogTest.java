package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.AutoCompleteTextView;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.ui.MovimientoStockDialog;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.ArrayList;

/**
 * Diálogo de movimiento cuando lo abre el escáner.
 *
 * El escáner no puede cerrarse después de registrar: tiene que dejar el diálogo
 * en el tipo correcto y permitir seguir leyendo. Acá se fija la preselección de
 * ENTRADA/SALIDA y que la firma anterior de seis parámetros no cambie de
 * comportamiento.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MovimientoStockDialogTest {

    /** Actividad mínima con el tema real: el diálogo infla Material3. */
    public static class ActividadDePrueba extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            setTheme(R.style.Theme_SistemaBodegaAppAndroid);
            super.onCreate(savedInstanceState);
        }
    }

    private AppCompatActivity actividad() {
        return Robolectric.buildActivity(ActividadDePrueba.class).setup().get();
    }

    private Producto producto() {
        Producto producto = new Producto();
        producto.setIdProducto(7);
        producto.setNombre("Agua mineral 1.5 L");
        producto.setStockActual(20);
        producto.setStockMinimo(5);
        return producto;
    }

    private AlertDialog ultimoDialogo() {
        AlertDialog dialogo = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull("el diálogo de movimiento no se abrió", dialogo);
        assertTrue("el diálogo de movimiento debe quedar visible", dialogo.isShowing());
        return dialogo;
    }

    @Test
    public void salidaPreseleccionadaMarcaSalidaYOcultaElProveedor() {
        AppCompatActivity actividad = actividad();

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                null, null, TipoMovimiento.SALIDA, null);

        AlertDialog dialogo = ultimoDialogo();
        RadioButton rbSalida = dialogo.findViewById(R.id.rbSalida);
        RadioButton rbEntrada = dialogo.findViewById(R.id.rbEntrada);
        View contenedorProveedor = dialogo.findViewById(R.id.contenedorProveedorMovimiento);

        assertNotNull(rbSalida);
        assertTrue("SALIDA debe venir marcada", rbSalida.isChecked());
        assertFalse("ENTRADA no debe venir marcada", rbEntrada.isChecked());
        assertEquals("en una salida no se elige proveedor",
                View.GONE, contenedorProveedor.getVisibility());
    }

    @Test
    public void entradaPreseleccionadaMarcaEntradaYMantieneElProveedor() {
        AppCompatActivity actividad = actividad();

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                null, null, TipoMovimiento.ENTRADA, null);

        AlertDialog dialogo = ultimoDialogo();
        RadioButton rbEntrada = dialogo.findViewById(R.id.rbEntrada);
        View contenedorProveedor = dialogo.findViewById(R.id.contenedorProveedorMovimiento);

        assertTrue("ENTRADA debe venir marcada", rbEntrada.isChecked());
        assertEquals("en una entrada el proveedor sigue disponible",
                View.VISIBLE, contenedorProveedor.getVisibility());
    }

    /** La firma de seis parámetros se conserva: entrada por defecto y proveedor visible. */
    @Test
    public void laFirmaDeSeisParametrosMantieneElComportamientoAnterior() {
        AppCompatActivity actividad = actividad();

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                null, null, null);

        AlertDialog dialogo = ultimoDialogo();
        RadioButton rbEntrada = dialogo.findViewById(R.id.rbEntrada);
        View contenedorProveedor = dialogo.findViewById(R.id.contenedorProveedorMovimiento);

        assertTrue("sin preselección se mantiene ENTRADA", rbEntrada.isChecked());
        assertEquals("sin preselección el proveedor sigue visible",
                View.VISIBLE, contenedorProveedor.getVisibility());
    }

    @Test
    public void unaSalidaSinMotivoNoSeRegistraNiCierraElDialogo() {
        AppCompatActivity actividad = actividad();
        final boolean[] registrado = {false};

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                new ProductoDao(null) {
                    @Override
                    public boolean actualizarStock(int idProducto, int cantidad, TipoMovimiento tipo,
                                                   String usuario, int idProveedor, String documento,
                                                   String motivo) {
                        registrado[0] = true;
                        return true;
                    }
                }, null, TipoMovimiento.SALIDA, null);

        AlertDialog dialogo = ultimoDialogo();
        TextInputEditText etCantidad = dialogo.findViewById(R.id.etCantidadMovimiento);
        TextInputEditText etMotivo = dialogo.findViewById(R.id.etMotivoMovimiento);
        etCantidad.setText("1");

        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).performClick();

        assertFalse("una salida sin motivo no es auditable", registrado[0]);
        assertTrue("el diálogo sigue abierto para corregir", dialogo.isShowing());
        assertNotNull("el motivo debe quedar marcado como requerido",
                etMotivo.getError());
    }

    @Test
    public void unaSalidaConMotivoSeRegistraYAvisaAlLlamador() {
        AppCompatActivity actividad = actividad();
        final TipoMovimiento[] tipoRegistrado = {null};
        final boolean[] avisado = {false};

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                new ProductoDao(null) {
                    @Override
                    public boolean actualizarStock(int idProducto, int cantidad, TipoMovimiento tipo,
                                                   String usuario, int idProveedor, String documento,
                                                   String motivo) {
                        tipoRegistrado[0] = tipo;
                        return true;
                    }
                }, null, TipoMovimiento.SALIDA,
                () -> avisado[0] = true);

        AlertDialog dialogo = ultimoDialogo();
        ((TextInputEditText) dialogo.findViewById(R.id.etCantidadMovimiento)).setText("1");
        ((TextInputEditText) dialogo.findViewById(R.id.etMotivoMovimiento)).setText("Venta");
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).performClick();

        assertEquals("se registra como SALIDA", TipoMovimiento.SALIDA, tipoRegistrado[0]);
        assertTrue("el llamador debe enterarse para reanudar el escáner", avisado[0]);
        assertFalse("el diálogo se cierra al registrar", dialogo.isShowing());
    }

    @Test
    public void elSelectorDeProveedorSoloApareceEnEntrada() {
        AppCompatActivity actividad = actividad();

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                null, null, TipoMovimiento.SALIDA, null);

        AlertDialog dialogo = ultimoDialogo();
        AutoCompleteTextView selector = dialogo.findViewById(R.id.spinnerProveedorMovimiento);
        assertNotNull("el selector debe existir, aunque esté oculto", selector);
        TextView stock = dialogo.findViewById(R.id.tvStockActualDialog);
        assertTrue("el stock actual se sigue mostrando", stock.getText().toString().contains("20"));
    }

    /** Cancelar tiene que avisar: el escáner quedó con la cámara en pausa. */
    @Test
    public void cancelarAvisaQueNoSeRegistro() {
        AppCompatActivity actividad = actividad();
        final boolean[] avisoDeCierre = {false};

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(), null, null,
                TipoMovimiento.SALIDA, null, () -> avisoDeCierre[0] = true);

        AlertDialog dialogo = ultimoDialogo();
        dialogo.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        // El botón negativo del builder cierra por mensaje al hilo principal:
        // sin drenar el looper el cierre todavía no ocurrió.
        shadowOf(Looper.getMainLooper()).idle();

        assertTrue("cancelar debe devolver el control a la pantalla que abrió el diálogo",
                avisoDeCierre[0]);
        assertFalse("el diálogo se cierra al cancelar", dialogo.isShowing());
    }

    /** Guardar no debe disparar el aviso de cancelación: sería reanudar dos veces. */
    @Test
    public void registrarNoDisparaElAvisoDeCancelacion() {
        AppCompatActivity actividad = actividad();
        final boolean[] avisoDeCierre = {false};
        final boolean[] avisado = {false};

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                new ProductoDao(null) {
                    @Override
                    public boolean actualizarStock(int idProducto, int cantidad, TipoMovimiento tipo,
                                                   String usuario, int idProveedor, String documento,
                                                   String motivo) {
                        return true;
                    }
                }, null, TipoMovimiento.SALIDA, () -> avisado[0] = true,
                () -> avisoDeCierre[0] = true);

        AlertDialog dialogo = ultimoDialogo();
        ((TextInputEditText) dialogo.findViewById(R.id.etCantidadMovimiento)).setText("2");
        ((TextInputEditText) dialogo.findViewById(R.id.etMotivoMovimiento)).setText("Merma");
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).performClick();

        assertTrue("guardar avisa al llamador", avisado[0]);
        assertFalse("guardar no es un cierre sin registrar", avisoDeCierre[0]);
    }

    /** Sin producto no se abre nada, pero el llamador no puede quedar esperando. */
    @Test
    public void sinProductoAvisaElCierreAlLlamador() {
        AppCompatActivity actividad = actividad();
        final boolean[] avisoDeCierre = {false};

        MovimientoStockDialog.mostrar(actividad, null, new ArrayList<>(), null, null,
                TipoMovimiento.ENTRADA, null, () -> avisoDeCierre[0] = true);

        assertTrue("sin producto hay que devolver el control igual", avisoDeCierre[0]);
    }
}
