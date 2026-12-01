package com.android.sistemabodegaappandroid.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.sistemabodegaappandroid.ProductoFormActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.model.Categoria;
import com.android.sistemabodegaappandroid.model.Movimiento;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.ui.adapter.InformeStockAdapter;
import com.android.sistemabodegaappandroid.ui.adapter.MovimientoGeneralAdapter;
import com.android.sistemabodegaappandroid.util.AccesoModulo;
import com.android.sistemabodegaappandroid.util.BarraInferior;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.android.sistemabodegaappandroid.util.Permisos;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Módulo de Informes de Stock y Consulta de Historial (CU-06 / RF-19 / RF-21 / RF-22).
 */
public class InformesActivity extends AppCompatActivity {

    private static final String TAG = "InformesActivity";

    /** El buscador escribe en cada tecla: se espera a que el usuario pare. */
    private static final long RETRASO_BUSQUEDA_MS = 250;

    private DatabaseHelper dbHelper;
    private ProductoDao productoDao;

    private InformeStockAdapter informeAdapter;
    private MovimientoGeneralAdapter movimientoAdapter;

    private TextView tvStatTotalProductos;
    private TextView tvStatStockBajo;
    private TextView tvStatSinStock;
    private TextView tvVacioInformes;
    private Spinner spinnerCategoria;
    private Spinner spinnerEstado;
    private TextInputEditText etBuscar;
    private TabLayout tabLayout;
    private RecyclerView rvInformes;
    private MaterialButton btnExportar;
    // Filtros y contadores que solo tienen sentido en el informe de stock: el
    // historial se filtra por producto, no por categoría ni por estado.
    private View filaFiltrosStock;
    private View containerResumenInformes;
    private View filaFiltroHistorial;
    private Spinner spinnerTipoHistorial;

    private final List<Categoria> listaCategorias = new ArrayList<>();
    private ArrayAdapter<String> adapterCategorias;
    private int idCategoriaSeleccionada = 0;
    private String estadoSeleccionado = "TODOS";
    private String tipoHistorial = "TODOS";
    private int tabActual = 0; // 0: Informe Stock, 1: Historial

    /** Consultas de la pantalla: SELECT en un hilo propio, resultado en el de UI. */
    private ConsultasInformes consultas;

    /** Pestaña a abrir al entrar (0 stock, 1 historial). La barra no lo usa. */
    public static final String EXTRA_TAB = "extra_tab";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Guard de permisos RF-27
        if (!AccesoModulo.permitido(this, Permisos.INFORMES)) {
            return;
        }

        setContentView(R.layout.activity_informes);
        EdgeToEdgeInsets.apply(this, findViewById(R.id.rootInformes));

        // Barra inferior compartida, con «Informes» como destino activo.
        BarraInferior.conectar(this, findViewById(R.id.rootInformes), BarraInferior.INFORMES);

        dbHelper = new DatabaseHelper(this);
        productoDao = new ProductoDao(dbHelper);
        consultas = new ConsultasInformes();

        // Informes es raíz: sin flecha de subida. La salida es la barra inferior.
        // La pestaña de historial se abre por EXTRA_TAB, no por la barra.

        tvStatTotalProductos = findViewById(R.id.tvStatTotalProductos);
        tvStatStockBajo = findViewById(R.id.tvStatStockBajo);
        tvStatSinStock = findViewById(R.id.tvStatSinStock);
        tvVacioInformes = findViewById(R.id.tvVacioInformes);
        spinnerCategoria = findViewById(R.id.spinnerCategoriaInforme);
        spinnerEstado = findViewById(R.id.spinnerEstadoInforme);
        etBuscar = findViewById(R.id.etBuscarInforme);
        tabLayout = findViewById(R.id.tabLayoutInformes);
        rvInformes = findViewById(R.id.rvInformes);
        btnExportar = findViewById(R.id.btnExportarInforme);
        filaFiltrosStock = findViewById(R.id.filaFiltrosStock);
        filaFiltroHistorial = findViewById(R.id.filaFiltroHistorial);
        spinnerTipoHistorial = findViewById(R.id.spinnerTipoHistorial);
        containerResumenInformes = findViewById(R.id.containerResumenInformes);

