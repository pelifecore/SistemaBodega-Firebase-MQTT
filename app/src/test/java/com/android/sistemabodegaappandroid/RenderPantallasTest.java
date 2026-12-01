package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.sistemabodegaappandroid.util.BarraInferior;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Renderiza los LAYOUTS REALES de la app a PNG para la presentación.
 *
 * No levanta las Activities a propósito: SessionManager usa preferencias
 * cifradas con keystore y en la JVM no están disponibles — y degradarlas a
 * texto plano sería romper una decisión de seguridad documentada. Se infla el
 * layout con el tema real, se cargan datos en las vistas y se dibuja a
 * 390x844 dp @2x: es el layout verdadero, con sus colores, tipografías y
 * componentes, no un mockup.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, qualifiers = "w390dp-h844dp-xhdpi")
public class RenderPantallasTest {

    private static final File SALIDA = new File("build/screens");

    @Before
    public void preparar() {
        SALIDA.mkdirs();
    }

    /**
     * El botón Guardar del alta queda fijo: se ve sin desplazarse, fuera del
     * scroll y por encima del borde inferior de la pantalla.
     */
    @Test
    public void elBotonGuardarDelFormularioEsVisibleSinDesplazarse() {
        View v = inflar(R.layout.activity_producto_form);
        int ancho = 780;
        int alto = 1688;
        v.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, ancho, alto);

        View guardar = v.findViewById(R.id.btnGuardarProducto);
        assertNotNull("falta el botón Guardar", guardar);
        assertEquals("el botón debe verse completo", 56 * 2, guardar.getHeight());

        // No vive dentro del scroll: es una acción fija del pie.
        assertFalse("Guardar ya no debe desplazarse con el formulario",
                guardar.getParent() instanceof android.widget.ScrollView
                        || guardar.getParent() instanceof androidx.core.widget.NestedScrollView);

        int arribaBoton = yAbsoluto(guardar);
        int abajoBoton = arribaBoton + guardar.getHeight();
        assertTrue("el botón debe quedar dentro de la pantalla", abajoBoton <= alto);
        assertTrue("el botón arranca antes del borde inferior", arribaBoton < alto);

