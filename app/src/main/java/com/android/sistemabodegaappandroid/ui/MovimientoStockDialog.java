package com.android.sistemabodegaappandroid.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.Proveedor;
import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

/**
 * Diálogo único de entrada/salida de stock (CU-04 / CU-05).
 *
 * Existe para que el listado de productos y el formulario del producto no
 * tengan cada uno su propia versión del mismo diálogo: cuando eso pasó, una
 * copia registraba el proveedor y la otra no, y una de las dos reventaba con
 * una cantidad no numérica. Acá vive una sola implementación y los dos puntos
 * de entrada la llaman.
 *
 * Qué registra: tipo (entrada/salida), cantidad (stepper), proveedor (solo en
 * entradas), documento (guía, factura o vale) y motivo (chips, con texto libre
 * solo en «Otro»). Las validaciones se hacen antes de tocar la base y el
 * diálogo NO se cierra cuando el dato es inválido.
 */
public final class MovimientoStockDialog {

    /** Aviso de que el movimiento quedó registrado, para que la pantalla se refresque. */
    public interface AlRegistrarMovimiento {
        void alRegistrarMovimiento();
    }

    /** La cantidad del stepper nunca baja de uno. */
    private static final int CANTIDAD_MINIMA = 1;

    private MovimientoStockDialog() {
        // Clase de utilidad: no se instancia.
    }

    /**
     * Abre el diálogo sobre el producto indicado.
     *
     * @param actividad  pantalla que lo abre; se usa para inflar y mostrar.
     * @param producto   producto cuyo stock se mueve.
     * @param proveedores proveedores activos para el selector de la entrada. La
     *                    lista llega ya resuelta (observer de proveedores): el
     *                    diálogo no consulta SQLite en el hilo principal.
     * @param productoDao DAO con el que se registra el movimiento.
     * @param sesion     sesión actual; el usuario queda en el historial.
     * @param callback   se invoca solo si el movimiento se guardó.
     */
    public static void mostrar(final AppCompatActivity actividad, final Producto producto,
                               final List<Proveedor> proveedores, final ProductoDao productoDao,
                               final SessionManager sesion,
                               final AlRegistrarMovimiento callback) {
        mostrar(actividad, producto, proveedores, productoDao, sesion, null, callback, null);
    }

    /**
     * Igual que la versión anterior, pero con un tipo ya elegido por la pantalla
     * que abre el diálogo (el escáner registra directo la entrada o la salida).
     *
     * @param tipoPreseleccionado ENTRADA deja el proveedor a la vista; SALIDA
     *                            marca la salida y lo oculta. null conserva el
     *                            comportamiento anterior (entrada por defecto).
     */
    public static void mostrar(final AppCompatActivity actividad, final Producto producto,
                               final List<Proveedor> proveedores, final ProductoDao productoDao,
                               final SessionManager sesion, final TipoMovimiento tipoPreseleccionado,
                               final AlRegistrarMovimiento callback) {
        mostrar(actividad, producto, proveedores, productoDao, sesion, tipoPreseleccionado,
                callback, null);
    }

