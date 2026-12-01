package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;

import com.android.sistemabodegaappandroid.util.FormatoMoneda;

import org.junit.Test;

/**
 * El precio que ve el usuario no puede depender de la locale del teléfono: en
 * pesos chilenos el punto separa miles y no hay centavos.
 */
public class FormatoMonedaTest {

    @Test
    public void milesConPuntoSinDecimales() {
        assertEquals("$1.490", FormatoMoneda.pesos(1490));
        assertEquals("$2.890", FormatoMoneda.pesos(2890.0));
        assertEquals("$1.190", FormatoMoneda.pesos(1190.4));
        assertEquals("$1.191", FormatoMoneda.pesos(1190.5));
    }

    @Test
    public void montosBajosSinSeparador() {
        assertEquals("$0", FormatoMoneda.pesos(0));
        assertEquals("$990", FormatoMoneda.pesos(990));
        assertEquals("$550", FormatoMoneda.pesos(550));
    }

    @Test
    public void montosGrandesAgrupanDeATres() {
        assertEquals("$12.500", FormatoMoneda.pesos(12500));
        assertEquals("$1.250.000", FormatoMoneda.pesos(1250000));
    }
}
