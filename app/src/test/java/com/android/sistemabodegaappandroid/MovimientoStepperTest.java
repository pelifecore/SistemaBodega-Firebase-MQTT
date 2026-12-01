package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.ui.MovimientoStockDialog;
import com.google.android.material.chip.Chip;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.ArrayList;

/**
 * Stepper de cantidad del diálogo de movimiento.
 *
 * La cantidad ya no se teclea: se sube y baja con − / +, con atajos de 1, 5,
 * 10 y 50, y nunca baja de 1. Acá se fija que el mínimo se respete y que los
 * botones cambien el valor, que es lo que el teclado abierto no permitía antes.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MovimientoStepperTest {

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

    private AlertDialog abrir(AppCompatActivity actividad) {
        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(), null, null,
                TipoMovimiento.ENTRADA, null);
        AlertDialog dialogo = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull("el diálogo de movimiento no se abrió", dialogo);
        return dialogo;
    }

    private String valor(AlertDialog dialogo) {
        return ((TextView) dialogo.findViewById(R.id.tvCantidadValor)).getText().toString();
    }

    /** El campo de texto viejo ya no existe: la cantidad es solo el stepper. */
    @Test
    public void laCantidadNoTieneCampoDeTexto() throws Exception {
        AlertDialog dialogo = abrir(actividad());

        // El layout ya no declara un EditText de cantidad: solo documento y «Otro».
        String layout = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get("src/main/res/layout/dialog_movimiento_stock.xml")),
                java.nio.charset.StandardCharsets.UTF_8);
        assertFalse("la cantidad ya no se teclea",
                layout.contains("etCantidadMovimiento"));
        assertFalse("la cantidad tiene que pasar por el stepper",
                layout.contains("tilCantidadMovimiento"));

        assertNotNull("el valor del stepper se muestra", dialogo.findViewById(R.id.tvCantidadValor));
        assertEquals("el valor por defecto es 1", "1", valor(dialogo));
    }

    /** Restar en 1 no lleva a 0 ni a valores negativos. */
    @Test
    public void elStepperNuncaBajaDeUno() {
        AlertDialog dialogo = abrir(actividad());

        dialogo.findViewById(R.id.btnRestarCantidad).performClick();
        assertEquals("el mínimo es 1", "1", valor(dialogo));

        dialogo.findViewById(R.id.btnSumarCantidad).performClick();
        assertEquals("sumar sube de uno en uno", "2", valor(dialogo));

        dialogo.findViewById(R.id.btnRestarCantidad).performClick();
        dialogo.findViewById(R.id.btnRestarCantidad).performClick();
        assertEquals("dos restas desde 2 vuelven al mínimo", "1", valor(dialogo));
    }

    /** Los chips cargan el valor de un toque. */
    @Test
    public void losAtajosCarganLaCantidad() {
        AlertDialog dialogo = abrir(actividad());

        dialogo.findViewById(R.id.chipCantidad10).performClick();
        assertEquals("el atajo 10 carga 10", "10", valor(dialogo));

        dialogo.findViewById(R.id.chipCantidad5).performClick();
        assertEquals("el atajo 5 reemplaza el valor", "5", valor(dialogo));
    }

    /** «Otro» muestra el texto libre; los demás motivos no. */
    @Test
    public void soloOtroMuestraElCampoDeMotivoLibre() {
        AlertDialog dialogo = abrir(actividad());
        View campoOtro = dialogo.findViewById(R.id.tilMotivoOtro);

        assertEquals("el campo libre nace oculto", View.GONE, campoOtro.getVisibility());

        ((Chip) dialogo.findViewById(R.id.chipMotivoMerma)).setChecked(true);
        assertEquals("un motivo fijo no pide texto", View.GONE, campoOtro.getVisibility());

        ((Chip) dialogo.findViewById(R.id.chipMotivoOtro)).setChecked(true);
        assertEquals("«Otro» pide el texto", View.VISIBLE, campoOtro.getVisibility());
    }

    /** Elegir el motivo deja registrar la salida con el valor del stepper. */
    @Test
    public void laSalidaSeRegistraConElMotivoDelChipYLaCantidadDelStepper() {
        AppCompatActivity actividad = actividad();
        final int[] registrado = {0};
        final String[] motivo = {null};

        MovimientoStockDialog.mostrar(actividad, producto(), new ArrayList<>(),
                new ProductoDao(null) {
                    @Override
                    public boolean actualizarStock(int idProducto, int cantidad, TipoMovimiento tipo,
                                                   String usuario, int idProveedor, String documento,
                                                   String motivoRecibido) {
                        registrado[0] = cantidad;
                        motivo[0] = motivoRecibido;
                        return true;
                    }
                }, null, TipoMovimiento.SALIDA, null);

        AlertDialog dialogo = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialogo);
        dialogo.findViewById(R.id.chipCantidad5).performClick();
        ((Chip) dialogo.findViewById(R.id.chipMotivoVenta)).setChecked(true);
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).performClick();

        assertEquals("se registra la cantidad del stepper", 5, registrado[0]);
        assertEquals("se registra el texto del chip", "Venta", motivo[0]);
        assertFalse("el diálogo se cierra al registrar", dialogo.isShowing());
        // El aviso de cancelación no se dispara al guardar.
        shadowOf(android.os.Looper.getMainLooper()).idle();
    }
}
