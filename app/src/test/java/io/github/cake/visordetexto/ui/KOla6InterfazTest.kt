package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.lectores.LectorZip
import io.github.cake.visordetexto.core.html.AvisosHtmlPagina
import io.github.cake.visordetexto.core.zip.ElementoCarpeta
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.NOMBRE_NO_SEGURAS_ZIP
import io.github.cake.visordetexto.core.zip.ResultadoIndice
import io.github.cake.visordetexto.core.zip.contenidoDeCarpeta
import io.github.cake.visordetexto.core.zip.leerIndiceZip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** K-ola6: lógica pura del explorador ZIP, de la herramienta de copia y de la vista de página HTML. */
class KOla6InterfazTest {

    private var posicion = 0

    private fun entrada(
        nombre: String,
        tamano: Long = 10,
        fecha: String = "2024-01-02 03:04",
        observaciones: List<String> = emptyList(),
    ) = EntradaZip(
        posicion = posicion++,
        nombre = nombre,
        ocurrencia = 0,
        carpeta = nombre.endsWith("/"),
        sinComprimir = tamano,
        comprimido = tamano / 2,
        fecha = fecha,
        cifrado = "cifrado" in observaciones,
        metodo = 8,
        observaciones = observaciones,
        offsetLocal = 0,
        crc32 = 0,
        utf8 = true,
    )

    private fun zipBytes(vararg entradas: Pair<String, ByteArray>): ByteArray {
        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { z ->
            for ((nombre, datos) in entradas) {
                z.putNextEntry(ZipEntry(nombre))
                z.write(datos)
                z.closeEntry()
            }
        }
        return salida.toByteArray()
    }

    // ---- Explorador ----

    @Test
    fun KOla6_descripcionCompletaDeCarpetasYArchivos() {
        assertEquals("Carpeta fotos, 12 elementos", descripcionElementoZip(ElementoCarpeta.Subcarpeta("fotos", "fotos", 12)))
        assertEquals("Carpeta a, 1 elemento", descripcionElementoZip(ElementoCarpeta.Subcarpeta("a", "a", 1)))
        val pdf = entrada("docs/informe.pdf", tamano = 2L * 1024 * 1024)
        assertEquals("Archivo informe.pdf, 2,0 MiB", descripcionElementoZip(ElementoCarpeta.Archivo("informe.pdf", "docs/informe.pdf", pdf)))
        val raro = entrada("x.bin", tamano = 3, observaciones = listOf("cifrado", "posible bomba"))
        assertEquals(
            "Archivo x.bin, 3 B, observaciones: cifrado, posible bomba",
            descripcionElementoZip(ElementoCarpeta.Archivo("x.bin", "x.bin", raro)),
        )
        val grupo = ElementoCarpeta.Subcarpeta(NOMBRE_NO_SEGURAS_ZIP, "\u0000no-seguras", 2, insegura = true)
        assertTrue(descripcionElementoZip(grupo).endsWith("advertencia"))
    }

    @Test
    fun KOla6_resumenDeTodoElZipCuentaCarpetasDeducidas() {
        // "a/" es carpeta explícita; "x/y/" se deducen de "x/y/z.txt"; "../fuera.txt" no aporta carpetas.
        val bytes = zipBytes(
            "a/" to ByteArray(0), "a/b.txt" to "hola".toByteArray(), "c.txt" to ByteArray(3000),
            "x/y/z.txt" to "z".toByteArray(), "../fuera.txt" to "f".toByteArray(),
        )
        val indice = leerIndiceZip(ByteArrayInputStream(bytes)) as ResultadoIndice.Exito
        val doc = (LectorZip().leer(ByteArrayInputStream(bytes), Limites()) as ResultadoLectura.Exito).documento
        val parrafo = doc.bloques.filterIsInstance<Parrafo>().first().tramos.joinToString("") { it.texto }
        val resumen = resumenZip(indice.entradas)
        assertTrue(resumen, resumen.startsWith("Todo el ZIP: 4 archivos, 3 carpetas. "))
        // Los tamaños coinciden con los de la tabla clásica (que solo cuenta las carpetas explícitas).
        assertEquals(parrafo.substringAfter(". "), resumen.substringAfter(". "))
        val uno = leerIndiceZip(ByteArrayInputStream(zipBytes("d/e.txt" to "e".toByteArray()))) as ResultadoIndice.Exito
        assertTrue(resumenZip(uno.entradas).startsWith("Todo el ZIP: 1 archivo, 1 carpeta. "))
    }