        View scroll = v.findViewById(R.id.scrollProductoForm);
        int abajoScroll = yAbsoluto(scroll) + scroll.getHeight();
        assertTrue("el formulario termina por encima del botón", abajoScroll <= arribaBoton + 1);
    }

    /** Posición vertical acumulada hasta la raíz, sin depender de la ventana. */
    private static int yAbsoluto(View vista) {
        int y = 0;
        View actual = vista;
        while (actual != null) {
            y += actual.getTop();
            actual = actual.getParent() instanceof View ? (View) actual.getParent() : null;
        }
        return y;
    }

    private View inflar(int layout) {
        Context tema = new android.view.ContextThemeWrapper(
                RuntimeEnvironment.getApplication(), R.style.Theme_SistemaBodegaAppAndroid);
        return LayoutInflater.from(tema).inflate(layout, null, false);
    }

    private static void texto(View raiz, int id, String valor) {
        TextView tv = raiz.findViewById(id);
        if (tv != null) {
            tv.setText(valor);
        }
    }

    private static void visibilidad(View raiz, int id, int vis) {
        View v = raiz.findViewById(id);
        if (v != null) {
            v.setVisibility(vis);
        }
    }

    private void guardar(View root, String nombre) {
        int w = 780, h = 1688;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        File destino = new File(SALIDA, nombre + ".png");
        try (FileOutputStream out = new FileOutputStream(destino)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            throw new AssertionError("no se pudo escribir " + nombre, e);
        }
        System.out.println("RENDER " + nombre + " " + destino.length() + " bytes");
    }

    @Test
    public void login() {
        View v = inflar(R.layout.activity_login);
        // Sin texto en los campos: el hint flotante y el valor se superponen al
        // dibujar en Robolectric y ensucian la captura.
        guardar(v, "01-login");
    }

    /**
     * Inicio de estado: lo que el usuario ve al entrar. Los textos son los del
     * prototipo v8 para poder comparar captura contra diseño.
     */
    @Test
    public void inicio() {
        View v = inflar(R.layout.activity_main);

        texto(v, R.id.tvTituloReponer, "Reponer hoy · 2");
        texto(v, R.id.tvReponerNombre1, "Arroz granel 1 kg");
        texto(v, R.id.tvReponerStock1, "Quedan 3 unidades");
        texto(v, R.id.tvReponerNombre2, "Sal de mesa 1 kg");
        texto(v, R.id.tvReponerStock2, "Queda 1 unidad");
        visibilidad(v, R.id.filaReponer3, View.GONE);

        texto(v, R.id.tvTituloMovimientos, "Movimientos de hoy");
        texto(v, R.id.tvMovTitulo1, "Entrada de aceite vegetal");
        texto(v, R.id.tvMovSub1, "Boleta 4512 · 09:41");
        texto(v, R.id.tvMovCantidad1, "+12");
        texto(v, R.id.tvMovTitulo2, "Salida de arroz granel");
        texto(v, R.id.tvMovSub2, "Venta del día · 11:20");
        texto(v, R.id.tvMovCantidad2, "−6");
        // La segunda fila es una salida: círculo rojo, signo menos y cantidad en
        // el rojo del token, como lo pinta MainActivity con datos reales.
        texto(v, R.id.tvMovIcono2, "−");
        View iconoSalida = v.findViewById(R.id.tvMovIcono2);
        if (iconoSalida != null) {
            iconoSalida.setBackgroundResource(R.drawable.fondo_circulo_salida);
        }
        View cantidadSalida = v.findViewById(R.id.tvMovCantidad2);
        if (cantidadSalida != null) {
            ((TextView) cantidadSalida).setTextColor(
                    v.getContext().getColor(R.color.stock_critico));
        }
        visibilidad(v, R.id.filaMov3, View.GONE);

        texto(v, R.id.tvResumenConStock, "24");
        texto(v, R.id.tvResumenCritico, "5");
        texto(v, R.id.tvResumenTotal, "31");

        visibilidad(v, R.id.avisoCalidadDatos, View.VISIBLE);
        texto(v, R.id.tvAvisoCalidad, "2 productos no tienen costo de compra cargado:"
                + " los informes de valor salen incompletos.");

        // Inicio es el primer destino y el activo en esta pantalla.
        BarraInferior.marcarDestino(v, BarraInferior.INICIO);
        guardar(v, "02-inicio");
    }

    /** «Más»: los módulos de administración que salieron del inicio. */
    @Test
    public void mas() {
        View v = inflar(R.layout.activity_mas);
        texto(v, R.id.tvContadorProveedores, "7");
        texto(v, R.id.tvContadorCategorias, "5");
        texto(v, R.id.tvContadorUsuarios, "4");
        // El destino activo lo pinta BarraInferior en tiempo de ejecución.
        BarraInferior.marcarDestino(v, BarraInferior.MAS);
        guardar(v, "10-mas");
    }

    @Test
    public void catalogo() {
        View v = inflar(R.layout.activity_productos);
        texto(v, R.id.tvHeroConteo, "12");
        // El ícono de fin del buscador se dibuja fuera de su caja en Robolectric
        // y aparece como un círculo oscuro sobre el placeholder.
        com.google.android.material.textfield.TextInputLayout tilBuscar = v.findViewById(R.id.tilBuscarProducto);
        if (tilBuscar != null) {
            tilBuscar.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_NONE);
            tilBuscar.setStartIconDrawable(null);
        }
        RecyclerView rv = v.findViewById(R.id.rvProductos);
        if (rv != null) {
            rv.setLayoutManager(new LinearLayoutManager(v.getContext()));
            rv.setAdapter(new AdapterDemo());
            // La captura del catálogo baja hasta el final: así se ve que la
            // última tarjeta queda completa por encima de la barra inferior.
            rv.scrollToPosition(3);
        }
        // El destino activo lo pinta BarraInferior en tiempo de ejecución.
        BarraInferior.marcarDestino(v, BarraInferior.PRODUCTOS);
        guardar(v, "03-productos");
    }

    @Test
    public void formulario() {
        View v = inflar(R.layout.activity_producto_form);
        // Igual que el buscador: el ícono de fin del campo de código de barras se
        // dibuja fuera de su caja al renderizar y tapa el placeholder.
        int[] conIcono = {R.id.tilCodigoBarras};
        for (int id : conIcono) {
            com.google.android.material.textfield.TextInputLayout til = v.findViewById(id);
            if (til != null) {
                til.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_NONE);
            }
        }
        guardar(v, "04-formulario");
    }


    @Test
    public void categorias() {
        View v = inflar(R.layout.activity_categorias);
        android.widget.ListView lv = v.findViewById(R.id.lvCategorias);
        if (lv != null) {
            lv.setAdapter(new android.widget.ArrayAdapter<String>(v.getContext(),
                    R.layout.item_categoria, R.id.tvNombreCategoriaItem,
                    new String[]{"Bebidas", "Lácteos", "Abarrotes", "Snacks", "Limpieza"}) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View fila = super.getView(position, convertView, parent);
                    TextView desc = fila.findViewById(R.id.tvDescCategoriaItem);
                    if (desc != null) {
                        desc.setText("Categoría activa");
                    }
                    return fila;
                }
            });
        }
        guardar(v, "05-categorias");
    }

    @Test
    public void informes() {
        View v = inflar(R.layout.activity_informes);
        String[] cats = {"Todas las categorías", "Bebidas", "Lácteos"};
        android.widget.Spinner spCat = v.findViewById(R.id.spinnerCategoriaInforme);
        if (spCat != null) {
            spCat.setAdapter(new android.widget.ArrayAdapter<>(v.getContext(),
                    android.R.layout.simple_spinner_item, cats));
        }
        android.widget.Spinner spEst = v.findViewById(R.id.spinnerEstadoInforme);
        if (spEst != null) {
            spEst.setAdapter(new android.widget.ArrayAdapter<>(v.getContext(),
                    android.R.layout.simple_spinner_item,
                    new String[]{"Todos los estados", "Disponible", "Stock bajo"}));
        }
        com.google.android.material.textfield.TextInputLayout tilBuscarInf = v.findViewById(R.id.tilBuscarInforme);
        if (tilBuscarInf != null) {
            tilBuscarInf.setStartIconDrawable(null);
        }
        texto(v, R.id.tvStatTotalProductos, "12");
        texto(v, R.id.tvStatStockBajo, "2");
        texto(v, R.id.tvStatSinStock, "1");
        // El destino activo lo pinta BarraInferior en tiempo de ejecución.
        BarraInferior.marcarDestino(v, BarraInferior.INFORMES);
        guardar(v, "06-informes");
    }

    /** Adapter mínimo que infla el item real del catálogo con datos de ejemplo. */
    private static class AdapterDemo extends RecyclerView.Adapter<AdapterDemo.VH> {

        private final String[][] filas = {
                {"Agua mineral 1.5 L", "BEB-001", "Bebidas", "$1.190", "48 UN"},
                {"Bebida cola 1.5 L", "BEB-002", "Bebidas", "$1.990", "36 UN"},
                {"Leche entera 1 L", "LAC-001", "Lácteos", "$1.250", "8 UN"},
                {"Queso gauda 250 g", "LAC-003", "Lácteos", "$2.790", "0 UN"},
        };

        static class VH extends RecyclerView.ViewHolder {
            VH(View v) {
                super(v);
            }
        }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_producto, parent, false));
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            String[] f = filas[position];
            View v = holder.itemView;
            texto(v, R.id.tvNombreProducto, f[0]);
            texto(v, R.id.tvSkuProducto, f[1]);
            texto(v, R.id.tvCategoriaProducto, f[2]);
            texto(v, R.id.tvPrecioProducto, f[3]);
            texto(v, R.id.tvStockProducto, f[4]);
            texto(v, R.id.tvProveedorProducto, "Distribuidora Andina");
        }

        @Override
        public int getItemCount() {
            return filas.length;
        }
    }


    /** Escáner: es la pantalla que más se usa en la bodega. */
    @Test
    public void escaner() {
        View v = inflar(R.layout.activity_barcode_scanner);
        guardar(v, "07-escaner");
    }

    /** Panel del producto escaneado, con entrada y salida a la vista. */
    @Test
    public void productoEscaneado() {
        View v = inflar(R.layout.dialog_producto_escaneado);
        texto(v, R.id.tvEscaneadoNombre, "Aceite vegetal 1 L");
        texto(v, R.id.tvEscaneadoSku, "SKU: ACE-001 · Código: 7801234567890");
        texto(v, R.id.tvEscaneadoCategoria, "Categoría: Aceites");
        texto(v, R.id.tvEscaneadoStock, "Stock Actual: 24 (Mínimo: 5)");
        guardar(v, "08-producto-escaneado");
    }

    /** Diálogo de movimiento: la entrada registra proveedor y documento. */
    @Test
    public void movimiento() {
        View v = inflar(R.layout.dialog_movimiento_stock);
        texto(v, R.id.tvStockActualDialog, "Stock actual: 24");
        guardar(v, "09-movimiento");
    }

    /**
     * Un rol sin permiso de inventario: los cinco huecos siguen en su sitio y
     * los que no puede usar quedan deshabilitados y atenuados, no ocultos.
     */
    @Test
    public void barraSinPermiso() {
        View v = inflar(R.layout.activity_mas);
        BarraInferior.marcarDestino(v, BarraInferior.MAS);
        BarraInferior.habilitar(v.findViewById(R.id.navProductos), false);
        BarraInferior.habilitar(v.findViewById(R.id.navEscanear), false);
        BarraInferior.habilitar(v.findViewById(R.id.navInformes), false);
        guardar(v, "11-barra-sin-permiso");
    }

    /**
     * Segundo nivel: las cuatro pantallas llevan la salida al pulgar de 52dp,
     * de ancho completo y con el texto «Volver».
     */
    @Test
    public void laSalidaAlPulgarEstaEnLasPantallasDeSegundoNivel() {
        int[] layouts = {R.layout.activity_categorias, R.layout.activity_proveedores,
                R.layout.activity_ubicacion_empresa, R.layout.activity_user_role_admin};

        for (int layout : layouts) {
            View v = inflar(layout);
            View volver = v.findViewById(R.id.btnVolver);
            assertNotNull("falta la salida al pulgar en el layout " + layout, volver);
            assertTrue("debe ser un MaterialButton de Material 3",
                    volver instanceof com.google.android.material.button.MaterialButton);
            assertEquals("52dp de alto", (int) (52 * v.getResources().getDisplayMetrics().density),
                    volver.getLayoutParams().height);
            assertEquals("el botón dice Volver", "Volver", ((TextView) volver).getText().toString());
        }
    }

    /** En Categorías el botón está por debajo del FAB: no lo tapa. */
    @Test
    public void elVolverDeCategoriasNoTapaElFab() {
        View v = inflar(R.layout.activity_categorias);
        v.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1688, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 780, 1688);

        View volver = v.findViewById(R.id.btnVolver);
        View fab = v.findViewById(R.id.fabAgregarCategoria);
        assertNotNull(volver);
        assertNotNull(fab);
        assertTrue("el FAB debe quedar por encima del botón Volver",
                yAbsoluto(fab) + fab.getHeight() <= yAbsoluto(volver));
    }

    /** El botón Volver de Categorías existe y cierra la pantalla al tocarlo. */
    @Test
    public void elBotonVolverDeCategoriasCierraLaPantalla() {
        PantallaDePrueba pantalla = Robolectric.buildActivity(PantallaDePrueba.class).setup().get();
        pantalla.setContentView(R.layout.activity_categorias);

        View volver = pantalla.findViewById(R.id.btnVolver);
        assertNotNull("falta el botón Volver en Categorías", volver);
        CategoriasActivity.conectarVolver(pantalla);

        assertTrue("el botón Volver debe ser tocable", volver.performClick());
        assertTrue("Volver debe cerrar la pantalla", pantalla.isFinishing());
    }

    /** Anfitrión mínimo: solo aporta una Activity para tocar el botón. */
    public static class PantallaDePrueba extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle estado) {
            super.onCreate(estado);
        }
    }

    /** Segundo nivel administrativo: mismas pantallas con la salida al pulgar. */
    @Test
    public void segundoNivel() {
        guardar(inflar(R.layout.activity_proveedores), "12-proveedores");
        guardar(inflar(R.layout.activity_ubicacion_empresa), "13-ubicacion");
        guardar(inflar(R.layout.activity_user_role_admin), "14-usuarios-roles");
        // Alta de proveedor con su pie fijo (Volver + Guardar) a la vista.
        guardar(inflar(R.layout.activity_proveedor_form), "15-proveedor-form");
    }
}
