package com.android.sistemabodegaappandroid.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.android.sistemabodegaappandroid.LoginActivity;
import com.android.sistemabodegaappandroid.MainActivity;
import com.android.sistemabodegaappandroid.ProductosActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.db.ProveedorDao;
import com.android.sistemabodegaappandroid.session.SessionManager;
import com.android.sistemabodegaappandroid.util.EdgeToEdgeInsets;
import com.android.sistemabodegaappandroid.util.Permisos;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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

    private View filaProveedores;
    private View filaCategorias;
    private View filaUbicacion;
    private View filaUsuarios;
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
        filaCerrarSesion = findViewById(R.id.filaCerrarSesion);

        // RF-27: mismas reglas que el inicio, aplicadas a las filas.
        MainActivity.aplicarPermisosDeMas(filaUsuarios, filaCategorias, filaProveedores,
                filaUbicacion);

        conectarFilas();
        configurarBarra();
        cargarContadores();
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

    /** La barra se comporta igual que en el inicio; «Más» es el destino actual. */
    private void configurarBarra() {
        View navProductos = findViewById(R.id.navProductos);
        View navMovimientos = findViewById(R.id.navMovimientos);
        View navEscanear = findViewById(R.id.navEscanear);
        View navInformes = findViewById(R.id.navInformes);

        MainActivity.mostrarSegunPermiso(navProductos, Permisos.PRODUCTOS);
        MainActivity.mostrarSegunPermiso(navMovimientos, Permisos.MOVIMIENTOS);
        MainActivity.mostrarSegunPermiso(navEscanear, Permisos.PRODUCTOS);
        MainActivity.mostrarSegunPermiso(navInformes, Permisos.INFORMES);

        navProductos.setOnClickListener(v ->
                startActivity(new Intent(this, ProductosActivity.class)));
        navMovimientos.setOnClickListener(v ->
                startActivity(new Intent(this, InformesActivity.class)));
        navEscanear.setOnClickListener(v ->
                startActivity(new Intent(this, BarcodeScannerActivity.class)));
        navInformes.setOnClickListener(v ->
                startActivity(new Intent(this, InformesActivity.class)));
    }

    /** Cantidades reales de proveedores, categorías activas y usuarios. */
    private void cargarContadores() {
        TextView tvProveedores = findViewById(R.id.tvContadorProveedores);
        TextView tvCategorias = findViewById(R.id.tvContadorCategorias);
        TextView tvUsuarios = findViewById(R.id.tvContadorUsuarios);

        tvProveedores.setText(String.valueOf(new ProveedorDao(dbHelper).getAllProveedores().size()));
        tvCategorias.setText(String.valueOf(dbHelper.getCategoriasActivas().size()));
        tvUsuarios.setText(String.valueOf(dbHelper.getAllUsuarios().size()));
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