    @Test
    fun KOla6_filtroPorNombreSinDistinguirMayusculas() {
        val entradas = listOf(entrada("Informe.PDF"), entrada("notas.txt"), entrada("fotos/a.png"))
        val raiz = contenidoDeCarpeta(entradas, "")
        assertEquals(listOf("Informe.PDF", "fotos"), filtrarElementosZip(raiz, "F").map { it.nombre }.sorted())
        assertEquals(listOf("Informe.PDF"), filtrarElementosZip(raiz, "inFORME").map { it.nombre })
        assertEquals(raiz, filtrarElementosZip(raiz, "   "))
        assertTrue(filtrarElementosZip(raiz, "zzz").isEmpty())
        // Solo la carpeta actual: "a.png" está dentro de fotos y no aparece en la raíz.
        assertTrue(filtrarElementosZip(raiz, "a.png").isEmpty())
    }

    @Test
    fun KOla6_ordenConCarpetasPrimeroYEmpatesPorNombre() {
        val entradas = listOf(
            entrada("b.txt", tamano = 5, fecha = "2024-05-01 10:00"),
            entrada("A.txt", tamano = 50, fecha = "2023-01-01 10:00"),
            entrada("c.txt", tamano = 50, fecha = ""),
            entrada("zeta/x.txt"),
            entrada("../fuera.txt"),
        )
        val raiz = contenidoDeCarpeta(entradas, "")
        val nombre = ordenarElementosZip(raiz, OrdenZip.NOMBRE).map { it.nombre }
        assertEquals(listOf(NOMBRE_NO_SEGURAS_ZIP, "zeta", "A.txt", "b.txt", "c.txt"), nombre)
        assertEquals(listOf(NOMBRE_NO_SEGURAS_ZIP, "zeta", "A.txt", "c.txt", "b.txt"), ordenarElementosZip(raiz, OrdenZip.TAMANO).map { it.nombre })
        assertEquals(listOf(NOMBRE_NO_SEGURAS_ZIP, "zeta", "b.txt", "A.txt", "c.txt"), ordenarElementosZip(raiz, OrdenZip.FECHA).map { it.nombre })
    }

    @Test
    fun KOla6_tituloDeArchivoAbiertoDesdeZip() {
        assertEquals("informe.pdf · en datos.zip", tituloDesdeZip("informe.pdf", "datos.zip"))
        assertEquals("1 elemento", textoElementos(1))
        assertEquals("0 elementos", textoElementos(0))
        assertNull(textoObservaciones(entrada("a.txt")))
    }

    // ---- Herramienta "Guardar copia del archivo" ----

