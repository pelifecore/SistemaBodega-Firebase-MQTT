package com.android.sistemabodegaappandroid.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.sistemabodegaappandroid.ProductoFormActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.model.Categoria;
import com.android.sistemabodegaappandroid.model.Movimiento;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.android.sistemabodegaappandroid.ui.adapter.InformeStockAdapter;
import com.android.sistemabodegaappandroid.ui.adapter.MovimientoGeneralAdapter;
import com.android.sistemabodegaappandroid.util.AccesoModulo;
import com.android.sistemabodegaappandroid.util.BarraInferior;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.android.sistemabodegaappandroid.util.Permisos;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Módulo de Informes de Stock y Consulta de Historial (CU-06 / RF-19 / RF-21 / RF-22).
 */
public class InformesActivity extends AppCompatActivity {

    public static final String EXTRA_TAB = "extra_tab";

    private DatabaseHelper dbHelper;
    private ProductoDao productoDao;
    private ConsultasInformes consultas;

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
    private int idCategoriaSeleccionada = 0;
    private String estadoSeleccionado = "TODOS";
    private String tipoHistorial = "TODOS";
    private int tabActual = 0; // 0: Informe Stock, 1: Historial

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Guard de permisos RF-27
        if (!AccesoModulo.permitido(this, Permisos.INFORMES)) {
            return;
        }

        setContentView(R.layout.activity_informes);
        EdgeToEdgeInsets.apply(this, findViewById(R.id.rootInformes));

        dbHelper = new DatabaseHelper(this);
        productoDao = new ProductoDao(dbHelper);
        consultas = new ConsultasInformes();

        BarraInferior.conectar(this, findViewById(R.id.rootInformes), BarraInferior.INFORMES);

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

        int tabInicial = getIntent() != null ? getIntent().getIntExtra(EXTRA_TAB, 0) : 0;
        if (tabInicial > 0 && tabLayout != null) {
            TabLayout.Tab tab = tabLayout.getTabAt(tabInicial);
            if (tab != null) {
                tab.select();
            }
        }

