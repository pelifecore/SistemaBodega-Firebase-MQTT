package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * La cifra de stock bajo en Informes se pinta con un token, no con un literal.
 *
 * A 18sp bold queda bajo el umbral de texto grande (18.66px bold), así que
 * WCAG exige 4.5:1 sobre la tarjeta blanca. El literal #E65100 daba 3.79:1.
 */
public class InformesContrasteTest {

    private static final String TOKEN = "#8A4B00";
    private static final String FONDO = "#FFFFFF";
    private static final String LITERAL_PROHIBIDO = "#E65100";

    @Test
    public void elTokenDeStockBajoAlcanzaElContrasteDeTextoNormal() {
        double ratio = contraste(TOKEN, FONDO);
        assertTrue("stock_bajo_texto debe llegar a 4.5:1 sobre blanco, mide " + ratio,
                ratio >= 4.5);
    }

    @Test
    public void elLayoutDeInformesYaNoUsaElLiteralNaranja() throws Exception {
        String layout = leer("src/main/res/layout/activity_informes.xml");
        assertFalse("el layout no puede volver al literal " + LITERAL_PROHIBIDO,
                layout.contains(LITERAL_PROHIBIDO));
        assertTrue("la cifra de stock bajo debe usar el token",
                layout.contains("@color/stock_bajo_texto"));
    }

    private static String leer(String rutaRelativa) throws Exception {
        return new String(Files.readAllBytes(Paths.get(rutaRelativa)), StandardCharsets.UTF_8);
    }

    /** Luminancia relativa WCAG 2.x de un color #RRGGBB. */
    private static double luminancia(String hex) {
        String limpio = hex.startsWith("#") ? hex.substring(1) : hex;
        double[] canales = new double[3];
        for (int i = 0; i < 3; i++) {
            double valor = Integer.parseInt(limpio.substring(i * 2, i * 2 + 2), 16) / 255.0;
            canales[i] = valor <= 0.03928
                    ? valor / 12.92
                    : Math.pow((valor + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * canales[0] + 0.7152 * canales[1] + 0.0722 * canales[2];
    }

    private static double contraste(String primero, String segundo) {
        double a = luminancia(primero);
        double b = luminancia(segundo);
        double claro = Math.max(a, b);
        double oscuro = Math.min(a, b);
        return (claro + 0.05) / (oscuro + 0.05);
    }
}
