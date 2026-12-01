package com.android.sistemabodegaappandroid.util;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.android.sistemabodegaappandroid.MainActivity;
import com.android.sistemabodegaappandroid.ProductosActivity;
import com.android.sistemabodegaappandroid.R;
import com.android.sistemabodegaappandroid.ui.BarcodeScannerActivity;
import com.android.sistemabodegaappandroid.ui.InformesActivity;
import com.android.sistemabodegaappandroid.ui.MasActivity;
import com.google.android.material.card.MaterialCardView;

/**
 * Barra inferior de cinco destinos: la única implementación compartida.
 *
 * El inicio, Productos, Informes y «Más» son pantallas de nivel superior y
 * todas muestran la misma barra (M3: destinos de posición fija, tres a cinco,
 * siempre con etiqueta). Cada pantalla solo llama a {@link #conectar} con su
 * destino actual y la barra hace el resto: enlaza los cinco ítems, marca el
 * activo, respeta los permisos del rol y, al re-tocar el destino en el que ya
 * se está, vuelve arriba de la página en lugar de apilar otra activity.
 *
 * El enlace por id es indiferente a dónde viva la barra: funciona igual con el
 * layout incluido ({@code include_barra_inferior}) y con el que el inicio
 * conserva embebido.
 */
public final class BarraInferior {

    /** Destinos de las pantallas de nivel superior. */
    public static final String INICIO = "inicio";
    public static final String PRODUCTOS = "productos";
    public static final String INFORMES = "informes";
    public static final String MAS = "mas";

    /** El escáner no es una pantalla de nivel superior: siempre abre. */
    private static final String ESCANEAR = "escanear";

    /**
     * Qué hace la barra con el permiso de un destino: lo muestra u oculta.
     *
     * En producción es la evaluación de sesión de {@link MainActivity}; las
     * pruebas la sustituyen porque el keystore cifrado no existe en la JVM.
     */
    public interface AplicadorDePermisos {
        void aplicar(View item, String permiso);
    }

    private BarraInferior() {
    }

    /**
     * Enlaza la barra que contiene {@code raiz} con la pantalla actual.
     *
     * @param actividad     pantalla que muestra la barra.
     * @param raiz          raíz del layout (o cualquier ancestro de la barra).
     * @param destinoActual uno de {@link #INICIO}, {@link #PRODUCTOS},
     *                      {@link #INFORMES} o {@link #MAS}.
     */
    public static void conectar(AppCompatActivity actividad, View raiz, String destinoActual) {
        conectar(actividad, raiz, destinoActual, MainActivity::mostrarSegunPermiso);
    }

