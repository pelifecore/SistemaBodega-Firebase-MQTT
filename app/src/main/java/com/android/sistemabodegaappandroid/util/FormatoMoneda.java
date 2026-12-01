package com.android.sistemabodegaappandroid.util;

/**
 * Montos en pesos chilenos: separador de miles con punto y sin decimales.
 *
 * <p>El peso no usa centavos y en Chile el punto separa los miles, así que un
 * precio formateado con la convención estadounidense («$1,490.00») se lee como
 * un monto mil veces mayor: parece un millón y medio en vez de mil
 * cuatrocientos noventa. Por eso el formato no depende de la locale del
 * dispositivo: siempre sale «$1.490».</p>
 */
public final class FormatoMoneda {

    private FormatoMoneda() {
    }

    /**
     * Formatea un monto como peso chileno, redondeando al peso.
     *
     * @param monto monto en pesos, con o sin decimales.
     * @return cadena con signo, separador de miles y sin decimales.
     */
    public static String pesos(double monto) {
        long valor = Math.round(monto);
        boolean negativo = valor < 0;
        if (negativo) {
            valor = -valor;
        }
        String digitos = Long.toString(valor);
        StringBuilder conMiles = new StringBuilder();
        for (int i = 0; i < digitos.length(); i++) {
            if (i > 0 && (digitos.length() - i) % 3 == 0) {
                conMiles.append('.');
            }
            conMiles.append(digitos.charAt(i));
        }
        return (negativo ? "-$" : "$") + conMiles;
    }
}
