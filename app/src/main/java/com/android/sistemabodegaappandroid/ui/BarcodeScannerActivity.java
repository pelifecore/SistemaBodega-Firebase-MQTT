package com.android.sistemabodegaappandroid.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.android.sistemabodegaappandroid.ProductoFormActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.db.ProveedorDao;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.Proveedor;
import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.android.sistemabodegaappandroid.util.AccesoModulo;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.android.sistemabodegaappandroid.util.Permisos;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Escáner de Código de Barras utilizando la Cámara Android (CU-07 / RF-20).
 * Maneja solicitud de permisos en runtime y flujos alternativos (código desconocido / inactivo).
 */
public class BarcodeScannerActivity extends AppCompatActivity {

    private static final String TAG = "BarcodeScanner";

    public static final String EXTRA_RESULT_PRODUCTO_ID = "extra_producto_id";
    /** Modo captura: el escáner devuelve el código leído en vez de buscar el producto. */
    public static final String EXTRA_MODO_CAPTURA = "extra_modo_captura";
    public static final String EXTRA_RESULT_CODIGO = "extra_resultado_codigo";

    private boolean modoCaptura;

    private DatabaseHelper dbHelper;
    private ProductoDao productoDao;
    private ProveedorDao proveedorDao;
    private SessionManager sessionManager;

