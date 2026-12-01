package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import com.android.sistemabodegaappandroid.db.ProductoDao;
import com.android.sistemabodegaappandroid.db.ProveedorDao;
import com.android.sistemabodegaappandroid.model.Movimiento;
import com.android.sistemabodegaappandroid.model.Producto;
import com.android.sistemabodegaappandroid.model.Proveedor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * El inicio no puede consultar la base en el hilo principal.
 *
 * cargarInicio() corría cuatro SELECT desde onCreate, onResume y al cerrar
 * cada diálogo: con el catálogo lleno eso congelaba la pantalla. Se prueba el
 * mismo pipeline que usa la Activity (ConsultasInicio + leerDatosInicio) sin
 * abrirla, porque la sesión va cifrada con keystore y en la JVM no existe.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class MainHiloTest {

    /** DAO espía: anota en qué hilo se ejecuta cada una de las tres consultas. */
    static class ProductoDaoEspia extends ProductoDao {
        final List<Thread> hilos = Collections.synchronizedList(new ArrayList<>());

        ProductoDaoEspia() {
            super(null);
        }

        @Override
        public List<Producto> getAllProductos() {
            hilos.add(Thread.currentThread());
            return new ArrayList<>();
        }

        @Override
        public List<Producto> getProductosStockBajo() {
            hilos.add(Thread.currentThread());
            return new ArrayList<>();
        }

        @Override
        public List<Movimiento> getHistorialMovimientosGeneral(int idProducto, String tipo) {
            hilos.add(Thread.currentThread());
            return new ArrayList<>();
        }
    }

    /** DAO espía de proveedores: la cuarta consulta del inicio. */
    static class ProveedorDaoEspia extends ProveedorDao {
        final List<Thread> hilos = Collections.synchronizedList(new ArrayList<>());

        ProveedorDaoEspia() {
            super(null);
        }

        @Override
        public List<Proveedor> getAllProveedores() {
            hilos.add(Thread.currentThread());
            return new ArrayList<>();
        }
    }

    /** Las cuatro consultas del inicio, todas fuera del hilo de UI. */
    @Test
    public void lasConsultasDelInicioNoCorrenEnElHiloDeUi() throws Exception {
        MainActivity.ConsultasInicio consultas = new MainActivity.ConsultasInicio();
        ProductoDaoEspia productos = new ProductoDaoEspia();
        ProveedorDaoEspia proveedores = new ProveedorDaoEspia();
        AtomicReference<MainActivity.DatosInicio> entregado = new AtomicReference<>();

        consultas.pedir(() -> MainActivity.leerDatosInicio(productos, proveedores),
                entregado::set);

        assertEquals("el inicio pide cuatro consultas", 4,
                awaitConsultas(productos, proveedores));

        Thread hiloUi = Looper.getMainLooper().getThread();
        for (Thread hilo : productos.hilos) {
            assertNotSame("un SELECT del inicio no puede correr en el hilo de UI",
                    hiloUi, hilo);
            assertEquals("las consultas del inicio tienen su propio hilo", "inicio-db",
                    hilo.getName());
        }
        for (Thread hilo : proveedores.hilos) {
            assertNotSame("la consulta de proveedores no puede correr en el hilo de UI",
                    hiloUi, hilo);
            assertEquals("inicio-db", hilo.getName());
        }

        assertTrue("el resultado nunca volvió", awaitEntrega(entregado));
        consultas.cerrar();
    }

    /** El resultado se entrega en el hilo principal, listo para tocar vistas. */
    @Test
    public void elResultadoVuelveAlHiloPrincipal() throws Exception {
        MainActivity.ConsultasInicio consultas = new MainActivity.ConsultasInicio();
        ProductoDaoEspia productos = new ProductoDaoEspia();
        ProveedorDaoEspia proveedores = new ProveedorDaoEspia();
        AtomicReference<Thread> hiloDeEntrega = new AtomicReference<>();
        AtomicReference<MainActivity.DatosInicio> entregado = new AtomicReference<>();

        consultas.pedir(() -> MainActivity.leerDatosInicio(productos, proveedores),
                datos -> {
                    hiloDeEntrega.set(Thread.currentThread());
                    entregado.set(datos);
                });

        long limite = System.currentTimeMillis() + 3000;
        while (entregado.get() == null && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }

        assertNotNull("el inicio nunca recibió sus datos", entregado.get());
        assertEquals("la entrega va al hilo principal",
                Looper.getMainLooper().getThread(), hiloDeEntrega.get());
        consultas.cerrar();
    }

    /** Al cerrar la pantalla el hilo de consultas no entrega nada más. */
    @Test
    public void alCerrarLaPantallaNoQuedanConsultasVivas() throws Exception {
        MainActivity.ConsultasInicio consultas = new MainActivity.ConsultasInicio();
        AtomicReference<MainActivity.DatosInicio> entregado = new AtomicReference<>();
        ProductoDaoEspia productos = new ProductoDaoEspia();
        ProveedorDaoEspia proveedores = new ProveedorDaoEspia();

        consultas.cerrar();
        consultas.pedir(() -> MainActivity.leerDatosInicio(productos, proveedores),
                entregado::set);

        shadowOf(Looper.getMainLooper()).idle();
        Thread.sleep(100);

        assertFalse("una pantalla cerrada no debe repintar el inicio",
                entregado.get() != null);
    }

    /** Espera a que las cuatro consultas hayan pasado por los DAO espía. */
    private static int awaitConsultas(ProductoDaoEspia productos,
                                       ProveedorDaoEspia proveedores) throws Exception {
        long limite = System.currentTimeMillis() + 3000;
        while (productos.hilos.size() + proveedores.hilos.size() < 4
                && System.currentTimeMillis() < limite) {
            Thread.sleep(10);
        }
        return productos.hilos.size() + proveedores.hilos.size();
    }

    /** Bombea el looper principal hasta que llegue el resultado. */
    private static boolean awaitEntrega(AtomicReference<MainActivity.DatosInicio> entregado)
            throws Exception {
        long limite = System.currentTimeMillis() + 3000;
        while (entregado.get() == null && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }
        return entregado.get() != null;
    }
}
