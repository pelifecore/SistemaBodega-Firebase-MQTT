package com.android.sistemabodegaappandroid;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.db.ProveedorDao;
import com.android.sistemabodegaappandroid.model.Movimiento;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.Proveedor;
import com.android.sistemabodegaappandroid.model.TipoMovimiento;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.android.sistemabodegaappandroid.ui.BarcodeScannerActivity;
import com.android.sistemabodegaappandroid.ui.InformesActivity;
import com.android.sistemabodegaappandroid.ui.MasActivity;
import com.android.sistemabodegaappandroid.ui.MovimientoStockDialog;
import com.android.sistemabodegaappandroid.ui.UbicacionEmpresaActivity;
import com.android.sistemabodegaappandroid.ui.admin.UserRoleAdminActivity;
import com.android.sistemabodegaappandroid.util.BarraInferior;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.android.sistemabodegaappandroid.util.Permisos;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Inicio de estado (UI v8).
 *
 * La pantalla ya no es una cuadrícula de accesos: responde «qué hago hoy».
 * Arriba la marca, después los productos bajo el mínimo, los movimientos del
 * día, las cifras del inventario y el aviso de calidad de datos. La navegación
 * vive en la barra inferior de cinco destinos, con el escáner al centro.
 *
 * Las cifras salen de la base por {@link ProductoDao}: no hay datos de ejemplo
 * ni totales calculados en el layout.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    /** Filas del inicio: tres productos a reponer y tres movimientos. */
    private static final int MAX_FILAS = 3;

    /** Formato del día de hoy, igual al que persiste {@link ProductoDao}. */
    private static final String FORMATO_DIA = "yyyy-MM-dd";

    /** Módulos de «Más» que abren una pantalla propia. */
    public static final String MODULO_PROVEEDORES = "proveedores";
    public static final String MODULO_CATEGORIAS = "categorias";
    public static final String MODULO_UBICACION = "ubicacion";
    public static final String MODULO_USUARIOS = "usuarios";

    private SessionManager sessionManager;
    private ProductoDao productoDao;
    private ProveedorDao proveedorDao;
    private DatabaseHelper dbHelper;

    /** Hilo único de precarga: abre la base y deja listas las consultas del escáner. */
    private final ExecutorService hiloPrecarga = Executors.newSingleThreadExecutor();

    /** Consultas del inicio: ningún SELECT en el hilo de UI. */
    private ConsultasInicio consultas;

    private TextView tvTituloReponer;
    private TextView tvReponerVacio;
    private TextView tvMovVacio;
    private TextView tvResumenConStock;
    private TextView tvResumenCritico;
    private TextView tvResumenTotal;
    private View avisoCalidadDatos;
    private TextView tvAvisoCalidad;

    private final View[] filasReponer = new View[MAX_FILAS];
    private final TextView[] tvReponerNombre = new TextView[MAX_FILAS];
    private final TextView[] tvReponerStock = new TextView[MAX_FILAS];

    /** Proveedores activos para el diálogo que abre una fila de «Reponer hoy». */
    private final List<Proveedor> proveedoresInventario = new ArrayList<>();

    private final View[] filasMovimiento = new View[MAX_FILAS];
    private final TextView[] tvMovIcono = new TextView[MAX_FILAS];
    private final TextView[] tvMovTitulo = new TextView[MAX_FILAS];
    private final TextView[] tvMovSub = new TextView[MAX_FILAS];
    private final TextView[] tvMovCantidad = new TextView[MAX_FILAS];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);

        // Verificar si el usuario está autenticado
        if (!sessionManager.isLoggedIn()) {
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Un solo lugar que aplica las areas seguras del sistema.
        EdgeToEdgeInsets.apply(this, findViewById(R.id.main));

        dbHelper = new DatabaseHelper(this);
        productoDao = new ProductoDao(dbHelper);
        proveedorDao = new ProveedorDao(dbHelper);
        consultas = new ConsultasInicio();

        enlazarVistas();
        conectarResumen(this);
        crearBotonesInventario();
        cargarInicio();
        precalentarEscaner();
    }

    /**
     * Deja la base abierta y las consultas del escáner en la caché del motor.
     *
     * Se reutiliza el mismo helper de la pantalla, no se abre otra conexión: el
     * trabajo ocurre en un hilo de fondo para que entrar al escáner luego no
     * pague la primera lectura ni el arranque de SQLite.
     */
    private void precalentarEscaner() {
        hiloPrecarga.execute(() -> {
            try {
                dbHelper.getReadableDatabase();
                // El DAO descarta cadenas vacías; este valor ficticio solo
                // calienta la misma consulta que usa el escáner.
                productoDao.getProductoByCodigoBarrasIncluyendoInactivos("__precarga__");
                proveedorDao.getAllProveedores();
            } catch (RuntimeException e) {
                Log.w("MainActivity", "No se pudo precalentar el escaner", e);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        hiloPrecarga.shutdownNow();
        if (consultas != null) {
            consultas.cerrar();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Al volver de productos o del escáner las cifras pueden haber cambiado:
        // el inicio se relee en cada regreso en vez de quedar congelado.
        if (productoDao != null && sessionManager != null && sessionManager.isLoggedIn()) {
            cargarInicio();
        }
    }

    /** Enlaza las filas repetidas del layout con sus arreglos de vistas. */
    private void enlazarVistas() {
        tvTituloReponer = findViewById(R.id.tvTituloReponer);
        tvReponerVacio = findViewById(R.id.tvReponerVacio);
        tvMovVacio = findViewById(R.id.tvMovVacio);
        tvResumenConStock = findViewById(R.id.tvResumenConStock);
        tvResumenCritico = findViewById(R.id.tvResumenCritico);
        tvResumenTotal = findViewById(R.id.tvResumenTotal);
        avisoCalidadDatos = findViewById(R.id.avisoCalidadDatos);
        tvAvisoCalidad = findViewById(R.id.tvAvisoCalidad);

        int[] idsFilaReponer = {R.id.filaReponer1, R.id.filaReponer2, R.id.filaReponer3};
        int[] idsNombreReponer = {R.id.tvReponerNombre1, R.id.tvReponerNombre2,
                R.id.tvReponerNombre3};
        int[] idsStockReponer = {R.id.tvReponerStock1, R.id.tvReponerStock2,
                R.id.tvReponerStock3};
        int[] idsFilaMovimiento = {R.id.filaMov1, R.id.filaMov2, R.id.filaMov3};
        int[] idsIconoMovimiento = {R.id.tvMovIcono1, R.id.tvMovIcono2, R.id.tvMovIcono3};
        int[] idsTituloMovimiento = {R.id.tvMovTitulo1, R.id.tvMovTitulo2, R.id.tvMovTitulo3};
        int[] idsSubMovimiento = {R.id.tvMovSub1, R.id.tvMovSub2, R.id.tvMovSub3};
        int[] idsCantidadMovimiento = {R.id.tvMovCantidad1, R.id.tvMovCantidad2,
                R.id.tvMovCantidad3};

        for (int i = 0; i < MAX_FILAS; i++) {
            filasReponer[i] = findViewById(idsFilaReponer[i]);
            tvReponerNombre[i] = findViewById(idsNombreReponer[i]);
            tvReponerStock[i] = findViewById(idsStockReponer[i]);
            filasMovimiento[i] = findViewById(idsFilaMovimiento[i]);
            tvMovIcono[i] = findViewById(idsIconoMovimiento[i]);
            tvMovTitulo[i] = findViewById(idsTituloMovimiento[i]);
            tvMovSub[i] = findViewById(idsSubMovimiento[i]);
            tvMovCantidad[i] = findViewById(idsCantidadMovimiento[i]);
        }
    }

    /**
     * Conecta la barra inferior con sus destinos.
     *
     * El enlace, el resaltado del destino activo, el estado sin permiso y la
     * vuelta al tope al re-tocar viven en {@link BarraInferior}: el inicio es
     * una pantalla más con la misma barra que las demás.
     *
     * Antes esta pantalla gobernaba la barra a mano (btnAdminProductos, que
     * abría ProductosActivity; btnAdminInformes) y ocultaba los destinos con
     * mostrarSegunPermiso(btnAdminProductos, Permisos.PRODUCTOS). Eso reordenaba
     * la barra según el rol; ahora BarraInferior.habilitar deshabilita el hueco
     * en su sitio y el permiso se evalúa una sola vez.
     */
    private void crearBotonesInventario() {
        BarraInferior.conectar(this, findViewById(R.id.main), BarraInferior.INICIO);
    }

    /**
     * Consulta si el rol en sesión tiene un permiso.
     *
     * Es estático porque lo consume la barra: la sesión se resuelve del
     * contexto de la propia vista y la tabla de permisos queda en un solo
     * lugar en vez de duplicarse por pantalla.
     */
    public static boolean tienePermiso(View vista, String permiso) {
        if (vista == null) {
            return false;
        }
        return new SessionManager(vista.getContext()).tienePermiso(permiso);
    }

    /**
     * Muestra u oculta una vista según los permisos del rol en sesión.
     *
     * Lo usan las filas de «Más», que sí desaparecen cuando el rol no tiene el
     * módulo. La barra inferior no oculta destinos: los deshabilita en su
     * hueco (ver {@link BarraInferior#habilitar}).
     */
    public static void mostrarSegunPermiso(View vista, String permiso) {
        if (vista == null) {
            return;
        }
        vista.setVisibility(tienePermiso(vista, permiso) ? View.VISIBLE : View.GONE);
    }

    /**
     * Filas de «Más» que dependen de un permiso.
     *
     * Se resuelven acá y no en MasActivity para que el inicio y «Más» compartan
     * la misma tabla de módulos; la ubicación de la empresa la ve cualquier
     * usuario con sesión.
     */
    public static void aplicarPermisosDeMas(View btnAdminUsersRoles, View btnAdminCategorias,
                                     View btnAdminProveedores, View btnUbicacionEmpresa) {
        mostrarSegunPermiso(btnAdminUsersRoles, Permisos.USUARIOS);
        mostrarSegunPermiso(btnAdminCategorias, Permisos.CATEGORIAS);
        mostrarSegunPermiso(btnAdminProveedores, Permisos.PROVEEDORES);
        if (btnUbicacionEmpresa != null) {
            btnUbicacionEmpresa.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Pantalla de cada módulo de «Más».
     *
     * La tabla vive junto a la de permisos para que agregar un módulo sea tocar
     * un solo archivo: el inicio decide quién lo ve y esta tabla, a dónde va.
     */
    public static Intent intentDeModulo(Context contexto, String modulo) {
        switch (modulo) {
            case MODULO_PROVEEDORES:
                return new Intent(contexto, ProveedoresActivity.class);
            case MODULO_CATEGORIAS:
                return new Intent(contexto, CategoriasActivity.class);
            case MODULO_UBICACION:
                return new Intent(contexto, UbicacionEmpresaActivity.class);
            case MODULO_USUARIOS:
                return new Intent(contexto, UserRoleAdminActivity.class);
            default:
                return null;
        }
    }

    /**
     * Lee el inventario y pinta las cuatro zonas del inicio.
     *
     * Los cuatro SELECT corren en el hilo de consultas: en el hilo de UI
     * congelaban la pantalla al volver de productos o al cerrar un diálogo.
     */
    private void cargarInicio() {
        if (productoDao == null || proveedorDao == null) {
            return;
        }
        consultas.pedir(() -> leerDatosInicio(productoDao, proveedorDao),
                datos -> runOnUiThread(() -> {
                    // La pantalla pudo cerrarse mientras se consultaba.
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    pintarInicio(datos);
                }));
    }

    /**
     * Instantánea del inicio: las cuatro consultas, ya fuera del hilo de UI.
     *
     * Es estático y recibe los DAO para que la prueba pueda contar en qué
     * hilo corre cada SELECT sin abrir la pantalla (la sesión va cifrada con
     * keystore y en la JVM no existe).
     */
    static DatosInicio leerDatosInicio(ProductoDao productos, ProveedorDao proveedores) {
        return new DatosInicio(productos.getAllProductos(), proveedores.getAllProveedores(),
                productos.getProductosStockBajo(),
                productos.getHistorialMovimientosGeneral(0, null));
    }

    /** Pinta con lo ya consultado; siempre en el hilo principal. */
    private void pintarInicio(DatosInicio datos) {
        List<Producto> productos = datos.productos;

        // Los proveedores se piden una vez por refresco: el diálogo de una fila
        // los necesita para la entrada y no debe consultar la base al abrirse.
        proveedoresInventario.clear();
        proveedoresInventario.addAll(datos.proveedores);

        int conStock = 0;
        int criticos = 0;
        int sinCosto = 0;
        for (Producto producto : productos) {
            if (producto.getStockActual() > producto.getStockMinimo()) {
                conStock++;
            } else if (producto.getStockActual() > 0) {
                criticos++;
            }
            if (producto.getPrecioCosto() <= 0) {
                sinCosto++;
            }
        }

        tvResumenConStock.setText(String.valueOf(conStock));
        tvResumenCritico.setText(String.valueOf(criticos));
        tvResumenTotal.setText(String.valueOf(productos.size()));

        pintarReponer(datos.bajoMinimo);
        pintarMovimientos(datos.movimientos);
        pintarAvisoCalidad(sinCosto);
    }

    /** Resultado de un refresco del inicio, leído entero en el hilo de consultas. */
    static final class DatosInicio {
        final List<Producto> productos;
        final List<Proveedor> proveedores;
        final List<Producto> bajoMinimo;
        final List<Movimiento> movimientos;

        DatosInicio(List<Producto> productos, List<Proveedor> proveedores,
                    List<Producto> bajoMinimo, List<Movimiento> movimientos) {
            this.productos = productos;
            this.proveedores = proveedores;
            this.bajoMinimo = bajoMinimo;
            this.movimientos = movimientos;
        }
    }

    /**
     * Consultas del inicio fuera del hilo principal.
     *
     * Mismo patrón que {@code InformesActivity.ConsultasInformes}: un hilo
     * propio ejecuta los SELECT y el Handler del hilo principal entrega el
     * resultado. Se separa de la Activity para poder probar el cambio de hilo
     * sin abrir la pantalla.
     */
    static final class ConsultasInicio {

        interface Consulta<T> {
            T ejecutar();
        }

        interface Entrega<T> {
            void entregar(T resultado);
        }

        private final ExecutorService hilo;
        private final Handler ui;
        private int turno;

        ConsultasInicio() {
            this(Executors.newSingleThreadExecutor(tarea -> {
                Thread hiloConsultas = new Thread(tarea, "inicio-db");
                hiloConsultas.setDaemon(true);
                return hiloConsultas;
            }), new Handler(Looper.getMainLooper()));
        }

        ConsultasInicio(ExecutorService hilo, Handler ui) {
            this.hilo = hilo;
            this.ui = ui;
        }

        /** Programa una consulta; gana la última pedida. */
        <T> void pedir(Consulta<T> consulta, Entrega<T> entrega) {
            // Pantalla ya cerrada: no se programa nada.
            if (hilo.isShutdown()) {
                return;
            }
            final int miTurno = ++turno;
            hilo.execute(() -> {
                final T resultado;
                try {
                    resultado = consulta.ejecutar();
                } catch (RuntimeException e) {
                    // Una consulta fallida no tumba la pantalla: se conserva lo
                    // último pintado.
                    Log.w(TAG, "Consulta del inicio fallida", e);
                    return;
                }
                ui.post(() -> {
                    if (miTurno == turno) {
                        entrega.entregar(resultado);
                    }
                });
            });
        }

        void cerrar() {
            hilo.shutdownNow();
        }
    }

    /** Pinta hasta tres productos bajo el mínimo; el resto vive en Productos. */
    private void pintarReponer(List<Producto> bajoMinimo) {
        tvTituloReponer.setText(getString(R.string.inicio_reponer_titulo, bajoMinimo.size()));

        int[] idsPastilla = {R.id.tvReponerPastilla1, R.id.tvReponerPastilla2,
                R.id.tvReponerPastilla3};
        for (int i = 0; i < MAX_FILAS; i++) {
            if (i < bajoMinimo.size()) {
                Producto producto = bajoMinimo.get(i);
                filasReponer[i].setVisibility(View.VISIBLE);
                tvReponerNombre[i].setText(producto.getNombre());
                tvReponerStock[i].setText(producto.getStockActual() == 1
                        ? getString(R.string.inicio_queda_una)
                        : getString(R.string.inicio_quedan_unidades, producto.getStockActual()));

                // La fila entera y la pastilla abren el movimiento del producto
                // de esa fila; la pastilla es un botón real, no una etiqueta.
                conectarFilaReponer(this, filasReponer[i], producto, proveedoresInventario,
                        productoDao, sessionManager, this::cargarInicio);
                conectarFilaReponer(this, findViewById(idsPastilla[i]), producto,
                        proveedoresInventario, productoDao, sessionManager, this::cargarInicio);
            } else {
                filasReponer[i].setVisibility(View.GONE);
            }
        }

        tvReponerVacio.setVisibility(bajoMinimo.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Conecta una fila de «Reponer hoy» con el diálogo de movimiento.
     *
     * Es estático para que la prueba pueda tocar la fila real del layout sin
     * levantar la pantalla completa: MainActivity depende del keystore para
     * abrir la sesión y eso no existe en la JVM.
     */
    static void conectarFilaReponer(final AppCompatActivity actividad, View objetivo,
                                    final Producto producto, final List<Proveedor> proveedores,
                                    final ProductoDao productoDao, final SessionManager sesion,
                                    final Runnable alRegistrar) {
        if (objetivo == null || producto == null) {
            return;
        }
        objetivo.setOnClickListener(v -> MovimientoStockDialog.mostrar(actividad, producto,
                proveedores, productoDao, sesion, null,
                alRegistrar != null ? alRegistrar::run : null, null));
    }

    /** Conecta una fila de «Movimientos de hoy» con la pestaña de historial. */
    static void conectarFilaMovimiento(final AppCompatActivity actividad, View fila) {
        if (fila == null) {
            return;
        }
        fila.setOnClickListener(v -> actividad.startActivity(intentHistorial(actividad)));
    }

    /** Intent del historial completo: la segunda pestaña de Informes. */
    static Intent intentHistorial(Context contexto) {
        Intent intent = new Intent(contexto, InformesActivity.class);
        // 0 es «Informe Stock» y 1 «Historial» (ver InformesActivity).
        intent.putExtra(InformesActivity.EXTRA_TAB, 1);
        return intent;
    }

    /** Las cifras accionables del resumen llevan al catálogo completo. */
    static void conectarResumen(final AppCompatActivity actividad) {
        View conStock = actividad.findViewById(R.id.resumenConStock);
        View total = actividad.findViewById(R.id.resumenTotal);
        if (conStock != null) {
            conStock.setOnClickListener(v -> abrirProductos(actividad));
        }
        if (total != null) {
            total.setOnClickListener(v -> abrirProductos(actividad));
        }
        // «Stock crítico» queda sin acción mientras el catálogo no tenga filtro
        // por estado: no se le pinta ripple ni se le da un rol de botón.
    }

    /** Abre el catálogo; las cifras del resumen lo usan como destino. */
    private static void abrirProductos(AppCompatActivity actividad) {
        actividad.startActivity(new Intent(actividad, ProductosActivity.class));
    }

    /** Pinta hasta tres movimientos de hoy; el historial completo está en Informes. */
    private void pintarMovimientos(List<Movimiento> historial) {
        List<Movimiento> deHoy = new ArrayList<>();
        String hoy = fechaDeHoy();
        for (Movimiento movimiento : historial) {
            if (movimiento.getFecha().startsWith(hoy)) {
                deHoy.add(movimiento);
                if (deHoy.size() == MAX_FILAS) {
                    break;
                }
            }
        }

        for (int i = 0; i < MAX_FILAS; i++) {
            if (i < deHoy.size()) {
                pintarMovimiento(i, deHoy.get(i));
                conectarFilaMovimiento(this, filasMovimiento[i]);
            } else {
                filasMovimiento[i].setVisibility(View.GONE);
            }
        }

        tvMovVacio.setVisibility(deHoy.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Entrada en verde con «+»; salida en rojo con «−», como el prototipo. */
    private void pintarMovimiento(int indice, Movimiento movimiento) {
        boolean entrada = TipoMovimiento.ENTRADA.getValor().equalsIgnoreCase(movimiento.getTipo());

        filasMovimiento[indice].setVisibility(View.VISIBLE);
        tvMovIcono[indice].setBackgroundResource(
                entrada ? R.drawable.fondo_circulo_entrada : R.drawable.fondo_circulo_salida);
        tvMovIcono[indice].setText(entrada ? R.string.signo_mas : R.string.signo_menos);

        String nombre = movimiento.getNombreProducto().isEmpty()
                ? getString(R.string.inicio_mov_producto_desconocido)
                : movimiento.getNombreProducto();
        tvMovTitulo[indice].setText(getString(
                entrada ? R.string.inicio_entrada_titulo : R.string.inicio_salida_titulo, nombre));

        tvMovSub[indice].setText(getString(R.string.inicio_mov_subtitulo,
                documentoLegible(movimiento), horaDe(movimiento.getFecha())));

        tvMovCantidad[indice].setText(getString(
                entrada ? R.string.inicio_cantidad_entrada : R.string.inicio_cantidad_salida,
                movimiento.getCantidad()));
        tvMovCantidad[indice].setTextColor(ContextCompat.getColor(this,
                entrada ? R.color.stock_ok : R.color.stock_critico));
    }

    /** Documento del movimiento; si no se informó, se dice explícitamente. */
    private String documentoLegible(Movimiento movimiento) {
        if (!movimiento.getDocumento().isEmpty()) {
            return movimiento.getDocumento();
        }
        if (!movimiento.getMotivo().isEmpty()) {
            return movimiento.getMotivo();
        }
        return getString(R.string.inicio_mov_sin_documento);
    }

    /** Hora «HH:mm» de una fecha persistida como «yyyy-MM-dd HH:mm:ss». */
    private String horaDe(String fecha) {
        return fecha.length() >= 16 ? fecha.substring(11, 16) : fecha;
    }

    /** Aviso de calidad de datos: solo si hay productos sin costo de compra. */
    private void pintarAvisoCalidad(int sinCosto) {
        if (sinCosto <= 0) {
            avisoCalidadDatos.setVisibility(View.GONE);
            return;
        }
        avisoCalidadDatos.setVisibility(View.VISIBLE);
        tvAvisoCalidad.setText(getResources()
                .getQuantityString(R.plurals.inicio_aviso_sin_costo, sinCosto, sinCosto));
    }

    /** Fecha de hoy en UTC, igual que la clave de orden del historial. */
    private String fechaDeHoy() {
        SimpleDateFormat formato = new SimpleDateFormat(FORMATO_DIA, Locale.US);
        formato.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formato.format(new Date());
    }
}
