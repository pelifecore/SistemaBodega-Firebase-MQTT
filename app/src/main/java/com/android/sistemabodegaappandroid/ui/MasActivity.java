package com.android.sistemabodegaappandroid.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import android.widget.Button;
import com.android.sistemabodegaappandroid.ui.admin.NubeMqttActivity;

import com.android.sistemabodegaappandroid.LoginActivity;
import com.android.sistemabodegaappandroid.MainActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProveedorDao;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.android.sistemabodegaappandroid.util.BarraInferior;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


/**
 * Pantalla «Más»: los módulos de administración que no entran en la barra.
 *
 * Reusa la cabecera de marca y la barra inferior del inicio, con «Más» como
 * destino activo. Cada fila se muestra solo si el rol tiene el permiso del
 * módulo; la tabla de permisos vive en {@link MainActivity} para que el inicio
 * y esta pantalla no se desincronicen. El cierre de sesión queda acá.
 */
public class MasActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private DatabaseHelper dbHelper;
    /** Un solo hilo para los contadores: no compite con la interfaz. */
    private final ExecutorService hiloContadores = Executors.newSingleThreadExecutor();

    private View filaProveedores;
    private View filaCategorias;
    private View filaUbicacion;
    private View filaUsuarios;
    private View filaAjustes;
    private View filaCerrarSesion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_mas);
        EdgeToEdgeInsets.apply(this, findViewById(R.id.raizMas));

        dbHelper = new DatabaseHelper(this);

        filaProveedores = findViewById(R.id.filaProveedores);
        filaCategorias = findViewById(R.id.filaCategorias);
        filaUbicacion = findViewById(R.id.filaUbicacion);
        filaUsuarios = findViewById(R.id.filaUsuarios);
        filaAjustes = findViewById(R.id.filaAjustes);
        filaCerrarSesion = findViewById(R.id.filaCerrarSesion);

        // «Ajustes» todavía no tiene pantalla: la fila se queda en la lista,
        // atenuada y sin responder al toque (el layout ya la trae sin ripple).
        filaAjustes.setEnabled(false);
        filaAjustes.setClickable(false);
        filaAjustes.setFocusable(false);
        filaAjustes.setAlpha(0.38f);

        // RF-27: mismas reglas que el inicio, aplicadas a las filas.
        MainActivity.aplicarPermisosDeMas(filaUsuarios, filaCategorias, filaProveedores,
                filaUbicacion);

        conectarFilas();
        // La barra es la misma que en el inicio; «Más» es el destino activo.
        BarraInferior.conectar(this, findViewById(R.id.raizMas), BarraInferior.MAS);
        cargarContadores();

        Button btnAbrirNubeMqtt = findViewById(R.id.btnAbrirNubeMqtt);
        if (btnAbrirNubeMqtt != null) {
            btnAbrirNubeMqtt.setVisibility(filaUsuarios.getVisibility());
            btnAbrirNubeMqtt.setOnClickListener(v ->
                    startActivity(new Intent(MasActivity.this, NubeMqttActivity.class))
            );
        }
    }

    /** Abre el módulo de cada fila; la actividad destino revalida su permiso. */
    private void conectarFilas() {
        filaProveedores.setOnClickListener(v ->
                startActivity(MainActivity.intentDeModulo(this, MainActivity.MODULO_PROVEEDORES)));
        filaCategorias.setOnClickListener(v ->
                startActivity(MainActivity.intentDeModulo(this, MainActivity.MODULO_CATEGORIAS)));
        filaUbicacion.setOnClickListener(v ->
                startActivity(MainActivity.intentDeModulo(this, MainActivity.MODULO_UBICACION)));
        filaUsuarios.setOnClickListener(v ->
                startActivity(MainActivity.intentDeModulo(this, MainActivity.MODULO_USUARIOS)));
        filaCerrarSesion.setOnClickListener(v -> mostrarDialogoCerrarSesion());
    }

    /** Cantidades reales de proveedores, categorías activas y usuarios. */
    private void cargarContadores() {
        // Son tres consultas: van fuera del hilo de interfaz para que la
        // pantalla responda al primer toque.
        hiloContadores.execute(() -> {
            int proveedores = new ProveedorDao(dbHelper).getAllProveedores().size();
            int categorias = dbHelper.getCategoriasActivas().size();
            int usuarios = dbHelper.getAllUsuarios().size();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                TextView tvProveedores = findViewById(R.id.tvContadorProveedores);
                TextView tvCategorias = findViewById(R.id.tvContadorCategorias);
                TextView tvUsuarios = findViewById(R.id.tvContadorUsuarios);
                tvProveedores.setText(String.valueOf(proveedores));
                tvCategorias.setText(String.valueOf(categorias));
                tvUsuarios.setText(String.valueOf(usuarios));
            });
        });
    }

    @Override
    protected void onDestroy() {
        hiloContadores.shutdownNow();
        super.onDestroy();
    }

    /** RF-02: cerrar sesión desde «Más», con la misma confirmación de siempre. */
    private void mostrarDialogoCerrarSesion() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.btn_logout)
                .setMessage(R.string.logout_confirmation)
                .setPositiveButton(R.string.yes, (dialog, which) -> sessionManager.logoutUser())
                .setNegativeButton(R.string.no, null)
                .show();
    }
}
