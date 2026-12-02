package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * La exportación del informe de stock a PDF se escribe en el hilo de consultas,
 * donde una excepción runtime no llega a la pantalla: el executor la traga y el
 * usuario ve "Generando informe PDF..." sin que pase nada.
 *
 * El defecto que cubre este test: cerrar el PdfDocument antes de escribir la
 * copia de respaldo hace que writeTo lance IllegalStateException y que el
 * archivo nunca se guarde. Por eso se verifica el orden sobre el fuente, igual
 * que el resto de tests de contratos de esta pantalla.
 */
public class InformePdfTest {

    private static final String ACTIVIDAD = "InformesActivity.java";

    /** El documento se cierra en un finally, después de intentar escribir. */
    @Test
    public void elDocumentoSeCierraEnUnFinallyDespuesDeEscribir() throws IOException {
        String generacion = seccion("private File generarDocumentoPdf", "private File guardarPdf");

        assertTrue("el cierre del PdfDocument debe quedar en un finally",
                generacion.contains("finally"));
        assertTrue("el cierre debe ser pdfDocument.close()",
                generacion.contains("pdfDocument.close()"));
    }

    /** guardarPdf solo escribe: ningún close() antes del writeTo. */
    @Test
    public void guardarPdfNoCierraElDocumentoAntesDeEscribir() throws IOException {
        String guardado = seccion("private File guardarPdf", "private void mostrarDialogoPdfDescargado");

        assertTrue("guardarPdf debe escribir el documento", guardado.contains("pdfDocument.writeTo"));
        assertFalse("guardarPdf no debe cerrar el documento: writeTo fallaría después",
                guardado.contains("close()"));
    }

    /** Hay respaldo en el almacenamiento de la app si Descargas no acepta. */
    @Test
    public void laEscrituraTieneRespaldoEnElAlmacenamientoDeLaApp() throws IOException {
        String guardado = seccion("private File guardarPdf", "private void mostrarDialogoPdfDescargado");

        assertTrue("debe intentar primero la carpeta pública de descargas",
                guardado.contains("Environment.DIRECTORY_DOWNLOADS"));
        assertTrue("debe respaldar en el almacenamiento de la app",
                guardado.contains("getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)"));
    }

    /** Si ninguna ubicación acepta el archivo, el usuario se entera. */
    @Test
    public void elFalloDeEscrituraSeMuestraAlUsuario() throws IOException {
        String fuente = leer();

        assertTrue("el fallo de escritura debe avisar con un string de recursos",
                fuente.contains("informe_pdf_no_se_pudo_guardar"));
        assertTrue("el aviso tiene que poder mostrarse desde el hilo de consultas",
                fuente.contains("private void avisar(String mensaje)"));
    }

    /** El diálogo informa la ubicación real, que puede no ser Descargas. */
    @Test
    public void elDialogoInformaLaUbicacionRealDelArchivo() throws IOException {
        String fuente = leer();

        assertTrue("el diálogo debe distinguir Descargas del almacenamiento de la app",
                fuente.contains("informe_pdf_ubicacion_app"));
        assertFalse("no debe quedar la ubicación fija en Descargas",
                fuente.contains("\\nUbicación: Descargas"));
    }

    private String seccion(String desde, String hasta) throws IOException {
        String fuente = leer();
        int inicio = fuente.indexOf(desde);
        int fin = fuente.indexOf(hasta);
        assertTrue("no se encontró " + desde + " en " + ACTIVIDAD, inicio >= 0);
        assertTrue("no se encontró " + hasta + " en " + ACTIVIDAD, fin > inicio);
        return fuente.substring(inicio, fin);
    }

    private String leer() throws IOException {
        Path archivo = buscarArchivo(ACTIVIDAD);
        assertNotNull("No se encontró " + ACTIVIDAD, archivo);
        return new String(Files.readAllBytes(archivo), StandardCharsets.UTF_8);
    }

    private Path buscarArchivo(String nombre) throws IOException {
        Path directorio = Paths.get(System.getProperty("user.dir"));
        List<Path> raices = new ArrayList<>();
        Path src = directorio.resolve("src");
        if (Files.isDirectory(src)) {
            raices.add(src);
        }
        raices.add(directorio);
        if (directorio.getParent() != null) {
            raices.add(directorio.getParent());
        }

        for (Path raiz : raices) {
            Path encontrado = buscarEn(raiz, nombre);
            if (encontrado != null) {
                return encontrado;
            }
        }
        return null;
    }

    private Path buscarEn(Path raiz, String nombre) throws IOException {
        if (!Files.isDirectory(raiz)) {
            return null;
        }
        try (Stream<Path> flujo = Files.walk(raiz)) {
            return flujo
                    .filter(Files::isRegularFile)
                    .filter(f -> f.getFileName().toString().equals(nombre))
                    .filter(f -> !f.toString().replace('\\', '/').contains("/build/"))
                    .filter(f -> !f.toString().replace('\\', '/').contains("/.git/"))
                    .filter(f -> !f.toString().replace('\\', '/').contains("/.gradle/"))
                    .findFirst()
                    .orElse(null);
        }
    }
}