        btnExportar.setOnClickListener(v -> exportarInformeDialog());
    }

    private void configurarSpinners() {
        // Cargar categorías
        listaCategorias.clear();
        Categoria todas = new Categoria(0, getString(R.string.filter_categoria_todas), "", 1);
        listaCategorias.add(todas);
        listaCategorias.addAll(dbHelper.getCategoriasActivas());

        List<String> nombresCat = new ArrayList<>();
        for (Categoria c : listaCategorias) {
            nombresCat.add(c.getNombreCategoria());
        }

        ArrayAdapter<String> adapterCat = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, nombresCat);
        adapterCat.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCategoria.setAdapter(adapterCat);

        spinnerCategoria.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                idCategoriaSeleccionada = listaCategorias.get(position).getIdCategoria();
                actualizarVistaActual();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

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

    private void configurarBuscadorYTabs() {
        etBuscar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                actualizarVistaActual(250);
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
                actualizarVistaActual(0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void actualizarVistaActual() {
        actualizarVistaActual(0);
    }

    private void actualizarVistaActual(long debounceMs) {
        if (tabActual == 0) {
            cargarInformeStock(debounceMs);
        } else {
            cargarHistorialMovimientos(debounceMs);
        }
    }

    private void cargarInformeStock(long debounceMs) {
        if (consultas == null || productoDao == null) {
            return;
        }
        final String busqueda = etBuscar.getText() != null ? etBuscar.getText().toString() : "";
        final int catId = idCategoriaSeleccionada;
        final String estado = estadoSeleccionado;

        consultas.pedir(debounceMs, () -> productoDao.getInformeProductos(catId, estado, busqueda),
                productos -> {
                    if (isFinishing() || isDestroyed()) return;
                    informeAdapter.updateData(productos);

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
                });
    }

    private void cargarHistorialMovimientos(long debounceMs) {
        if (consultas == null || productoDao == null) {
            return;
        }
        final String busqueda = etBuscar.getText() != null ? etBuscar.getText().toString() : "";
        final String tipo = tipoHistorial;

        consultas.pedir(debounceMs, () -> productoDao.getHistorialMovimientosGeneral(0, tipo, busqueda),
                movimientos -> {
                    if (isFinishing() || isDestroyed()) return;
                    movimientoAdapter.updateData(movimientos);

                    boolean vacio = movimientos.isEmpty();
                    tvVacioInformes.setVisibility(vacio ? View.VISIBLE : View.GONE);
                    if (vacio) {
                        tvVacioInformes.setText(R.string.empty_historial_general);
                    }
                });
    }

    private void exportarInformeDialog() {
        final String busqueda = etBuscar.getText() != null ? etBuscar.getText().toString() : "";
        final int catId = idCategoriaSeleccionada;
        final String estado = estadoSeleccionado;

        Toast.makeText(this, getString(R.string.informe_pdf_generando), Toast.LENGTH_SHORT).show();

        consultas.pedir(0, () -> {
            List<Producto> productos = productoDao.getInformeProductos(catId, estado, busqueda);
            if (productos.isEmpty()) {
                avisar(getString(R.string.informe_pdf_sin_productos));
                return null;
            }
            // generarDocumentoPdf avisa su propio error de escritura
            return generarDocumentoPdf(productos);
        }, pdfFile -> {
            if (pdfFile == null || isFinishing() || isDestroyed()) return;
            mostrarDialogoPdfDescargado(pdfFile);
        });
    }

    /** Muestra un aviso desde cualquier hilo, descartado si la pantalla ya se fue. */
    private void avisar(String mensaje) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show();
        });
    }

    private File generarDocumentoPdf(List<Producto> productos) {
        PdfDocument pdfDocument = new PdfDocument();

        // Dimensiones A4 estándar en puntos: 595 x 842
        int pageWidth = 595;
        int pageHeight = 842;
        int margin = 36;
        int itemsPerPage = 18;

        int totalPaginas = (int) Math.ceil((double) productos.size() / itemsPerPage);
        if (totalPaginas == 0) totalPaginas = 1;

        Paint paint = new Paint();
        Paint titlePaint = new Paint();
        Paint borderPaint = new Paint();

        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextSize(18);
        titlePaint.setColor(Color.parseColor("#1B3B6F")); // Azul corporativo

        paint.setTextSize(10);
        paint.setColor(Color.parseColor("#212121"));

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f);
        borderPaint.setColor(Color.parseColor("#CCCCCC"));

        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        String fechaGeneracion = dateFormat.format(new Date());
        SessionManager sessionManager = new SessionManager(this);
        String usuarioActual = sessionManager.getUsername();

        int productoIndex = 0;

        for (int p = 1; p <= totalPaginas; p++) {
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p).create();
            PdfDocument.Page page = pdfDocument.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            int y = margin + 20;

            // Encabezado principal del PDF
            canvas.drawText("BODEGA EXPRESS - INFORME DE STOCK", margin, y, titlePaint);
            y += 20;

            paint.setTextSize(9);
            paint.setColor(Color.parseColor("#666666"));
            canvas.drawText("Fecha: " + fechaGeneracion + "  |  Generado por: @" + (usuarioActual.isEmpty() ? "sistema" : usuarioActual), margin, y, paint);
            y += 15;

            // Línea divisoria
            canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint);
            y += 20;

            // Encabezados de tabla
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setColor(Color.parseColor("#1B3B6F"));
            paint.setTextSize(10);

            canvas.drawText("SKU", margin, y, paint);
            canvas.drawText("Nombre / Categoría", margin + 90, y, paint);
            canvas.drawText("Stock", margin + 310, y, paint);
            canvas.drawText("Mín.", margin + 370, y, paint);
            canvas.drawText("Estado", margin + 430, y, paint);
            y += 8;

            canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint);
            y += 18;

            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(9);

            int itemsInThisPage = 0;
            while (productoIndex < productos.size() && itemsInThisPage < itemsPerPage) {
                Producto prod = productos.get(productoIndex);

                String sku = prod.getSkuCodigo() != null ? prod.getSkuCodigo() : "-";
                String nombre = prod.getNombre() != null ? prod.getNombre() : "-";
                if (nombre.length() > 28) nombre = nombre.substring(0, 25) + "...";

                String cat = prod.getNombreCategoria() != null ? prod.getNombreCategoria() : "Sin cat.";
                if (cat.length() > 20) cat = cat.substring(0, 18) + "...";

                int stockAct = prod.getStockActual();
                int stockMin = prod.getStockMinimo();

                String estadoText;
                if (stockAct <= 0) {
                    estadoText = "SIN STOCK";
                    paint.setColor(Color.parseColor("#D32F2F")); // Rojo
                } else if (stockAct <= stockMin) {
                    estadoText = "STOCK BAJO";
                    paint.setColor(Color.parseColor("#E65100")); // Naranja
                } else {
                    estadoText = "DISPONIBLE";
                    paint.setColor(Color.parseColor("#2E7D32")); // Verde
                }

                // Dibujar Fila
                Paint textPaint = new Paint();
                textPaint.setTextSize(9);
                textPaint.setColor(Color.parseColor("#212121"));

                canvas.drawText(sku, margin, y, textPaint);
                canvas.drawText(nombre + " (" + cat + ")", margin + 90, y, textPaint);
                canvas.drawText(String.valueOf(stockAct), margin + 310, y, textPaint);
                canvas.drawText(String.valueOf(stockMin), margin + 370, y, textPaint);
                canvas.drawText(estadoText, margin + 430, y, paint);

                y += 24;
                productoIndex++;
                itemsInThisPage++;
            }

            // Pie de página
            paint.setColor(Color.parseColor("#888888"));
            paint.setTextSize(8);
            canvas.drawText("Página " + p + " de " + totalPaginas + " - Bodega Express Android App", margin, pageHeight - margin, paint);

            pdfDocument.finishPage(page);
        }

        String fileName = "Informe_Stock_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".pdf";

        try {
            File pdfFile = guardarPdf(pdfDocument, fileName);
            if (pdfFile == null) {
                avisar(getString(R.string.informe_pdf_no_se_pudo_guardar));
            }
            return pdfFile;
        } finally {
            // El cierre va después de escribir: PdfDocument.writeTo lanza
            // IllegalStateException si el documento ya está cerrado, y esa
            // excepción la traga el executor de consultas sin avisar.
            pdfDocument.close();
        }
    }

    /**
     * Escribe el PDF en Descargas y, si el sistema no deja escribir ahí, en el
     * almacenamiento de la app. Las dos rutas están declaradas en
     * res/xml/file_paths.xml, así que el FileProvider puede compartirlas.
     *
     * @return el archivo guardado o null si ninguna ubicación aceptó la escritura.
     */
    private File guardarPdf(PdfDocument pdfDocument, String fileName) {
        List<File> destinos = new ArrayList<>();
        File descargas = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        destinos.add(new File(descargas, fileName));

        File interno = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (interno != null) {
            destinos.add(new File(interno, fileName));
        }

        for (File destino : destinos) {
            File carpeta = destino.getParentFile();
            if (carpeta != null && !carpeta.exists()) {
                carpeta.mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(destino)) {
                pdfDocument.writeTo(fos);
                return destino;
            } catch (IOException e) {
                // scoped storage: probamos con la siguiente ubicación
            }
        }
        return null;
    }

    private void mostrarDialogoPdfDescargado(File pdfFile) {
        Uri fileUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdfFile);

        // El archivo puede haber caído en Descargas o en el almacenamiento de la
        // app: decir "Descargas" cuando no es cierto deja al usuario buscando.
        String descargas = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).getAbsolutePath();
        String ubicacion = getString(pdfFile.getAbsolutePath().startsWith(descargas)
                ? R.string.informe_pdf_ubicacion_descargas
                : R.string.informe_pdf_ubicacion_app);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Informe PDF Descargado")
                .setMessage("El informe de stock en formato PDF se guardó correctamente en su dispositivo:\n\n📁 " + pdfFile.getName() + "\nUbicación: " + ubicacion)
                .setPositiveButton("Abrir PDF", (dialog, which) -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(fileUri, "application/pdf");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(intent);
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, "No tiene una aplicación instalada para visualizar archivos PDF", Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Compartir", (dialog, which) -> {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("application/pdf");
                    shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(shareIntent, "Compartir Informe PDF"));
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarVistaActual();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (consultas != null) {
            consultas.cerrar();
        }
    }

    public static final class ConsultasInformes {

        public interface Consulta<T> {
            T ejecutar();
        }

        public interface Entrega<T> {
            void entregar(T resultado);
        }

        private final ScheduledExecutorService hilo;
        private final Handler ui;
        private int turno;
        private ScheduledFuture<?> tareaPendiente;

        public ConsultasInformes() {
            this(Executors.newSingleThreadScheduledExecutor(tarea -> {
                Thread hiloConsultas = new Thread(tarea, "informes-db");
                hiloConsultas.setDaemon(true);
                return hiloConsultas;
            }), new Handler(Looper.getMainLooper()));
        }

        public ConsultasInformes(ScheduledExecutorService hilo, Handler ui) {
            this.hilo = hilo;
            this.ui = ui;
        }

        public <T> void pedir(long debounceMs, Consulta<T> consulta, Entrega<T> entrega) {
            if (hilo.isShutdown()) {
                return;
            }
            final int miTurno = ++turno;
            if (tareaPendiente != null) {
                tareaPendiente.cancel(false);
            }
            Runnable runnable = () -> {
                if (miTurno != turno) {
                    return;
                }
                final T resultado;
                try {
                    resultado = consulta.ejecutar();
                } catch (RuntimeException e) {
                    return;
                }
                ui.post(() -> {
                    if (miTurno == turno) {
                        entrega.entregar(resultado);
                    }
                });
            };
            if (debounceMs > 0) {
                tareaPendiente = hilo.schedule(runnable, debounceMs, TimeUnit.MILLISECONDS);
            } else {
                hilo.execute(runnable);
            }
        }

        public void cerrar() {
            if (tareaPendiente != null) {
                tareaPendiente.cancel(true);
            }
            hilo.shutdownNow();
        }
    }
}
