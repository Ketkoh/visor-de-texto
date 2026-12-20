package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.EscritorMarkdown
import io.github.cake.visordetexto.core.documento.EscritorTxt
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.ImagenesK54
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.TipoImagen
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.exito
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.flujo
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K55EpubTest {
    private val lector = LectorEpub()
    private val cab = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    private val xhtmlTipo = "application/xhtml+xml"
    private val aesAlgoritmo = "http://www.w3.org/2001/04/xmlenc#aes128-cbc"
    private val idpfAlgoritmo = "http://www.idpf.org/2008/embedding"

    // ---- constructores de EPUB en memoria ----

    private fun xhtml(cuerpo: String, titulo: String = "Capítulo") =
        "$cab<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>$titulo</title></head><body>$cuerpo</body></html>"

    private fun contenedor(rutaOpf: String) =
        "$cab<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles>" +
            "<rootfile full-path=\"$rutaOpf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>"

    private class Item(val id: String, val href: String, val tipo: String = "application/xhtml+xml")

    private fun opf(
        items: List<Item>,
        spine: List<String>,
        titulo: String? = "El libro",
        autor: String? = "Ana Autora",
        extraMetadatos: String = "",
        prefijo: String = cab,
    ): String {
        val meta = (titulo?.let { "<dc:title>$it</dc:title>" } ?: "") + (autor?.let { "<dc:creator>$it</dc:creator>" } ?: "")
        return "$prefijo<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"id\">" +
            "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"id\">urn:x</dc:identifier>$meta$extraMetadatos</metadata>" +
            "<manifest>" + items.joinToString("") { "<item id=\"${it.id}\" href=\"${it.href}\" media-type=\"${it.tipo}\"/>" } + "</manifest>" +
            "<spine>" + spine.joinToString("") { "<itemref idref=\"$it\"/>" } + "</spine></package>"
    }

    private fun epubDe(
        rutaOpf: String,
        opfXml: String?,
        vararg entradas: Pair<String, ByteArray>,
        contenedorXml: String? = contenedor(rutaOpf),
        mimetype: String? = "application/epub+zip",
    ): ByteArray {
        val e = ArrayList<Pair<String, ByteArray>>()
        mimetype?.let { e.add("mimetype" to it.toByteArray()) }
        contenedorXml?.let { e.add("META-INF/container.xml" to it.toByteArray()) }
        opfXml?.let { e.add(rutaOpf to it.toByteArray()) }
        e.addAll(entradas)
        return ApoyoK14.zip(e)
    }

    private fun par(ruta: String, contenido: String) = ruta to contenido.toByteArray()

    /** EPUB 3 mínimo: dos capítulos en OEBPS/. */
    private fun epubMinimo(): ByteArray = epubDe(
        "OEBPS/content.opf",
        opf(
            listOf(Item("c2", "c2.xhtml"), Item("c1", "c1.xhtml")),
            listOf("c1", "c2"),
        ),
        // El ZIP trae primero el capítulo 2; el spine manda.
        par("OEBPS/c2.xhtml", xhtml("<h1>Segundo</h1><p>Texto dos.</p>")),
        par("OEBPS/c1.xhtml", xhtml("<h1>Primero</h1><p>Texto <b>uno</b>.</p><ul><li>a</li><li>b</li></ul>")),
    )

    private fun leer(b: ByteArray, l: Limites = Limites()) = lector.leer(flujo(b), l)

    private fun error(r: ResultadoLectura): ResultadoLectura.Error {
        assertTrue("Se esperaba Error y fue $r", r is ResultadoLectura.Error)
        return r as ResultadoLectura.Error
    }

    private fun detalles(d: Documento) = d.avisos.map { it.detalle }

    private fun textoDe(b: Bloque): String = when (b) {
        is Encabezado -> b.tramos.joinToString("") { it.texto }
        is Parrafo -> b.tramos.joinToString("") { it.texto }
        else -> ""
    }

    private fun textos(d: Documento) = d.bloques.map { textoDe(it) }.filter { it.isNotEmpty() }

    private val png = ImagenesK54.pngReal(4, 3)

    // ---- A2: EPUB 3 mínimo ----

    @Test
    fun K55_epub3Minimo_bloquesEnOrdenDelSpineConSeparador() {
        val d = exito(leer(epubMinimo()))
        assertEquals(FormatoDocumento.EPUB, d.metadatos.formatoOrigen)
        assertEquals(1, (d.bloques[0] as Encabezado).nivel)
        assertEquals("Primero", textoDe(d.bloques[0]))
        assertEquals(listOf(Tramo("Texto "), Tramo("uno", negrita = true), Tramo(".")), (d.bloques[1] as Parrafo).tramos)
        val lista = d.bloques[2] as Lista
        assertEquals(2, lista.elementos.size)
        assertEquals(Separador, d.bloques[3])
        assertEquals("Segundo", textoDe(d.bloques[4]))
        assertEquals("Texto dos.", textoDe(d.bloques[5]))
        assertEquals(6, d.bloques.size)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K55_epub3Minimo_tituloYAutorEnMetadatos() {
        val m = exito(leer(epubMinimo())).metadatos
        assertEquals("El libro", m.titulo)
        assertEquals("Ana Autora", m.autor)
    }

    @Test
    fun K55_metadatos_variosAutoresSeUnenYTituloVacioEsNulo() {
        val o = opf(listOf(Item("c1", "c1.xhtml")), listOf("c1"), titulo = "  ", autor = "Ana", extraMetadatos = "<dc:creator>Beto</dc:creator>")
        val d = exito(leer(epubDe("OEBPS/content.opf", o, par("OEBPS/c1.xhtml", xhtml("<p>x</p>")))))
        assertNull(d.metadatos.titulo)
        assertEquals("Ana, Beto", d.metadatos.autor)
    }

    @Test
    fun K55_epub2ConNcxYDoctypePublico_seLee() {
        val cap = "$cab<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.1//EN\" \"http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd\">" +
            "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>t</title></head><body><p>Hola EPUB 2</p></body></html>"
        val o = opf(listOf(Item("c1", "c1.xhtml"), Item("ncx", "toc.ncx", "application/x-dtbncx+xml")), listOf("c1"), prefijo = cab)
            .replace("version=\"3.0\"", "version=\"2.0\"").replace("<spine>", "<spine toc=\"ncx\">")
        val d = exito(leer(epubDe("content.opf", o, par("c1.xhtml", cap), par("toc.ncx", "<ncx/>"))))
        assertEquals(listOf("Hola EPUB 2"), textos(d))
    }

    @Test
    fun K55_scriptsEstilosYEnlacesAHojasNoAparecenEnElTexto() {
        val cap = xhtml("<script>alert('x')</script><style>p{color:red}</style><p>Visible</p><link rel=\"stylesheet\" href=\"http://x/e.css\"/>")
        val d = exito(leer(epubDe("c.opf", opf(listOf(Item("c1", "c1.xhtml")), listOf("c1")), par("c1.xhtml", cap))))
        assertEquals(listOf("Visible"), textos(d))
    }

    // ---- A3: rutas ----

    @Test
    fun K55_rutas_opfEnSubcarpetaHrefConPuntosPuntoEspacioYFragmento() {
        val o = opf(
            listOf(Item("a", "text/cap%201.xhtml#seccion"), Item("b", "../extra/b.xhtml")),
            listOf("a", "b"),
        )
        val b = epubDe(
            "OEBPS/content/libro.opf", o,
            par("OEBPS/content/text/cap 1.xhtml", xhtml("<p>A</p>")),
            par("OEBPS/extra/b.xhtml", xhtml("<p>B</p>")),
        )
        val d = exito(leer(b))
        assertEquals(listOf("A", "B"), textos(d))
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K55_rutas_hrefAbsolutoDesdeLaRaizDelPaquete() {
        val o = opf(listOf(Item("a", "/OEBPS/a.xhtml")), listOf("a"))
        val d = exito(leer(epubDe("OEBPS/content.opf", o, par("OEBPS/a.xhtml", xhtml("<p>A</p>")))))
        assertEquals(listOf("A"), textos(d))
    }

    @Test
    fun K55_rutas_queEscapanDelPaqueteNoSeLeenYElRestoSi() {
        val items = listOf(
            Item("ok", "ok.xhtml"),
            Item("e1", "../../fuera.xhtml"),
            Item("e2", "http://ejemplo.org/x.xhtml"),
            Item("e3", "file:///etc/passwd"),
            Item("e4", "..\\fuera.xhtml"),
            Item("falta", "no_existe.xhtml"),
        )
        val o = opf(items, items.map { it.id })
        val b = epubDe(
            "OEBPS/content.opf", o,
            par("OEBPS/ok.xhtml", xhtml("<p>OK</p>")),
            // Un archivo que sí existe en la raíz del ZIP no debe leerse por escape de ruta.
            par("fuera.xhtml", xhtml("<p>NO DEBE LEERSE</p>")),
        )
        val d = exito(leer(b))
        assertEquals(listOf("OK"), textos(d))
        assertEquals(listOf("Se omitieron 5 capítulos que no se pudieron leer"), detalles(d))
        assertEquals(CodigoAviso.CONTENIDO_OMITIDO, d.avisos.single().codigo)
    }

    @Test
    fun K55_rutas_unSoloCapituloOmitidoUsaSingular() {
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml")), listOf("a", "b"))
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", xhtml("<p>A</p>")))))
        assertEquals(listOf("Se omitió 1 capítulo que no se pudo leer"), detalles(d))
    }

    @Test
    fun K55_rutas_capituloQueNoEsHtmlSeOmiteConAviso() {
        val o = opf(
            listOf(Item("a", "a.xhtml"), Item("img", "portada.svg", "image/svg+xml")),
            listOf("img", "a"),
        )
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", xhtml("<p>A</p>")), par("portada.svg", "<svg/>"))))
        assertEquals(listOf("A"), textos(d))
        assertEquals(listOf("Se omitió 1 capítulo que no se pudo leer"), detalles(d))
    }

    @Test
    fun K55_resolverRutaPaquete_casosBorde() {
        assertEquals("OEBPS/a/b.xhtml", rutaEpub("OEBPS/c", "../a/b.xhtml"))
        assertEquals("a b.xhtml", rutaEpub("", "a%20b.xhtml#x"))
        assertEquals("a+b.xhtml", rutaEpub("", "a+b.xhtml"))
        assertEquals("ñ.xhtml", rutaEpub("", "%C3%B1.xhtml"))
        assertEquals("a%zz.xhtml", rutaEpub("", "a%zz.xhtml"))
        assertEquals("a.xhtml", rutaEpub("", "a.xhtml?x=1"))
        assertNull(rutaEpub("", "../x"))
        assertNull(rutaEpub("OEBPS", "../../x"))
        assertNull(rutaEpub("", "%2e%2e/x"))
        assertNull(rutaEpub("", "#solo-fragmento"))
        assertNull(rutaEpub("", "data:text/html,hola"))
        assertNull(rutaEpub("", "a%5Cb"))
        assertNull(rutaEpub("", "a%00b"))
        // El comportamiento de DOCX no cambia.
        assertEquals("word/media/x.png", rutaDentroDelPaquete("media/x.png"))
        assertEquals("word/media/x.png", rutaDentroDelPaquete("/word/media/x.png"))
        assertNull(rutaDentroDelPaquete("../../x.png"))
    }

    // ---- A4: DRM ----

    private fun encriptacion(algoritmo: String, uri: String) =
        "$cab<encryption xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\" xmlns:enc=\"http://www.w3.org/2001/04/xmlenc#\">" +
            "<enc:EncryptedData><enc:EncryptionMethod Algorithm=\"$algoritmo\"/><enc:CipherData><enc:CipherReference URI=\"$uri\"/>" +
            "</enc:CipherData></enc:EncryptedData></encryption>"

    private fun epubConEncriptacion(xml: String): ByteArray = epubDe(
        "OEBPS/content.opf",
        opf(listOf(Item("c1", "c1.xhtml")), listOf("c1")),
        par("OEBPS/c1.xhtml", xhtml("<p>Texto</p>")),
        par("OEBPS/fuentes/f.otf", "FUENTE"),
        par("META-INF/encryption.xml", xml),
    )

    @Test
    fun K55_drm_encryptionQueCifraUnCapituloEsCifrado() {
        val e = error(leer(epubConEncriptacion(encriptacion(aesAlgoritmo, "OEBPS/c1.xhtml"))))
        assertEquals(CodigoError.CIFRADO, e.codigo)
        assertEquals("El libro está protegido con DRM y no se puede abrir", e.detalle)
    }

    @Test
    fun K55_drm_algoritmoDeCifradoEnCualquierEntradaEsCifrado() {
        val e = error(leer(epubConEncriptacion(encriptacion(aesAlgoritmo, "OEBPS/fuentes/f.otf"))))
        assertEquals(CodigoError.CIFRADO, e.codigo)
    }

    @Test
    fun K55_drm_soloOfuscacionDeFuentesSeLee() {
        val d = exito(leer(epubConEncriptacion(encriptacion(idpfAlgoritmo, "OEBPS/fuentes/f.otf"))))
        assertEquals(listOf("Texto"), textos(d))
        val adobe = exito(leer(epubConEncriptacion(encriptacion("http://ns.adobe.com/pdf/enc#RC", "OEBPS/fuentes/f.otf"))))
        assertEquals(listOf("Texto"), textos(adobe))
    }

    @Test
    fun K55_drm_ofuscacionSobreUnCapituloDelSpineEsCifrado() {
        val e = error(leer(epubConEncriptacion(encriptacion(idpfAlgoritmo, "OEBPS/c1.xhtml"))))
        assertEquals(CodigoError.CIFRADO, e.codigo)
    }

    // ---- A5: paquete dañado y XXE ----

    @Test
    fun K55_danado_sinContainerXml() {
        val b = epubDe("c.opf", opf(listOf(Item("a", "a.xhtml")), listOf("a")), par("a.xhtml", xhtml("<p>A</p>")), contenedorXml = null)
        assertEquals(CodigoError.DANADO, error(leer(b)).codigo)
    }

    @Test
    fun K55_danado_containerSinRootfileOConOpfInexistente() {
        val vacio = "$cab<container xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles/></container>"
        val sinRoot = epubDe("c.opf", opf(listOf(Item("a", "a.xhtml")), listOf("a")), contenedorXml = vacio)
        assertEquals(CodigoError.DANADO, error(leer(sinRoot)).codigo)
        val sinOpf = epubDe("c.opf", null, par("a.xhtml", xhtml("<p>A</p>")))
        assertEquals(CodigoError.DANADO, error(leer(sinOpf)).codigo)
    }

    @Test
    fun K55_danado_spineVacio() {
        val e = error(leer(epubDe("c.opf", opf(listOf(Item("a", "a.xhtml")), emptyList()), par("a.xhtml", xhtml("<p>A</p>")))))
        assertEquals(CodigoError.DANADO, e.codigo)
        assertTrue(e.detalle.contains("spine"))
    }

    @Test
    fun K55_danado_ningunCapituloLegible() {
        val e = error(leer(epubDe("c.opf", opf(listOf(Item("a", "a.xhtml")), listOf("a")))))
        assertEquals(CodigoError.DANADO, e.codigo)
    }

    @Test
    fun K55_danado_noEsUnZipNiTieneBytes() {
        assertEquals(CodigoError.DANADO, error(leer("esto no es un zip".toByteArray())).codigo)
        assertEquals(CodigoError.DANADO, error(leer(ByteArray(0))).codigo)
    }

    @Test
    fun K55_danado_opfOContainerXmlMalFormadosNoLanzan() {
        val opfRoto = epubDe("c.opf", "<package><manifest>", par("a.xhtml", xhtml("<p>A</p>")))
        assertEquals(CodigoError.DANADO, error(leer(opfRoto)).codigo)
        val contRoto = epubDe("c.opf", opf(listOf(Item("a", "a.xhtml")), listOf("a")), contenedorXml = "<container>")
        assertEquals(CodigoError.DANADO, error(leer(contRoto)).codigo)
    }

    @Test
    fun K55_xxe_opfConDoctypeYEntidadSeRechaza() {
        val doctype = "$cab<!DOCTYPE package [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"), titulo = "&xxe;", prefijo = doctype)
        val e = error(leer(epubDe("c.opf", o, par("a.xhtml", xhtml("<p>A</p>")))))
        assertEquals(CodigoError.DANADO, e.codigo)
        assertFalse(e.detalle.contains("root:"))
    }

    @Test
    fun K55_xxe_containerYEncryptionConDoctypeSeRechazan() {
        val doctype = "$cab<!DOCTYPE x [<!ENTITY a \"b\">]>"
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"))
        val c = epubDe("c.opf", o, par("a.xhtml", xhtml("<p>A</p>")), contenedorXml = contenedor("c.opf").replace(cab, doctype))
        assertEquals(CodigoError.DANADO, error(leer(c)).codigo)
        val enc = epubDe("c.opf", o, par("a.xhtml", xhtml("<p>A</p>")), par("META-INF/encryption.xml", doctype + "<encryption/>"))
        assertEquals(CodigoError.DANADO, error(leer(enc)).codigo)
    }

    @Test
    fun K55_xxe_capituloConSubconjuntoDtdSeOmiteConAvisoYElRestoSeLee() {
        val malo = "$cab<!DOCTYPE html [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><html><body><p>&xxe; MALO</p></body></html>"
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml")), listOf("a", "b"))
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", malo), par("b.xhtml", xhtml("<p>BUENO</p>")))))
        assertEquals(listOf("BUENO"), textos(d))
        assertEquals(listOf("Se omitió 1 capítulo que no se pudo leer"), detalles(d))
    }

    // ---- A6: límites ----

    private fun capituloDeParrafos(n: Int, prefijo: String) = xhtml((1..n).joinToString("") { "<p>$prefijo$it</p>" })

    @Test
    fun K55_limites_maxBloquesCortaEnElPrimerCapituloConAviso() {
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"))
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", capituloDeParrafos(10, "p"))), Limites(maxBloques = 3)))
        assertEquals(3, d.bloques.size)
        val a = d.avisos.single()
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, a.codigo)
        assertEquals("El libro se cortó al alcanzar el máximo de bloques", a.detalle)
    }

    @Test
    fun K55_limites_maxBloquesCortaEntreCapitulosSinSeparadorColgante() {
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml"), Item("c", "c.xhtml")), listOf("a", "b", "c"))
        val b = epubDe(
            "c.opf", o,
            par("a.xhtml", capituloDeParrafos(2, "a")),
            par("b.xhtml", capituloDeParrafos(5, "b")),
            par("c.xhtml", capituloDeParrafos(5, "c")),
        )
        val d = exito(leer(b, Limites(maxBloques = 5)))
        assertEquals(5, d.bloques.size)
        assertEquals(Separador, d.bloques[2])
        assertFalse(d.bloques.last() is Separador)
        assertEquals(1, d.avisos.count { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
        // Sin recorte no hay aviso.
        assertTrue(exito(leer(b)).avisos.none { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K55_limites_capituloQueLlenaExactoElTopeYLuegoOtroCorta() {
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml")), listOf("a", "b"))
        val b = epubDe("c.opf", o, par("a.xhtml", capituloDeParrafos(4, "a")), par("b.xhtml", capituloDeParrafos(2, "b")))
        val d = exito(leer(b, Limites(maxBloques = 4)))
        assertEquals(4, d.bloques.size)
        assertEquals(1, d.avisos.size)
    }

    @Test
    fun K55_limites_bombaDeCompresionAbortaConLimiteExcedido() {
        val grande = xhtml("<p>" + "a".repeat(3_000_000) + "</p>")
        // Razón de compresión sospechosa: la cabecera local declara tamaños, como en una bomba real.
        val bomba = ApoyoK14.zipConTamanosEnCabecera("OEBPS/c1.xhtml", grande.toByteArray())
        assertEquals(CodigoError.LIMITE_EXCEDIDO, error(leer(bomba)).codigo)
        // Total descomprimido real por encima del tope.
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"))
        val e = error(leer(epubDe("c.opf", o, par("a.xhtml", grande)), Limites(maxBytesDescomprimidos = 1_000_000)))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, e.codigo)
    }

    @Test
    fun K55_limites_totalDescomprimidoYEntradasAbortan() {
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"))
        val normal = epubDe("c.opf", o, par("a.xhtml", xhtml("<p>" + "texto variado ".repeat(2000) + "</p>")))
        val e1 = error(leer(normal, Limites(maxBytesDescomprimidos = 1000)))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, e1.codigo)
        val muchas = epubDe("c.opf", o, *(1..20).map { par("extra/$it.txt", "x") }.toTypedArray(), par("a.xhtml", xhtml("<p>A</p>")))
        val e2 = error(leer(muchas, Limites(maxEntradasZip = 10)))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, e2.codigo)
    }

    // ---- A7: conversión ----

    @Test
    fun K55_conversion_documentoDeEpubPasaPorEscritorTxtYMarkdown() {
        val d = exito(leer(epubMinimo()))
        val txt = ByteArrayOutputStream().also { EscritorTxt().escribir(d, it) }.toString("UTF-8")
        assertTrue(txt.contains("Primero"))
        assertTrue(txt.contains("Texto dos."))
        val md = ByteArrayOutputStream().also { EscritorMarkdown().escribir(d, it) }.toString("UTF-8")
        assertTrue(md.contains("# Primero"))
        assertTrue(md.contains("**uno**"))
        assertTrue(md.contains("# Segundo"))
    }

    @Test
    fun K55_conversion_conImagenNoFallaYNoTocaElOriginal() {
        val b = epubConImagenes("<p><img src=\"img/x.png\" alt=\"foto\"/></p><p>fin</p>")
        val copia = b.copyOf()
        val d = exito(leer(b))
        val txt = ByteArrayOutputStream().also { EscritorTxt().escribir(d, it) }.toString("UTF-8")
        val md = ByteArrayOutputStream().also { EscritorMarkdown().escribir(d, it) }.toString("UTF-8")
        assertTrue(txt, txt.contains("[Imagen: foto]") && txt.contains("fin"))
        assertTrue(md, md.contains("*[Imagen: foto]*") && md.contains("fin"))
        // Dos capítulos: el texto de ambos llega al TXT.
        val dos = exito(leer(epubMinimo()))
        val txt2 = ByteArrayOutputStream().also { EscritorTxt().escribir(dos, it) }.toString("UTF-8")
        assertTrue(txt2.indexOf("Texto uno") in 0 until txt2.indexOf("Texto dos."))
        assertTrue(copia.contentEquals(b))
    }

    // ---- correcciones de revisión (C1, C3) ----

    @Test
    fun K55_c1_itemrefRepetidosSeLeenUnaSolaVez() {
        val o = opf(listOf(Item("a", "a.xhtml")), List(5000) { "a" })
        val inicio = System.nanoTime()
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", xhtml("<p>Una vez</p>")))))
        assertEquals(listOf("Una vez"), textos(d))
        assertTrue(d.avisos.isEmpty())
        assertTrue("tardó demasiado", (System.nanoTime() - inicio) < 5_000_000_000L)
    }

    @Test
    fun K55_c3_topeLocalDeTextoDaLimiteExcedido() {
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml")), listOf("a", "b"))
        val b = epubDe("c.opf", o, par("a.xhtml", xhtml("<p>" + "x ".repeat(500) + "</p>")), par("b.xhtml", xhtml("<p>" + "y ".repeat(500) + "</p>")))
        val e = error(LectorEpub(maxBytesTexto = 1500).leer(flujo(b), Limites()))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, e.codigo)
        assertTrue(e.detalle.contains("texto del libro"))
        // Con el tope por defecto el mismo libro se lee.
        assertEquals(2, textos(exito(leer(b))).size)
        assertEquals(64L * 1024 * 1024, MAX_BYTES_TEXTO_EPUB)
    }

    @Test
    fun K55_c3_topeLocalTambienAcotaLaSumaDeLosDocumentosGuardados() {
        val o = opf(listOf(Item("a", "a.xhtml")), listOf("a"))
        val b = epubDe("c.opf", o, par("a.xhtml", xhtml("<p>ok</p>")), par("extra/grande.xml", "z".repeat(5000)))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, error(LectorEpub(maxBytesTexto = 2000).leer(flujo(b), Limites())).codigo)
    }

    // ---- A10: imágenes ----

    private fun epubConImagenes(cuerpo: String, vararg extra: Pair<String, ByteArray>): ByteArray = epubDe(
        "OEBPS/content.opf",
        opf(listOf(Item("c1", "c1.xhtml")), listOf("c1")),
        par("OEBPS/c1.xhtml", xhtml(cuerpo)),
        "OEBPS/img/x.png" to png,
        *extra,
    )

    private fun imagenes(d: Documento) = d.bloques.filterIsInstance<Imagen>()

    @Test
    fun K55_imagen_srcRelativoDaDatosPngConDimensionesYAlt() {
        val d = exito(leer(epubConImagenes("<p>Antes</p><p><img src=\"img/x.png\" alt=\"una foto\"/></p><p>Después</p>")))
        val img = imagenes(d).single()
        assertEquals("una foto", img.textoAlternativo)
        val datos = img.datos!!
        assertEquals(TipoImagen.PNG, datos.tipo)
        assertEquals(4, datos.ancho)
        assertEquals(3, datos.alto)
        assertTrue(png.contentEquals(datos.bytes))
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K55_imagen_srcConPuntosPuntoDesdeSubcarpetaYPorcentaje() {
        val o = opf(listOf(Item("c1", "texto/c1.xhtml")), listOf("c1"))
        val b = epubDe(
            "OEBPS/content.opf", o,
            par("OEBPS/texto/c1.xhtml", xhtml("<p><img src=\"../img/mi%20foto.png#x\" alt=\"a\"/></p>")),
            "OEBPS/img/mi foto.png" to png,
        )
        assertNotNull(imagenes(exito(leer(b))).single().datos)
    }

    @Test
    fun K55_imagen_srcExternoODataQuedaComoMarcadorConAviso() {
        val cuerpo = "<p><img src=\"http://x.org/a.png\" alt=\"h\"/></p><p><img src=\"https://x.org/a.png\"/></p>" +
            "<p><img src=\"//cdn.x.org/a.png\"/></p><p><img src=\"data:image/png;base64,iVBORw0KGgo=\" alt=\"d\"/></p>"
        val d = exito(leer(epubConImagenes(cuerpo)))
        val imgs = imagenes(d)
        assertEquals(4, imgs.size)
        assertTrue(imgs.all { it.datos == null })
        assertEquals("h", imgs[0].textoAlternativo)
        assertTrue(detalles(d).contains("Se omitieron imágenes externas: la app no descarga nada"))
        assertTrue(detalles(d).any { it.contains("no se muestran por su formato") })
    }

    @Test
    fun K55_imagen_escapeFaltanteSvgYNoImagenQuedanComoMarcador() {
        val cuerpo = "<p><img src=\"../../x.png\"/></p><p><img src=\"img/no_esta.png\"/></p><p><img src=\"img/d.svg\"/></p><p><img src=\"img/falsa.png\"/></p>"
        val b = epubConImagenes(cuerpo, "OEBPS/img/d.svg" to "<svg/>".toByteArray(), "OEBPS/img/falsa.png" to "no soy png".toByteArray())
        val d = exito(leer(b))
        assertEquals(4, imagenes(d).size)
        assertTrue(imagenes(d).all { it.datos == null })
        assertTrue(detalles(d).any { it.contains("no se muestran por su formato") })
    }

    @Test
    fun K55_imagen_imagenGrandeOSobreLosTopesSeDescartaSinAbortar() {
        val cuerpo = "<p><img src=\"img/x.png\"/></p><p>texto</p>"
        val b = epubConImagenes(cuerpo)
        val d = exito(leer(b, Limites(maxBytesImagen = 10)))
        assertNull(imagenes(d).single().datos)
        assertTrue(detalles(d).contains("Algunas imágenes no se muestran por superar los límites de tamaño o cantidad"))
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, d.avisos.first { it.detalle.contains("superar los límites") }.codigo)
        val d2 = exito(leer(b, Limites(maxImagenes = 0)))
        assertNull(imagenes(d2).single().datos)
        // Imagen que supera los píxeles permitidos (cabecera PNG con 20000x20000).
        val enorme = epubDe(
            "OEBPS/content.opf", opf(listOf(Item("c1", "c1.xhtml")), listOf("c1")),
            par("OEBPS/c1.xhtml", xhtml(cuerpo)), "OEBPS/img/x.png" to ImagenesK54.pngSoloCabecera(20000, 20000),
        )
        val d3 = exito(leer(enorme))
        assertNull(imagenes(d3).single().datos)
        assertTrue(detalles(d3).any { it.contains("superar los límites") })
    }

    @Test
    fun K55_imagen_htmlSueltoNuncaCargaImagenes() {
        val r = LectorHtml().leer(flujo("<p><img src=\"x.png\" alt=\"a\"/></p>".toByteArray()), Limites())
        val img = exito(r).bloques.filterIsInstance<Imagen>().single()
        assertNull(img.datos)
        assertEquals("a", img.textoAlternativo)
    }

    @Test
    fun K55_imagen_avisosSeDeduplicanEntreCapitulos() {
        val o = opf(listOf(Item("a", "a.xhtml"), Item("b", "b.xhtml")), listOf("a", "b"))
        val cap = xhtml("<p><img src=\"http://x/y.png\"/></p><iframe src=\"x\"></iframe>")
        val d = exito(leer(epubDe("c.opf", o, par("a.xhtml", cap), par("b.xhtml", cap))))
        assertEquals(detalles(d).distinct(), detalles(d))
    }

    // ---- muestra para la prueba manual ----

    @Test
    fun K55_generaEpubDeMuestraParaPruebaManual() {
        val png = ImagenesK54.pngReal(160, 100)
        val o = opf(
            listOf(Item("c1", "texto/c1.xhtml"), Item("c2", "texto/c2.xhtml")),
            listOf("c1", "c2"),
            titulo = "Libro de prueba K-55",
            autor = "Equipo Visor",
        )
        val b = epubDe(
            "OEBPS/content.opf", o,
            par(
                "OEBPS/texto/c1.xhtml",
                xhtml(
                    "<h1>Capítulo uno</h1><p>Primer párrafo con <b>negrita</b> y <i>cursiva</i>.</p>" +
                        "<ul><li>Elemento A</li><li>Elemento B</li></ul>" +
                        "<p><img src=\"../img/figura.png\" alt=\"Figura de prueba\"/></p><p>Texto después de la imagen.</p>",
                ),
            ),
            par(
                "OEBPS/texto/c2.xhtml",
                xhtml(
                    "<h1>Capítulo dos</h1><p>Segundo capítulo.</p>" +
                        "<p><img src=\"https://example.org/externa.png\" alt=\"Imagen externa (no se carga)\"/></p>",
                ),
            ),
            "OEBPS/img/figura.png" to png,
        )
        val destino = File("build/k55/k55_prueba.epub")
        destino.parentFile?.mkdirs()
        destino.writeBytes(b)
        val d = exito(leer(destino.readBytes()))
        assertEquals(2, textos(d).count { it.startsWith("Capítulo") })
        assertNotNull(imagenes(d).first().datos)
    }
}