        informeAdapter = new InformeStockAdapter(producto -> {
            Intent intent = new Intent(InformesActivity.this, ProductoFormActivity.class);
            intent.putExtra(ProductoFormActivity.EXTRA_ID_PRODUCTO, producto.getIdProducto());
            startActivity(intent);
        });
        movimientoAdapter = new MovimientoGeneralAdapter();

        rvInformes.setLayoutManager(new LinearLayoutManager(this));
        rvInformes.setAdapter(informeAdapter);

        configurarSpinners();
        configurarBuscadorYTabs();

        // Otro flujo puede pedir el historial; el listener deja la vista lista.
        int tabPedido = getIntent().getIntExtra(EXTRA_TAB, 0);
        if (tabPedido > 0 && tabPedido < tabLayout.getTabCount()) {
            tabLayout.selectTab(tabLayout.getTabAt(tabPedido));
        }

        btnExportar.setOnClickListener(v -> exportarInformeDialog());
    }

    private void configurarSpinners() {
        // Las categorías se leen de la base en el hilo de consultas: la pantalla
        // se arma con «Todas» y la lista real llega al hilo principal.
        listaCategorias.clear();
        listaCategorias.add(new Categoria(0, getString(R.string.filter_categoria_todas), "", 1));

        List<String> nombresCat = new ArrayList<>();
        for (Categoria c : listaCategorias) {
            nombresCat.add(c.getNombreCategoria());
        }

        adapterCategorias = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, nombresCat);
        adapterCategorias.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCategoria.setAdapter(adapterCategorias);

        spinnerCategoria.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < listaCategorias.size()) {
                    idCategoriaSeleccionada = listaCategorias.get(position).getIdCategoria();
                    actualizarVistaActual();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        consultas.pedir(0, () -> dbHelper.getCategoriasActivas(), this::aplicarCategorias);

        // Cargar estados de stock
        String[] estados = {
                getString(R.string.filter_estado_todos),
                getString(R.string.filter_estado_ok),
                getString(R.string.filter_estado_bajo),
                getString(R.string.filter_estado_sin_stock)
        };
        ArrayAdapter<String> adapterEst = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, estados);
        adapterEst.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEstado.setAdapter(adapterEst);

        spinnerEstado.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                switch (position) {
                    case 1: estadoSeleccionado = "OK"; break;
                    case 2: estadoSeleccionado = "BAJO"; break;
                    case 3: estadoSeleccionado = "SIN_STOCK"; break;
                    default: estadoSeleccionado = "TODOS"; break;
                }
                actualizarVistaActual();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Tipo de movimiento: el dueño necesita separar lo que entró de lo que salió.
        String[] tipos = {
                getString(R.string.filter_tipo_todos),
                getString(R.string.filter_tipo_entrada),
                getString(R.string.filter_tipo_salida)
        };
        ArrayAdapter<String> adapterTipo = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, tipos);
        adapterTipo.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipoHistorial.setAdapter(adapterTipo);
        spinnerTipoHistorial.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                switch (position) {
                    case 1: tipoHistorial = "ENTRADA"; break;
                    case 2: tipoHistorial = "SALIDA"; break;
                    default: tipoHistorial = "TODOS"; break;
                }
                actualizarVistaActual();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    /** Completa el combo de categorías cuando la consulta vuelve al hilo de UI. */
    private void aplicarCategorias(List<Categoria> activas) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        listaCategorias.clear();
        listaCategorias.add(new Categoria(0, getString(R.string.filter_categoria_todas), "", 1));
        if (activas != null) {
            listaCategorias.addAll(activas);
        }

        adapterCategorias.clear();
        for (Categoria c : listaCategorias) {
            adapterCategorias.add(c.getNombreCategoria());
        }
        adapterCategorias.notifyDataSetChanged();
    }

    private void configurarBuscadorYTabs() {
        etBuscar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                // Cada tecla cancela la búsqueda pendiente y reprograma la nueva.
                solicitarCarga(RETRASO_BUSQUEDA_MS);
            }
        });

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                tabActual = tab.getPosition();
                boolean esInformeStock = tabActual == 0;
                if (esInformeStock) {
                    rvInformes.setAdapter(informeAdapter);
                } else {
                    rvInformes.setAdapter(movimientoAdapter);
                }
                btnExportar.setVisibility(esInformeStock ? View.VISIBLE : View.GONE);
                // El estado del stock y la categoría no filtran un movimiento:
                // si se dejan a la vista, elegir "Stock bajo" vaciaba el
                // historial porque ese texto viajaba como tipo de movimiento.
                filaFiltrosStock.setVisibility(esInformeStock ? View.VISIBLE : View.GONE);
                filaFiltroHistorial.setVisibility(esInformeStock ? View.GONE : View.VISIBLE);
                containerResumenInformes.setVisibility(esInformeStock ? View.VISIBLE : View.GONE);
                actualizarVistaActual();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void actualizarVistaActual() {
        solicitarCarga(0);
    }

    /**
     * Pide los datos de la pestaña actual. El SELECT corre en {@link #consultas}
     * y el resultado se aplica en el hilo principal.
     *
     * @param retrasoMs 0 para spinners, tabuladores y onResume; 250 para el buscador.
     */
    private void solicitarCarga(long retrasoMs) {
        if (consultas == null || productoDao == null) {
            return;
        }

        final int tab = tabActual;
        final int categoria = idCategoriaSeleccionada;
        final String estado = estadoSeleccionado;
        final String tipo = tipoHistorial;
        final String busqueda = textoBuscador();

        if (tab == 0) {
            consultas.pedir(retrasoMs,
                    () -> productoDao.getInformeProductos(categoria, estado, busqueda),
                    productos -> {
                        if (tabActual == 0) {
                            aplicarInformeStock(productos);
                        }
                    });
        } else {
            consultas.pedir(retrasoMs,
                    () -> productoDao.getHistorialMovimientosGeneral(0, tipo, busqueda),
                    movimientos -> {
                        if (tabActual == 1) {
                            aplicarHistorialMovimientos(movimientos);
                        }
                    });
        }
    }

    private String textoBuscador() {
        return etBuscar.getText() != null ? etBuscar.getText().toString() : "";
    }

    private void aplicarInformeStock(List<Producto> productos) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        informeAdapter.updateData(productos);

        // Calcular métricas
        int totalProductos = productos.size();
        int stockBajoCount = 0;
        int sinStockCount = 0;

        for (Producto p : productos) {
            if (p.getStockActual() <= 0) {
                sinStockCount++;
            } else if (p.getStockActual() <= p.getStockMinimo()) {
                stockBajoCount++;
            }
        }

        tvStatTotalProductos.setText(String.valueOf(totalProductos));
        tvStatStockBajo.setText(String.valueOf(stockBajoCount));
        tvStatSinStock.setText(String.valueOf(sinStockCount));

        boolean vacio = productos.isEmpty();
        tvVacioInformes.setVisibility(vacio ? View.VISIBLE : View.GONE);
        if (vacio) {
            tvVacioInformes.setText(R.string.empty_informes);
        }
    }

    private void aplicarHistorialMovimientos(List<Movimiento> movimientos) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        // Se filtra por el texto del buscador (nombre o SKU) y nunca por el
        // estado del stock: ese combo era el que dejaba la lista vacía.
        movimientoAdapter.updateData(movimientos);

        boolean vacio = movimientos.isEmpty();
        tvVacioInformes.setVisibility(vacio ? View.VISIBLE : View.GONE);
        if (vacio) {
            tvVacioInformes.setText(R.string.empty_historial_general);
        }
    }

    private void exportarInformeDialog() {
        // El informe se arma en el hilo de consultas y el diálogo se abre después.
        consultas.pedir(0,
                () -> productoDao.getInformeProductos(idCategoriaSeleccionada,
                        estadoSeleccionado, textoBuscador()),
                this::mostrarDialogoExportacion);
    }

    private void mostrarDialogoExportacion(List<Producto> productos) {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        StringBuilder reporte = new StringBuilder();
        reporte.append("=== INFORME DE STOCK - BODEGA EXPRESS ===\n");
        reporte.append("Total productos listados: ").append(productos.size()).append("\n\n");

        for (Producto p : productos) {
            String estado = p.getStockActual() <= 0 ? "[SIN STOCK]" :
                    (p.getStockActual() <= p.getStockMinimo() ? "[STOCK BAJO]" : "[DISPONIBLE]");
            reporte.append(p.getNombre())
                   .append(" (SKU: ").append(p.getSkuCodigo()).append(") ")
                   .append(estado)
                   .append("\n  Stock Actual: ").append(p.getStockActual())
                   .append(" | Stock Mínimo: ").append(p.getStockMinimo())
                   .append("\n\n");
        }

        String textoFinal = reporte.toString();

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reporte_exportado_titulo)
                .setMessage(R.string.reporte_exportado_mensaje)
                .setPositiveButton("Compartir / Exportar", (dialog, which) -> {
                    Intent sendIntent = new Intent();
                    sendIntent.setAction(Intent.ACTION_SEND);
                    sendIntent.putExtra(Intent.EXTRA_TEXT, textoFinal);
                    sendIntent.setType("text/plain");
                    Intent shareIntent = Intent.createChooser(sendIntent, "Exportar Informe de Stock");
                    startActivity(shareIntent);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarVistaActual();
    }

    @Override
    protected void onDestroy() {
        // El hilo vive con la pantalla: no queda nada corriendo al salir.
        if (consultas != null) {
            consultas.cerrar();
            consultas = null;
        }
        super.onDestroy();
    }

    /**
     * Consultas de la pantalla fuera del hilo principal.
     *
     * Un solo hilo de fondo ejecuta el SELECT y el Handler del hilo principal
     * entrega el resultado (equivalente a runOnUiThread). {@code pedir} cancela
     * la espera anterior: el buscador no dispara una consulta por tecla. Se
     * separa de la Activity para poder probar el cambio de hilo y el debounce
     * sin abrir la pantalla (la sesión cifrada no existe en la JVM).
     */
    public static final class ConsultasInformes {

        public interface Consulta<T> {
            T ejecutar();
        }

        public interface Entrega<T> {
            void entregar(T resultado);
        }

        private final ExecutorService hilo;
        private final Handler ui;
        private Runnable enEspera;
        private int turno;

        public ConsultasInformes() {
            this(Executors.newSingleThreadExecutor(tarea -> {
                Thread hiloConsultas = new Thread(tarea, "informes-db");
                hiloConsultas.setDaemon(true);
                return hiloConsultas;
            }), new Handler(Looper.getMainLooper()));
        }

        ConsultasInformes(ExecutorService hilo, Handler ui) {
            this.hilo = hilo;
            this.ui = ui;
        }

        /** Programa una consulta; el retraso es el debounce del buscador. */
        public <T> void pedir(long retrasoMs, Consulta<T> consulta, Entrega<T> entrega) {
            cancelarEspera();
            final int miTurno = ++turno;

            Runnable trabajo = () -> {
                final T resultado;
                try {
                    resultado = consulta.ejecutar();
                } catch (RuntimeException e) {
                    // Una consulta fallida no debe tumbar la pantalla; se
                    // descarta y la vista conserva lo último que mostró.
                    Log.w(TAG, "Consulta de informes fallida", e);
                    return;
                }
                ui.post(() -> {
                    if (miTurno == turno) {
                        entrega.entregar(resultado);
                    }
                });
            };

            if (retrasoMs > 0) {
                enEspera = () -> hilo.execute(trabajo);
                ui.postDelayed(enEspera, retrasoMs);
            } else {
                hilo.execute(trabajo);
            }
        }

        public void cerrar() {
            cancelarEspera();
            hilo.shutdownNow();
        }

        private void cancelarEspera() {
            if (enEspera != null) {
                ui.removeCallbacks(enEspera);
                enEspera = null;
            }
        }
    }
}