    private TextInputEditText etCodigoManual;
    private TextInputLayout tilCodigoSimulado;
    private DecoratedBarcodeView barcodeView;
    // La cámara decodifica en continuo: sin esta bandera el mismo código abriría
    // la hoja dos veces mientras la primera sigue en pantalla.
    private boolean codigoEnProceso;
    // La cámara se configura una sola vez: al volver a la pantalla solo se
    // reanuda la vista previa, nunca se reinicializa el decodificador.
    private boolean camaraLista;
    private boolean camaraPausada;
    // Un único hilo para todas las consultas: ni el producto ni los proveedores
    // bloquean el hilo principal, y no se crea un hilo por toque.
    private final ExecutorService hiloConsultas = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    reanudarEscaneo();
                } else {
                    // Flujo alternativo 3a: permiso denegado, se ofrece búsqueda manual
                    Toast.makeText(this, R.string.msg_permiso_camara_denegado, Toast.LENGTH_LONG).show();
                    focarBusquedaManual();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Guard de permisos RF-27
        if (!AccesoModulo.permitido(this, Permisos.PRODUCTOS)) {
            return;
        }

        setContentView(R.layout.activity_barcode_scanner);
        EdgeToEdgeInsets.apply(this, findViewById(R.id.rootBarcodeScanner));

        dbHelper = new DatabaseHelper(this);
        productoDao = new ProductoDao(dbHelper);
        proveedorDao = new ProveedorDao(dbHelper);
        sessionManager = new SessionManager(this);
        modoCaptura = getIntent().getBooleanExtra(EXTRA_MODO_CAPTURA, false);

        MaterialToolbar toolbar = findViewById(R.id.toolbarBarcodeScanner);
        if (toolbar != null) {
            toolbar.setNavigationOnClickListener(v -> finish());
        }

        // Salida inferior para el pulgar: cierra con el mismo finish() que la
        // flecha de la toolbar, que se conserva.
        findViewById(R.id.btnSalirEscaner).setOnClickListener(v -> finish());

        etCodigoManual = findViewById(R.id.etCodigoManual);
        tilCodigoSimulado = findViewById(R.id.tilCodigoSimulado);
        barcodeView = findViewById(R.id.barcodeView);

        tilCodigoSimulado.setEndIconOnClickListener(v -> procesarCodigo(etCodigoManual.getText() != null ? etCodigoManual.getText().toString() : ""));

        etCodigoManual.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                procesarCodigo(etCodigoManual.getText() != null ? etCodigoManual.getText().toString() : "");
                return true;
            }
            return false;
        });

        verificarYPedirPermisoCamara();
    }

    private void verificarYPedirPermisoCamara() {
        // Con el permiso ya concedido no se hace nada: onResume enciende la
        // cámara, así evitamos abrirla dos veces en el primer arranque.
        if (tienePermisoCamara()) {
            return;
        }
        requestPermissionLauncher.launch(Manifest.permission.CAMERA);
    }

    /**
     * Arranca la vista previa y la lectura continua (RF-20 / CU-07).
     *
     * DecoratedBarcodeView se encarga del preview y del decodificador; acá solo
     * se reacciona al primer código leído. Si el permiso falta no se llama a
     * resume(): abrir la cámara sin permiso lanza SecurityException.
     */
    private void iniciarCamara() {
        if (barcodeView == null || !tienePermisoCamara()) {
            return;
        }
        if (!camaraLista) {
            // El estado propio de la librería aparece en inglés y compite con la
            // instrucción en español que ya está en el layout.
            TextView estadoLibreria = barcodeView.getStatusView();
            if (estadoLibreria != null) {
                estadoLibreria.setVisibility(View.GONE);
            }
            barcodeView.decodeContinuous(new BarcodeCallback() {
                @Override
                public void barcodeResult(BarcodeResult result) {
                    if (result == null || result.getText() == null || codigoEnProceso) {
                        return;
                    }
                    codigoEnProceso = true;
                    // Sin pause(): la cámara sigue viva y decodificando detrás
                    // de la hoja; al cerrarla el siguiente código entra al
                    // instante, sin reinicializar el preview.
                    if (modoCaptura) {
                        // El formulario de producto solo quiere el texto leído.
                        devolverCodigo(result.getText());
                        return;
                    }
                    procesarCodigo(result.getText());
                }
            });
            camaraLista = true;
            camaraPausada = false;
            barcodeView.resume();
            return;
        }
        // Ya configurada: si la pantalla volvió de segundo plano se reanuda la
        // vista previa; el decodificador conserva modo y callback.
        if (camaraPausada) {
            camaraPausada = false;
            barcodeView.resume();
        }
    }

    /** Devuelve el código leído a quien abrió el escáner en modo captura. */
    private void devolverCodigo(String codigo) {
        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT_CODIGO, codigo == null ? "" : codigo.trim());
        setResult(RESULT_OK, data);
        finish();
    }

    /** Vuelve a escuchar la cámara después de cerrar el resultado o el aviso. */
    private void reanudarEscaneo() {
        codigoEnProceso = false;
        iniciarCamara();
    }

    private boolean tienePermisoCamara() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Al volver de la pantalla de producto (o de segundo plano) la cámara se
        // reactiva; si el permiso se revocó en Ajustes, queda el campo manual.
        reanudarEscaneo();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Solo se apaga lo que estaba encendido; al volver, onResume reanuda
        // esa misma cámara en vez de recrearla.
        if (barcodeView != null && camaraLista) {
            camaraPausada = true;
            barcodeView.pause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // El hilo único de consultas vive con la pantalla: se corta al salir.
        hiloConsultas.shutdownNow();
    }

    private void focarBusquedaManual() {
        if (etCodigoManual != null) {
            etCodigoManual.requestFocus();
        }
    }

    /** CU-07 Flujo principal y alternativos de consulta por código de barras. */
    private void procesarCodigo(String codigo) {
        if (codigo == null || codigo.trim().isEmpty()) {
            Toast.makeText(this, R.string.msg_codigo_invalido, Toast.LENGTH_SHORT).show();
            return;
        }
        if (productoDao == null) {
            return;
        }

        final String codigoLimpio = codigo.trim();
        // La consulta va al hilo único: con la cámara corriendo, un SELECT en el
        // hilo principal se siente como un tirón en la vista previa.
        codigoEnProceso = true;
        hiloConsultas.execute(() -> {
            final Producto producto;
            try {
                producto = productoDao.getProductoByCodigoBarrasIncluyendoInactivos(codigoLimpio);
            } catch (RuntimeException e) {
                Log.w(TAG, "No se pudo consultar el codigo " + codigoLimpio, e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, R.string.msg_consulta_producto_error, Toast.LENGTH_LONG).show();
                    reanudarEscaneo();
                });
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mostrarResultado(producto);
            });
        });
    }

    /** Abre el flujo que corresponde al producto leído, ya fuera del hilo de E/S. */
    private void mostrarResultado(Producto productoInactivo) {
        if (productoInactivo == null) {
            // Flujo alternativo: Código no registrado
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Producto no encontrado")
                    .setMessage(R.string.msg_codigo_no_encontrado)
                    .setPositiveButton(R.string.aceptar, null)
                    .setOnDismissListener(dialogo -> reanudarEscaneo())
                    .show();
            return;
        }

        if (productoInactivo.getActivo() == 0) {
            // Flujo alternativo: Producto deshabilitado
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Producto Deshabilitado")
                    .setMessage(R.string.msg_producto_inactivo_escaneado)
                    .setPositiveButton(R.string.aceptar, null)
                    .setOnDismissListener(dialogo -> reanudarEscaneo())
                    .show();
            return;
        }

        // Flujo principal: Producto activo encontrado
        mostrarResultadoProducto(productoInactivo);
    }

    private void mostrarResultadoProducto(Producto producto) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_producto_escaneado, null);
        dialog.setContentView(dialogView);

        TextView tvNombre = dialogView.findViewById(R.id.tvEscaneadoNombre);
        TextView tvSku = dialogView.findViewById(R.id.tvEscaneadoSku);
        TextView tvCategoria = dialogView.findViewById(R.id.tvEscaneadoCategoria);
        TextView tvStock = dialogView.findViewById(R.id.tvEscaneadoStock);

        MaterialButton btnEntrada = dialogView.findViewById(R.id.btnEscaneadoEntrada);
        MaterialButton btnSalida = dialogView.findViewById(R.id.btnEscaneadoSalida);
        MaterialButton btnDetalle = dialogView.findViewById(R.id.btnEscaneadoVerDetalle);
        MaterialButton btnCerrar = dialogView.findViewById(R.id.btnEscaneadoCerrar);

        tvNombre.setText(producto.getNombre());
        tvSku.setText(getString(R.string.label_sku, producto.getSkuCodigo()) + " · Código: " + (producto.getCodigoBarras() != null ? producto.getCodigoBarras() : "-"));
        tvCategoria.setText(getString(R.string.label_categoria, producto.getNombreCategoria() != null ? producto.getNombreCategoria() : getString(R.string.sin_categoria)));
        tvStock.setText("Stock Actual: " + producto.getStockActual() + " (Mínimo: " + producto.getStockMinimo() + ")");

        // Entrada y Salida registran el movimiento sin cerrar el escáner; Ver
        // detalle sigue abriendo el formulario del producto.
        final boolean[] accionElegida = {false};
        View.OnClickListener registrar = v -> {
            accionElegida[0] = true;
            dialog.dismiss();
            abrirMovimiento(producto, tipoDeMovimiento(v.getId()));
        };
        btnEntrada.setOnClickListener(registrar);
        btnSalida.setOnClickListener(registrar);

        btnDetalle.setOnClickListener(v -> {
            accionElegida[0] = true;
            dialog.dismiss();
            abrirFormularioYFinalizar(producto.getIdProducto());
        });

        // Seguir escaneando: cierra sin marcar acción elegida; el
        // OnDismissListener de abajo reanuda la cámara.
        btnCerrar.setOnClickListener(v -> dialog.dismiss());

        // Si se cierra sin elegir, se vuelve a escuchar la cámara. Con un
        // movimiento en curso queda en pausa hasta que se registre.
        dialog.setOnDismissListener(d -> {
            if (!accionElegida[0]) {
                reanudarEscaneo();
            }
        });

        dialog.show();
    }

    /**
     * Abre el diálogo de movimiento con el tipo ya elegido.
     *
     * Al guardar se avisa y se reanuda el escaneo en vez de cerrar la pantalla:
     * el escáner queda listo para el siguiente producto. Los proveedores se
     * consultan fuera del hilo principal, igual que en el listado.
     */
    private void abrirMovimiento(final Producto producto, final TipoMovimiento tipo) {
        // Mismo hilo único que la búsqueda por código: no se abre uno por toque.
        hiloConsultas.execute(() -> {
            final List<Proveedor> proveedores;
            try {
                proveedores = proveedorDao.getAllProveedores();
            } catch (RuntimeException e) {
                // Sin la lista no hay movimiento posible, pero la camara no
                // puede quedar apagada: se avisa y se vuelve a leer.
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, R.string.msg_movimiento_error, Toast.LENGTH_LONG).show();
                    reanudarEscaneo();
                });
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                MovimientoStockDialog.mostrar(this, producto, proveedores, productoDao,
                        sessionManager, tipo, () -> {
                            Toast.makeText(this,
                                    getString(R.string.msg_movimiento_escaneado_ok, producto.getNombre()),
                                    Toast.LENGTH_SHORT).show();
                            reanudarEscaneo();
                        },
                        // Cancelar también devuelve el control: la cámara quedó
                        // en pausa y sin esto la pantalla se quedaba muerta.
                        this::reanudarEscaneo);
            });
        });
    }

    /**
     * Tipo de movimiento que corresponde a cada botón del panel del producto.
     * null cuando el botón no registra stock (Ver detalle).
     */
    public static TipoMovimiento tipoDeMovimiento(int idBoton) {
        if (idBoton == R.id.btnEscaneadoEntrada) {
            return TipoMovimiento.ENTRADA;
        }
        if (idBoton == R.id.btnEscaneadoSalida) {
            return TipoMovimiento.SALIDA;
        }
        return null;
    }

    private void abrirFormularioYFinalizar(int idProducto) {
        Intent intent = new Intent(this, ProductoFormActivity.class);
        intent.putExtra(ProductoFormActivity.EXTRA_ID_PRODUCTO, idProducto);
        startActivity(intent);
        finish();
    }
}