    @Test
    fun KOla6_guardarCopiaSoloDisponibleDesdeUnZip() {
        for (ruta in RutaVista.values()) for (f in listOf<FormatoDocumento?>(null) + FormatoDocumento.values()) {
            val fuera = estadoHerramientas(ruta, f, false, null).first { it.herramienta == Herramienta.GUARDAR_COPIA_ZIP }
            assertFalse("$ruta $f", fuera.disponible)
            val sinArchivo = f == null && ruta == RutaVista.OTRA
            assertEquals("$ruta $f", if (sinArchivo) "Abre un archivo primero." else MOTIVO_SOLO_ZIP, fuera.motivo)
        }
        val dentro = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null, desdeZip = true)
            .first { it.herramienta == Herramienta.GUARDAR_COPIA_ZIP }
        assertTrue(dentro.disponible)
        assertNull(dentro.motivo)
        assertEquals("Solo para archivos abiertos desde un ZIP.", MOTIVO_SOLO_ZIP)
        assertEquals("Guardar copia del archivo", Herramienta.GUARDAR_COPIA_ZIP.etiqueta)
        assertEquals(TemaAyuda.GUARDAR_COPIA_ZIP, temaAyudaDe(Herramienta.GUARDAR_COPIA_ZIP))
        // El resto de las herramientas no cambia por venir de un ZIP.
        val a = estadoHerramientas(RutaVista.TEXTO, FormatoDocumento.TXT, false, 10L)
        val b = estadoHerramientas(RutaVista.TEXTO, FormatoDocumento.TXT, false, 10L, desdeZip = true)
        assertEquals(a.filter { it.herramienta != Herramienta.GUARDAR_COPIA_ZIP }, b.filter { it.herramienta != Herramienta.GUARDAR_COPIA_ZIP })
    }

    @Test
    fun KOla6_textosDeAyudaHonestos() {
        val copia = TextosAyuda.de(TemaAyuda.GUARDAR_COPIA_ZIP).completo
        for (s in listOf("memoria temporal", "20 MiB", "se borra al cerrar", "reducción de riesgo", "no una garantía")) assertTrue(s, copia.contains(s))
        val pagina = TextosAyuda.de(TemaAyuda.VISTA_PAGINA_HTML).completo
        for (s in listOf("JavaScript desactivado", "sin acceso a los archivos", "sin cargas externas", "Los enlaces no se abren solos", "reducción de riesgo, no una garantía", "tema oscuro", "fuentes de la aplicación")) {
            assertTrue(s, pagina.contains(s))
        }
        val explorador = TextosAyuda.de(TemaAyuda.EXPLORADOR_ZIP).completo
        assertTrue(explorador.contains("solo la carpeta que estás viendo"))
        assertTrue(explorador.contains("Ver como tabla"))
    }

    // ---- Vista de página ----

    @Test
    fun KOla6_avisoDePaginaConConteos() {
        assertNull(textoAvisosPagina(AvisosHtmlPagina()))
        assertEquals("No se ejecutan 2 scripts ni se cargan 4 recursos externos.", textoAvisosPagina(AvisosHtmlPagina(2, 4, 0)))
        assertEquals("No se ejecuta 1 script.", textoAvisosPagina(AvisosHtmlPagina(1, 0, 0)))
        assertEquals("No se carga 1 recurso externo.", textoAvisosPagina(AvisosHtmlPagina(0, 1, 0)))
        assertEquals(
            "No se ejecuta 1 script, no se cargan 2 recursos externos ni se envía 1 formulario.",
            textoAvisosPagina(AvisosHtmlPagina(1, 2, 1)),
        )
        assertEquals("No se envían 3 formularios.", textoAvisosPagina(AvisosHtmlPagina(0, 0, 3)))
    }

    @Test
    fun KOla6_enlacesSoloHttpHttpsYMailto() {
        assertEquals(AccionEnlace.NAVEGADOR, accionEnlace("https://ejemplo.org/a?b=1"))
        assertEquals(AccionEnlace.NAVEGADOR, accionEnlace("http://ejemplo.org"))
        assertEquals(AccionEnlace.NAVEGADOR, accionEnlace("HTTPS://EJEMPLO.ORG"))
        assertEquals(AccionEnlace.CORREO, accionEnlace("mailto:alguien@ejemplo.org"))
        for (u in listOf(
            "javascript:alert(1)", "intent://x#Intent;scheme=http;end", "file:///sdcard/a.txt", "content://a/b",
            "data:text/html,hola", " https://ejemplo.org", "https://ejemplo.org\n", "http://", "mailto:", "",
            "ftp://ejemplo.org",
        )) {
            assertEquals(u, AccionEnlace.NO_PERMITIDO, accionEnlace(u))
        }
        assertTrue(TEXTO_DIALOGO_ENLACE.contains("fuera de la aplicación"))
    }
}
