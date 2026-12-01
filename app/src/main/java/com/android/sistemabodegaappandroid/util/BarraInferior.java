package com.android.sistemabodegaappandroid.util;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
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
 * Inicio, Productos, Informes y «Más» son pantallas de nivel superior y todas
 * muestran la misma barra (M3: destinos de posición fija, tres a cinco, siempre
 * con etiqueta). El escáner es una acción, no un destino: va al centro, con su
 * círculo de marca, y nunca se marca activo.
 *
 * Cada pantalla solo llama a {@link #conectar} con su destino actual y la barra
 * hace el resto: enlaza los cinco huecos, marca el activo, deshabilita los que
 * el rol no puede usar y, al re-tocar el destino en el que ya se está, vuelve
 * arriba de la página en lugar de apilar otra activity.
 */
public final class BarraInferior {

    /** Destinos de las pantallas de nivel superior. */
    public static final String INICIO = "inicio";
    public static final String PRODUCTOS = "productos";
    public static final String INFORMES = "informes";
    public static final String MAS = "mas";

    /** El escáner no es una pantalla de nivel superior: siempre abre. */
    private static final String ESCANEAR = "escanear";

    /** Alfa de un destino que el rol no tiene habilitado (sigue en su hueco). */
    private static final float ALFA_SIN_PERMISO = 0.38f;

    /**
     * Qué hace la barra con el permiso de un destino.
     *
     * En producción se consulta la sesión de {@link MainActivity}; las pruebas
     * la sustituyen porque el keystore cifrado no existe en la JVM.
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
        conectar(actividad, raiz, destinoActual,
                (item, permiso) -> habilitar(item, MainActivity.tienePermiso(item, permiso)));
    }

    /**
     * Enlaza la barra con la evaluación de permisos indicada.
     *
     * Es la misma que la de arriba con la sesión cifrada por defecto; el
     * parámetro existe porque el keystore no existe en la JVM y sin esto las
     * pruebas no podrían comprobar qué ve un rol sin permiso.
     */
    public static void conectar(AppCompatActivity actividad, View raiz, String destinoActual,
                                AplicadorDePermisos permisos) {
        if (actividad == null || raiz == null) {
            return;
        }
        AplicadorDePermisos evaluacion = permisos != null
                ? permisos
                : (item, permiso) -> habilitar(item, MainActivity.tienePermiso(item, permiso));
        String destino = destinoActual != null ? destinoActual : INICIO;

        enlazar(raiz.findViewById(R.id.navInicio), actividad, raiz, destino,
                INICIO, MainActivity.class);
        enlazar(raiz.findViewById(R.id.navProductos), actividad, raiz, destino,
                PRODUCTOS, ProductosActivity.class);
        enlazar(raiz.findViewById(R.id.navEscanear), actividad, raiz, destino,
                ESCANEAR, BarcodeScannerActivity.class);
        enlazar(raiz.findViewById(R.id.navInformes), actividad, raiz, destino,
                INFORMES, InformesActivity.class);
        enlazar(raiz.findViewById(R.id.navMas), actividad, raiz, destino,
                MAS, MasActivity.class);

        marcarDestino(raiz, destino);

        // RF-27: los cinco huecos se mantienen y cambia el estado, no el orden.
        // Inicio y «Más» no dependen de un módulo («Más» también cierra sesión).
        evaluacion.aplicar(raiz.findViewById(R.id.navProductos), Permisos.PRODUCTOS);
        evaluacion.aplicar(raiz.findViewById(R.id.navEscanear), Permisos.PRODUCTOS);
        evaluacion.aplicar(raiz.findViewById(R.id.navInformes), Permisos.INFORMES);
        habilitar(raiz.findViewById(R.id.navInicio), true);
        habilitar(raiz.findViewById(R.id.navMas), true);
    }

    /**
     * Deja un destino habilitado o, si el rol no lo tiene, deshabilitado con
     * alfa 0.38 y una descripción que lo explica. Nunca lo oculta: la barra
     * conserva los cinco huecos y las mismas coordenadas para todos los roles.
     */
    public static void habilitar(View item, boolean permitido) {
        if (item == null) {
            return;
        }
        item.setEnabled(permitido);
        item.setAlpha(permitido ? 1f : ALFA_SIN_PERMISO);
        if (permitido) {
            item.setContentDescription(null);
            return;
        }
        CharSequence nombre = etiquetaDe(item);
        String aviso = item.getContext().getString(R.string.nav_sin_permiso);
        item.setContentDescription(nombre != null ? nombre + " · " + aviso : aviso);
    }

    /** Texto visible del destino, para la descripción de «sin permiso». */
    private static CharSequence etiquetaDe(View item) {
        if (item instanceof TextView) {
            return ((TextView) item).getText();
        }
        if (item instanceof ViewGroup) {
            ViewGroup grupo = (ViewGroup) item;
            for (int i = 0; i < grupo.getChildCount(); i++) {
                CharSequence texto = etiquetaDe(grupo.getChildAt(i));
                if (texto != null && texto.length() > 0) {
                    return texto;
                }
            }
        }
        return null;
    }

    /**
     * Pinta los cinco huecos: el activo con pastilla {@code primary}, icono
     * blanco y etiqueta {@code primary} en negrita; el resto con icono y
     * etiqueta en {@code text_secondary}. Un solo lenguaje de color: el estado
     * se lee por la pastilla, no por el color de cada sección.
     *
     * El escáner no participa: es acción y conserva su círculo de marca.
     *
     * Se expone aparte de {@link #conectar} para que las capturas de
     * {@code RenderPantallasTest} pinten el mismo estado que la app, sin abrir
     * sesión (las preferencias están cifradas y en la JVM no se pueden usar).
     */
    public static void marcarDestino(View raiz, String destinoActual) {
        if (raiz == null) {
            return;
        }
        destacar(raiz, R.id.fondoNavInicio, R.id.iconoNavInicio, R.id.txtNavInicio,
                INICIO.equals(destinoActual));
        destacar(raiz, R.id.fondoNavProductos, R.id.iconoNavProductos, R.id.txtNavProductos,
                PRODUCTOS.equals(destinoActual));
        destacar(raiz, R.id.fondoNavInformes, R.id.iconoNavInformes, R.id.txtNavInformes,
                INFORMES.equals(destinoActual));
        destacar(raiz, R.id.fondoNavMas, R.id.iconoNavMas, R.id.txtNavMas,
                MAS.equals(destinoActual));

        // El escáner nunca se resalta: etiqueta neutra e icono en tinta.
        TextView etiquetaEscaneo = raiz.findViewById(R.id.txtNavEscanear);
        if (etiquetaEscaneo != null) {
            etiquetaEscaneo.setTextColor(ContextCompat.getColor(
                    raiz.getContext(), R.color.text_secondary));
            etiquetaEscaneo.setTypeface(etiquetaEscaneo.getTypeface(), Typeface.NORMAL);
        }
        ImageView iconoEscaneo = raiz.findViewById(R.id.iconoNavEscanear);
        if (iconoEscaneo != null) {
            tenido(iconoEscaneo, ContextCompat.getColor(raiz.getContext(), R.color.text_primary));
        }
    }

    /** Pastilla, icono y etiqueta de un destino de nivel superior. */
    private static void destacar(View raiz, int idFondo, int idIcono, int idEtiqueta,
                                 boolean activo) {
        View fondo = raiz.findViewById(idFondo);
        if (fondo instanceof MaterialCardView) {
            ((MaterialCardView) fondo).setCardBackgroundColor(activo
                    ? ContextCompat.getColor(raiz.getContext(), R.color.primary)
                    : Color.TRANSPARENT);
        }

        ImageView icono = raiz.findViewById(idIcono);
        if (icono != null) {
            tenido(icono, ContextCompat.getColor(raiz.getContext(),
                    activo ? R.color.white : R.color.text_secondary));
        }

        View etiqueta = raiz.findViewById(idEtiqueta);
        if (etiqueta instanceof TextView) {
            TextView texto = (TextView) etiqueta;
            texto.setTextColor(ContextCompat.getColor(raiz.getContext(),
                    activo ? R.color.primary : R.color.text_secondary));
            Typeface base = texto.getTypeface() != null ? texto.getTypeface() : Typeface.DEFAULT;
            texto.setTypeface(base, activo ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    /** Repinta el icono con un color del tema (el vector es monocromo). */
    private static void tenido(ImageView icono, int color) {
        ImageViewCompat.setImageTintList(icono, ColorStateList.valueOf(color));
    }

    /**
     * Conecta un ítem con su pantalla.
     *
     * Si el destino pedido es el que ya se está viendo no se crea otra
     * activity: se vuelve arriba de la página, que es el comportamiento que
     * Material Design pide al re-tocar el destino activo. Para el resto se usa
     * CLEAR_TOP + SINGLE_TOP: se reutiliza la pantalla que ya está en la tarea
     * en vez de apilar una copia.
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
            Intent intent = new Intent(actividad, pantalla);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            actividad.startActivity(intent);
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