    /**
     * Enlaza la barra con la evaluación de permisos indicada.
     *
     * Es la misma que la de arriba con la sesión cifrada por defecto; el
     * parámetro existe porque el keystore no existe en la JVM y sin esto las
     * pruebas no podrían comprobar qué ve un rol sin permiso.
     *
     * @param permisos decide si un destino se muestra; {@code null} usa la
     *                 sesión de {@link MainActivity}.
     */
    public static void conectar(AppCompatActivity actividad, View raiz, String destinoActual,
                                AplicadorDePermisos permisos) {
        if (actividad == null || raiz == null) {
            return;
        }
        AplicadorDePermisos evaluacion =
                permisos != null ? permisos : MainActivity::mostrarSegunPermiso;
        String destino = destinoActual != null ? destinoActual : INICIO;

        enlazar(raiz.findViewById(R.id.navProductos), actividad, raiz, destino,
                PRODUCTOS, ProductosActivity.class);
        // Movimientos e Informes comparten pantalla: sin ese toque la barra
        // apilaría dos veces el mismo informe.
        enlazar(raiz.findViewById(R.id.navMovimientos), actividad, raiz, destino,
                INFORMES, InformesActivity.class);
        enlazar(raiz.findViewById(R.id.navEscanear), actividad, raiz, destino,
                ESCANEAR, BarcodeScannerActivity.class);
        enlazar(raiz.findViewById(R.id.navInformes), actividad, raiz, destino,
                INFORMES, InformesActivity.class);
        enlazar(raiz.findViewById(R.id.navMas), actividad, raiz, destino,
                MAS, MasActivity.class);

        marcarDestino(raiz, destino);

        // RF-27: la barra solo ofrece los destinos que el rol tiene habilitados.
        // «Más» queda siempre visible porque también lleva al cierre de sesión.
        evaluacion.aplicar(raiz.findViewById(R.id.navProductos), Permisos.PRODUCTOS);
        evaluacion.aplicar(raiz.findViewById(R.id.navMovimientos), Permisos.MOVIMIENTOS);
        evaluacion.aplicar(raiz.findViewById(R.id.navEscanear), Permisos.PRODUCTOS);
        evaluacion.aplicar(raiz.findViewById(R.id.navInformes), Permisos.INFORMES);
        View mas = raiz.findViewById(R.id.navMas);
        if (mas != null) {
            mas.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Pinta el destino activo: fondo {@code primary_container} y etiqueta en
     * negrita. Los demás quedan con fondo transparente y etiqueta normal, y
     * los cinco textos conservan el color de su sección a plena saturación:
     * la barra no apaga nada con alfa.
     *
     * Se expone aparte de {@link #conectar} para que las capturas de
     * {@code RenderPantallasTest} pinten el mismo estado que la app, sin abrir
     * sesión (las preferencias están cifradas y en la JVM no se pueden usar).
     */
    public static void marcarDestino(View raiz, String destinoActual) {
        if (raiz == null) {
            return;
        }
        destacar(raiz, R.id.fondoNavProductos, R.id.txtNavProductos,
                PRODUCTOS.equals(destinoActual));
        destacar(raiz, R.id.fondoNavInformes, R.id.txtNavInformes,
                INFORMES.equals(destinoActual));
        destacar(raiz, R.id.fondoNavMas, R.id.txtNavMas, MAS.equals(destinoActual));
    }

    /** Fondo y etiqueta de un destino, activo o no. */
    private static void destacar(View raiz, int idFondo, int idEtiqueta, boolean activo) {
        View fondo = raiz.findViewById(idFondo);
        if (fondo instanceof MaterialCardView) {
            ((MaterialCardView) fondo).setCardBackgroundColor(activo
                    ? ContextCompat.getColor(raiz.getContext(), R.color.primary_container)
                    : Color.TRANSPARENT);
        }

        View etiqueta = raiz.findViewById(idEtiqueta);
        if (etiqueta instanceof TextView) {
            TextView texto = (TextView) etiqueta;
            Typeface base = texto.getTypeface() != null ? texto.getTypeface() : Typeface.DEFAULT;
            texto.setTypeface(base, activo ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    /**
     * Conecta un ítem con su pantalla.
     *
     * Si el destino pedido es el que ya se está viendo no se crea otra
     * activity: se vuelve arriba de la página, que es el comportamiento que
     * Material Design pide al re-tocar el destino activo.
     */
    private static void enlazar(View item, AppCompatActivity actividad, View raiz,
                                String destinoActual, String destino, Class<?> pantalla) {
        if (item == null) {
            return;
        }
        item.setOnClickListener(v -> {
            if (destino.equals(destinoActual)) {
                volverAlTope(raiz);
                return;
            }
            actividad.startActivity(new Intent(actividad, pantalla));
        });
    }

    /** Lleva al tope la primera vista con scroll; si no hay, no hace nada. */
    private static void volverAlTope(View raiz) {
        View conScroll = buscarConScroll(raiz);
        if (conScroll == null) {
            return;
        }
        if (conScroll instanceof RecyclerView) {
            ((RecyclerView) conScroll).smoothScrollToPosition(0);
        } else if (conScroll instanceof NestedScrollView) {
            ((NestedScrollView) conScroll).smoothScrollTo(0, 0);
        } else if (conScroll instanceof ScrollView) {
            ((ScrollView) conScroll).smoothScrollTo(0, 0);
        } else if (conScroll instanceof AdapterView) {
            ((AdapterView<?>) conScroll).setSelection(0);
        }
    }

    /** Primera vista con scroll del árbol, en orden de dibujo. */
    private static View buscarConScroll(View vista) {
        if (vista instanceof RecyclerView
                || vista instanceof NestedScrollView
                || vista instanceof ScrollView
                || vista instanceof AdapterView) {
            return vista;
        }
        if (vista instanceof ViewGroup) {
            ViewGroup grupo = (ViewGroup) vista;
            for (int i = 0; i < grupo.getChildCount(); i++) {
                View encontrada = buscarConScroll(grupo.getChildAt(i));
                if (encontrada != null) {
                    return encontrada;
                }
            }
        }
        return null;
    }
}