    /**
     * Variante completa: además del aviso de éxito, recibe un aviso para cuando
     * el diálogo se cierra sin registrar.
     *
     * El escáner la necesita: si el usuario cancela, la pantalla que lo abrió
     * tiene que volver a encender la cámara, y sin este aviso se quedaba
     * esperando un movimiento que nunca llegaba.
     *
     * @param alCerrarSinRegistrar se invoca solo si el diálogo se va sin guardar.
     */
    public static void mostrar(final AppCompatActivity actividad, final Producto producto,
                               final List<Proveedor> proveedores, final ProductoDao productoDao,
                               final SessionManager sesion, final TipoMovimiento tipoPreseleccionado,
                               final AlRegistrarMovimiento callback,
                               final Runnable alCerrarSinRegistrar) {
        if (producto == null) {
            // Sin producto no hay nada que registrar: el llamador igual tiene
            // que enterarse para no quedarse esperando un aviso que no llega.
            if (alCerrarSinRegistrar != null) {
                alCerrarSinRegistrar.run();
            }
            return;
        }

        View vista = actividad.getLayoutInflater().inflate(R.layout.dialog_movimiento_stock, null);

        TextView tvStockActual = vista.findViewById(R.id.tvStockActualDialog);
        RadioGroup rgTipo = vista.findViewById(R.id.rgTipoMovimiento);
        RadioButton rbEntrada = vista.findViewById(R.id.rbEntrada);
        RadioButton rbSalida = vista.findViewById(R.id.rbSalida);
        View contenedorProveedor = vista.findViewById(R.id.contenedorProveedorMovimiento);
        AutoCompleteTextView selectorProveedor = vista.findViewById(R.id.spinnerProveedorMovimiento);
        final TextView tvCantidad = vista.findViewById(R.id.tvCantidadValor);
        ImageButton btnRestar = vista.findViewById(R.id.btnRestarCantidad);
        ImageButton btnSumar = vista.findViewById(R.id.btnSumarCantidad);
        TextInputEditText etDocumento = vista.findViewById(R.id.etDocumentoMovimiento);
        ChipGroup grupoMotivo = vista.findViewById(R.id.grupoMotivoMovimiento);
        final View tilMotivoOtro = vista.findViewById(R.id.tilMotivoOtro);
        TextInputEditText etMotivoOtro = vista.findViewById(R.id.etMotivoOtro);
        final TextView tvLabelMotivo = vista.findViewById(R.id.tvLabelMotivoMovimiento);

        tvStockActual.setText(actividad.getString(R.string.label_stock, producto.getStockActual()));

        // El proveedor solo tiene sentido en una entrada: en una salida la
        // mercancía sale del almacén y no la entrega nadie.
        final List<Proveedor> proveedoresMovimiento = proveedores != null ? proveedores : new ArrayList<>();
        poblarSelectorProveedor(actividad, selectorProveedor, proveedoresMovimiento);
        // El tipo puede venir elegido por la pantalla que abre el diálogo; si no,
        // se mantiene ENTRADA como opción por defecto.
        final boolean preseleccionSalida = tipoPreseleccionado == TipoMovimiento.SALIDA;
        rbEntrada.setChecked(!preseleccionSalida);
        rbSalida.setChecked(preseleccionSalida);
        contenedorProveedor.setVisibility(preseleccionSalida ? View.GONE : View.VISIBLE);
        rgTipo.setOnCheckedChangeListener((group, checkedId) ->
                contenedorProveedor.setVisibility(checkedId == R.id.rbSalida ? View.GONE : View.VISIBLE));

        // La cantidad vive en el texto del stepper: no hay campo que teclear y
        // el mínimo se aplica en cada cambio.
        final int[] cantidad = {CANTIDAD_MINIMA};
        fijarCantidad(tvCantidad, cantidad, CANTIDAD_MINIMA);
        btnRestar.setOnClickListener(v -> fijarCantidad(tvCantidad, cantidad, cantidad[0] - 1));
        btnSumar.setOnClickListener(v -> fijarCantidad(tvCantidad, cantidad, cantidad[0] + 1));
        fijarAtajoCantidad(vista, R.id.chipCantidad1, 1, tvCantidad, cantidad);
        fijarAtajoCantidad(vista, R.id.chipCantidad5, 5, tvCantidad, cantidad);
        fijarAtajoCantidad(vista, R.id.chipCantidad10, 10, tvCantidad, cantidad);
        fijarAtajoCantidad(vista, R.id.chipCantidad50, 50, tvCantidad, cantidad);

        // El texto libre de motivo solo aparece cuando se elige «Otro».
        grupoMotivo.setOnCheckedStateChangeListener((group, checkedIds) ->
                tilMotivoOtro.setVisibility(
                        group.getCheckedChipId() == R.id.chipMotivoOtro ? View.VISIBLE : View.GONE));

        final AlertDialog dialogo = new AlertDialog.Builder(actividad)
                .setTitle(actividad.getString(R.string.dialog_movimiento_titulo)
                        + ": " + producto.getNombre())
                .setView(vista)
                .setPositiveButton(R.string.btn_confirmar_movimiento, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        // Un solo lugar decide si el cierre fue con registro o sin él: la
        // pantalla que abrió el diálogo necesita saberlo para no quedarse
        // esperando (el escáner tiene la cámara en pausa hasta que vuelve).
        final boolean[] seGuardo = {false};
        if (alCerrarSinRegistrar != null) {
            dialogo.setOnDismissListener(d -> {
                if (!seGuardo[0]) {
                    alCerrarSinRegistrar.run();
                }
            });
        }

        dialogo.show();

        // Aceptar en verde y cancelar en rojo, como el resto de la app.
        Button aceptar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
        Button cancelar = dialogo.getButton(AlertDialog.BUTTON_NEGATIVE);
        aceptar.setTextColor(ContextCompat.getColor(actividad, R.color.primary));
        cancelar.setTextColor(ContextCompat.getColor(actividad, R.color.stock_critico));

        // El botón positivo se sobreescribe para poder validar sin cerrar el
        // diálogo: si el dato es inválido el usuario lo corrige ahí.
        aceptar.setOnClickListener(v -> {
            String documento = textoDe(etDocumento);
            int cantidadElegida = cantidadDelStepper(tvCantidad);

            if (cantidadElegida <= 0) {
                Toast.makeText(actividad, R.string.msg_cantidad_invalida, Toast.LENGTH_SHORT).show();
                return;
            }

            boolean esSalida = rbSalida.isChecked();
            if (esSalida && cantidadElegida > producto.getStockActual()) {
                Toast.makeText(actividad,
                        actividad.getString(R.string.msg_stock_insuficiente, producto.getStockActual()),
                        Toast.LENGTH_LONG).show();
                return;
            }

            String motivo = motivoElegido(grupoMotivo, etMotivoOtro);
            // Una salida sin motivo no es auditable: no se sabe si fue venta,
            // merma o devolución.
            if (esSalida && motivo.isEmpty()) {
                tvLabelMotivo.setError(actividad.getString(R.string.msg_motivo_requerido));
                return;
            }
            tvLabelMotivo.setError(null);

            TipoMovimiento tipo = esSalida ? TipoMovimiento.SALIDA : TipoMovimiento.ENTRADA;
            int idProveedor = esSalida ? 0 : idProveedorElegido(actividad, selectorProveedor, proveedoresMovimiento);

            String usuario = sesion != null ? sesion.getUsername() : null;
            if (TextUtils.isEmpty(usuario)) {
                usuario = actividad.getString(R.string.usuario_sin_sesion);
            }

            boolean registrado = productoDao.actualizarStock(
                    producto.getIdProducto(), cantidadElegida, tipo, usuario, idProveedor,
                    documento, motivo);

            if (registrado) {
                seGuardo[0] = true;
                Toast.makeText(actividad, R.string.msg_movimiento_ok, Toast.LENGTH_SHORT).show();
                dialogo.dismiss();
                if (callback != null) {
                    callback.alRegistrarMovimiento();
                }
            } else {
                // Salida mayor al stock disponible o error de escritura: el DAO
                // ya revirtió la transacción.
                Toast.makeText(actividad, R.string.msg_movimiento_error, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Ajusta el valor del stepper respetando el mínimo de uno. */
    private static void fijarCantidad(TextView tvCantidad, int[] cantidad, int nueva) {
        int valor = Math.max(CANTIDAD_MINIMA, nueva);
        cantidad[0] = valor;
        tvCantidad.setText(String.valueOf(valor));
        tvCantidad.setError(null);
    }

    /** Conecta un chip de atajo con un valor fijo del stepper. */
    private static void fijarAtajoCantidad(View vista, int idChip, final int valor,
                                           final TextView tvCantidad, final int[] cantidad) {
        Chip chip = vista.findViewById(idChip);
        if (chip != null) {
            chip.setOnClickListener(v -> fijarCantidad(tvCantidad, cantidad, valor));
        }
    }

    /**
     * Motivo elegido en los chips; «Otro» toma el texto libre.
     *
     * Se lee el texto del chip en vez de duplicar la tabla de motivos en código:
     * renombrar un chip cambia lo que queda en el historial sin tocar el DAO.
     */
    private static String motivoElegido(ChipGroup grupo, TextInputEditText etMotivoOtro) {
        int idElegido = grupo.getCheckedChipId();
        if (idElegido == View.NO_ID) {
            return "";
        }
        if (idElegido == R.id.chipMotivoOtro) {
            return textoDe(etMotivoOtro);
        }
        View chip = grupo.findViewById(idElegido);
        return chip instanceof Chip ? ((Chip) chip).getText().toString().trim() : "";
    }

    /**
     * Puebla el selector con los proveedores activos. La primera opción es
     * siempre "Sin proveedor": en una entrada el proveedor es opcional.
     */
    private static void poblarSelectorProveedor(AppCompatActivity actividad,
                                                AutoCompleteTextView selector,
                                                List<Proveedor> proveedores) {
        List<String> nombres = new ArrayList<>();
        nombres.add(actividad.getString(R.string.sin_proveedor));
        for (Proveedor proveedor : proveedores) {
            if (!TextUtils.isEmpty(proveedor.getRazonSocial())) {
                nombres.add(proveedor.getRazonSocial());
            }
        }
        ArrayAdapter<String> adaptador = new ArrayAdapter<>(
                actividad, android.R.layout.simple_list_item_1, nombres);
        selector.setAdapter(adaptador);
    }

    /**
     * Traduce el texto del selector al id del proveedor.
     *
     * El selector es un AutoCompleteTextView y no expone la posición elegida,
     * además de que el usuario puede escribir: se resuelve por el nombre
     * exacto contra la lista que se mostró, y cualquier texto libre que no
     * coincida equivale a "sin proveedor" en vez de inventar un id.
     */
    private static int idProveedorElegido(AppCompatActivity actividad,
                                          AutoCompleteTextView selector,
                                          List<Proveedor> proveedores) {
        String seleccion = selector.getText() != null ? selector.getText().toString().trim() : "";
        if (seleccion.isEmpty() || seleccion.equals(actividad.getString(R.string.sin_proveedor))) {
            return 0;
        }
        for (Proveedor proveedor : proveedores) {
            if (seleccion.equals(proveedor.getRazonSocial())) {
                return proveedor.getIdProveedor();
            }
        }
        return 0;
    }

    /** Cantidad actual del stepper. */
    public static int cantidadDelStepper(TextView tvCantidad) {
        return tvCantidad == null ? -1 : leerCantidad(tvCantidad.getText().toString());
    }

    /**
     * Convierte un texto a entero sin lanzar.
     *
     * La versión anterior hacía {@code Integer.parseInt} directo: escribir
     * "dos" o un número más largo que un int cerraba la app con
     * NumberFormatException. Un texto inválido devuelve -1 y el llamador lo
     * trata como cantidad inválida. Se conserva pública porque la validación
     * del stepper la reutiliza y los tests la siguen usando.
     */
    public static int leerCantidad(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(texto.trim());
        } catch (NumberFormatException cantidadNoNumerica) {
            return -1;
        }
    }

    /** Texto recortado del campo, o cadena vacía si está vacío. */
    private static String textoDe(TextInputEditText campo) {
        return campo != null && campo.getText() != null
                ? campo.getText().toString().trim() : "";
    }
}
