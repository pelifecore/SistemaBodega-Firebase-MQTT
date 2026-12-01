package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import com.android.sistemabodegaappandroid.ui.InformesActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * El informe no puede consultar la base en el hilo principal: con la lista de
 * productos en pantalla, un SELECT grande congela el scroll y el buscador.
 *
 * Se prueba el pipeline que usa InformesActivity sin abrir la pantalla: la
 * sesión cifrada con keystore no existe en la JVM y la Activity se cerraría en
 * el guard de permisos antes de llegar a las consultas.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class InformesHiloTest {

    /** Espía del DAO: registra en qué hilo se ejecuta la consulta. */
    @Test
    public void laConsultaDelInformeNoCorreEnElHiloDeUi() throws Exception {
        InformesActivity.ConsultasInformes consultas = new InformesActivity.ConsultasInformes();
        AtomicReference<Thread> hiloDelDao = new AtomicReference<>();
        AtomicReference<String> entregado = new AtomicReference<>();
        CountDownLatch consultada = new CountDownLatch(1);

        consultas.pedir(0, () -> {
            hiloDelDao.set(Thread.currentThread());
            consultada.countDown();
            return "filas";
        }, entregado::set);

        assertTrue("la consulta nunca llegó al DAO", consultada.await(3, TimeUnit.SECONDS));

        // El DAO avisa antes de publicar: se bombea el looper hasta que llegue.
        long limite = System.currentTimeMillis() + 3000;
        while (entregado.get() == null && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }

        assertNotNull(hiloDelDao.get());
        assertNotSame("el DAO no puede consultar en el hilo de UI",
                Looper.getMainLooper().getThread(), hiloDelDao.get());
        assertEquals("la consulta tiene su propio hilo", "informes-db",
                hiloDelDao.get().getName());
        assertEquals("el resultado vuelve al hilo principal", "filas", entregado.get());

        consultas.cerrar();
    }

    /** El buscador cancela la consulta pendiente: 250ms y solo la última tecla. */
    @Test
    public void elBuscadorCancelaLaConsultaPendienteAntesDeLanzarLaNueva() throws Exception {
        InformesActivity.ConsultasInformes consultas = new InformesActivity.ConsultasInformes();
        AtomicInteger ejecutadas = new AtomicInteger();
        AtomicInteger ultimoTexto = new AtomicInteger();
        CountDownLatch consultada = new CountDownLatch(1);

        for (int i = 1; i <= 3; i++) {
            final int texto = i;
            consultas.pedir(250, () -> {
                ejecutadas.incrementAndGet();
                ultimoTexto.set(texto);
                consultada.countDown();
                return null;
            }, resultado -> { });
            // Cada tecla llega antes de que venza el debounce anterior.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50));
        }

        assertEquals("nada debe consultarse mientras el usuario escribe", 0, ultimoTexto.get());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertTrue("la última tecla debe llegar al DAO", consultada.await(3, TimeUnit.SECONDS));

        assertEquals("solo la última búsqueda consulta la base", 1, ejecutadas.get());
        assertEquals("debe ganar la última tecla", 3, ultimoTexto.get());

        consultas.cerrar();
    }

    /** Al cerrar la pantalla no queda espera programada ni hilo vivo. */
    @Test
    public void alCerrarLaPantallaSeCancelaLaConsultaPendiente() throws Exception {
        InformesActivity.ConsultasInformes consultas = new InformesActivity.ConsultasInformes();
        AtomicInteger ejecutadas = new AtomicInteger();

        consultas.pedir(250, () -> {
            ejecutadas.incrementAndGet();
            return null;
        }, resultado -> { });
        consultas.cerrar();

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        Thread.sleep(100);

        assertEquals("una consulta pendiente no debe sobrevivir al cierre", 0, ejecutadas.get());
    }
}
