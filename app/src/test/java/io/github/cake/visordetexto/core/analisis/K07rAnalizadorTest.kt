package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class K07rAnalizadorTest {

    private val doc = Documento(Metadatos(FormatoDocumento.DOCX), emptyList(), emptyList())

    private fun h(codigo: String, g: Gravedad = Gravedad.PRECAUCION) =
        Hallazgo(CategoriaHallazgo.TEXTO_CAMUFLADO, g, codigo, "t", "d")

    private class DetDoc(
        override val nombre: String = "detDoc",
        val accion: () -> List<Hallazgo> = { emptyList() },
    ) : DetectorDocumento {
        var llamadas = 0
        override fun detectar(documento: Documento): List<Hallazgo> { llamadas++; return accion() }
    }

    private class DetArch(
        override val nombre: String = "detArch",
        override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.DOCX),
        val accion: (InputStream) -> List<Hallazgo> = { emptyList() },
    ) : DetectorArchivo {
        var llamadas = 0
        override fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo> { llamadas++; return accion(entrada) }
    }

    private fun vacio() = { ByteArrayInputStream(ByteArray(0)) as InputStream? }

    // ---- A1 muestraSegura ----

    @Test
    fun K07r_muestraSegura_caracteresPeligrososSalenComoCodigo() {
        assertEquals("⟨U+202E⟩", muestraSegura("‮"))
        assertEquals("⟨U+200B⟩", muestraSegura("​"))
        assertEquals("⟨U+FEFF⟩", muestraSegura("﻿"))
        assertEquals("⟨U+0007⟩", muestraSegura("\u0007"))
        assertEquals("a⟨U+D800⟩b", muestraSegura("a\uD800b"))
        assertEquals("⟨U+00A0⟩", muestraSegura(" "))
    }

    @Test
    fun K07r_muestraSegura_saltoDeLineaSaleComoSimbolo() {
        assertEquals("a⏎b", muestraSegura("a\nb"))
        assertEquals("a⏎b", muestraSegura("a\r\nb"))
    }

    @Test
    fun K07r_muestraSegura_cortaSinPartirParSustituto() {
        val emoji = "😀"
        assertEquals("aaa😀…", muestraSegura("aaa${emoji}bbb", 4))
        assertEquals("aaa…", muestraSegura("aaa${emoji}bbb", 3))
        assertEquals("aaa${emoji}", muestraSegura("aaa$emoji", 4))
    }

    @Test
    fun K07r_muestraSegura_textoNormalQuedaIgual() {
        val t = "Canción de año nuevo: ¿qué tal? 123 - ñandú"
        assertEquals(t, muestraSegura(t))
    }

    // ---- A2 ----

    @Test
    fun K07r_analizador_detectoresDocumentoSoloConDocumento() {
        val d = DetDoc()
        val a = Analizador(listOf(d), emptyList())
        a.analizar(FormatoDocumento.DOCX, null, vacio())
        assertEquals(0, d.llamadas)
        a.analizar(FormatoDocumento.DOCX, doc, vacio())
        assertEquals(1, d.llamadas)
    }

    @Test
    fun K07r_analizador_detectoresArchivoSoloConSuFormato() {
        val docx = DetArch("docx", setOf(FormatoDocumento.DOCX))
        val pdf = DetArch("pdf", setOf(FormatoDocumento.PDF))
        val a = Analizador(emptyList(), listOf(docx, pdf))
        a.analizar(FormatoDocumento.PDF, null, vacio())
        assertEquals(0, docx.llamadas)
        assertEquals(1, pdf.llamadas)
        a.analizar(null, null, vacio())
        assertEquals(1, pdf.llamadas)
    }

    // ---- A3 ----

    private class EntradaQueRegistra : ByteArrayInputStream(ByteArray(10)) {
        var cerrada = 0
        override fun close() { cerrada++; super.close() }
    }

    @Test
    fun K07r_analizador_cadaDetectorArchivoRecibeEntradaNuevaYSeCierra() {
        val entradas = ArrayList<EntradaQueRegistra>()
        val abrir = { EntradaQueRegistra().also { entradas.add(it) } as InputStream? }
        val vistas = ArrayList<InputStream>()
        val d1 = DetArch("uno") { vistas.add(it); emptyList() }
        val d2 = DetArch("dos") { vistas.add(it); emptyList() }
        Analizador(emptyList(), listOf(d1, d2)).analizar(FormatoDocumento.DOCX, null, abrir)
        assertEquals(2, entradas.size)
        assertTrue(entradas.all { it.cerrada >= 1 })
        assertTrue(vistas[0] !== vistas[1])
    }

    // ---- A4 ----

    @Test
    fun K07r_analizador_entradaAcotadaCortaYAvisa() {
        var leidos = 0
        val det = DetArch { e -> leidos = e.readBytes().size; emptyList() }
        val r = Analizador(emptyList(), listOf(det), maxBytesArchivo = 1000)
            .analizar(FormatoDocumento.DOCX, null, { ByteArrayInputStream(ByteArray(5000)) })
        assertEquals(1000, leidos)
        assertEquals(1, r.hallazgos.count { it.codigo == "MOTOR_ARCHIVO_CORTADO" })
        assertFalse(r.completo)
    }

    @Test
    fun K07r_analizador_cortaAunqueElDetectorNoLeaMasDelLimite() {
        val det = DetArch { e -> e.readNBytes(1000); emptyList() }
        val r = Analizador(emptyList(), listOf(det), maxBytesArchivo = 1000)
            .analizar(FormatoDocumento.DOCX, null, { ByteArrayInputStream(ByteArray(5000)) })
        assertEquals(1, r.hallazgos.count { it.codigo == "MOTOR_ARCHIVO_CORTADO" })
    }

    @Test
    fun K07r_analizador_archivoExactoNoSeCorta() {
        var leidos = 0
        val det = DetArch { e -> leidos = e.readBytes().size; emptyList() }
        val r = Analizador(emptyList(), listOf(det), maxBytesArchivo = 1000)
            .analizar(FormatoDocumento.DOCX, null, { ByteArrayInputStream(ByteArray(1000)) })
        assertEquals(1000, leidos)
        assertEquals(0, r.hallazgos.size)
        assertTrue(r.completo)
    }

    // ---- A5 ----

    @Test
    fun K07r_analizador_detectorQueFallaNoDetieneAlResto() {
        val a = DetArch("rt") { throw RuntimeException("x") }
        val b = DetArch("oom") { throw OutOfMemoryError() }
        val c = DetArch("so") { throw StackOverflowError() }
        val ok = DetArch("bueno") { listOf(h("K20_X")) }
        val r = Analizador(emptyList(), listOf(a, b, c, ok)).analizar(FormatoDocumento.DOCX, null, vacio())
        val fallos = r.hallazgos.filter { it.codigo == "MOTOR_DETECTOR_FALLO" }
        assertEquals(3, fallos.size)
        for (n in listOf("rt", "oom", "so")) assertTrue(fallos.any { n in it.detalle })
        assertEquals(1, ok.llamadas)
        assertTrue(r.hallazgos.any { it.codigo == "K20_X" })
        assertFalse(r.completo)
    }

    @Test
    fun K07r_analizador_detectorDocumentoQueFallaSeRegistra() {
        val a = DetDoc("docFalla") { throw IllegalStateException() }
        val b = DetDoc("docBien") { listOf(h("K21_Y")) }
        val r = Analizador(listOf(a, b), emptyList()).analizar(null, doc, vacio())
        assertEquals(1, r.hallazgos.count { it.codigo == "MOTOR_DETECTOR_FALLO" && "docFalla" in it.detalle })
        assertEquals(1, b.llamadas)
    }

    @Test
    fun K07r_analizador_abrirQueLanzaIOExceptionOdevuelveNull() {
        val det = DetArch("lector")
        val r1 = Analizador(emptyList(), listOf(det)).analizar(FormatoDocumento.DOCX, null, { throw IOException("no") })
        assertEquals(1, r1.hallazgos.count { it.codigo == "MOTOR_DETECTOR_FALLO" && "lector" in it.detalle })
        val r2 = Analizador(emptyList(), listOf(det)).analizar(FormatoDocumento.DOCX, null, { null })
        assertEquals(1, r2.hallazgos.count { it.codigo == "MOTOR_DETECTOR_FALLO" })
        assertEquals(0, det.llamadas)
        assertFalse(r2.completo)
    }

    // ---- A6 ----

    @Test
    fun K07r_analizador_ordenaPorGravedadYConservaEmpates() {
        val det = DetDoc {
            listOf(
                h("A", Gravedad.INFORMATIVO), h("B", Gravedad.PELIGRO), h("C", Gravedad.PRECAUCION),
                h("D", Gravedad.PELIGRO), h("E", Gravedad.PRECAUCION),
            )
        }
        val r = Analizador(listOf(det), emptyList()).analizar(null, doc, vacio())
        assertEquals(listOf("B", "D", "C", "E", "A"), r.hallazgos.map { it.codigo })
    }

    @Test
    fun K07r_analizador_cortaEnMaxHallazgosYAvisa() {
        val det = DetDoc {
            listOf(
                h("I1", Gravedad.INFORMATIVO), h("P1", Gravedad.PELIGRO), h("I2", Gravedad.INFORMATIVO),
                h("P2", Gravedad.PELIGRO), h("C1", Gravedad.PRECAUCION), h("C2", Gravedad.PRECAUCION),
                h("P3", Gravedad.PELIGRO), h("I3", Gravedad.INFORMATIVO),
            )
        }
        val r = Analizador(listOf(det), emptyList(), maxHallazgos = 5).analizar(null, doc, vacio())
        assertEquals(listOf("P1", "P2", "P3", "C1", "C2", "MOTOR_DEMASIADOS"), r.hallazgos.map { it.codigo })
        assertFalse(r.completo)
    }

    // ---- A7 ----

    @Test
    fun K07r_analizador_canceladoDetieneLosSiguientes() {
        var cancelar = false
        val d1 = DetDoc("uno") { cancelar = true; listOf(h("K20_A")) }
        val d2 = DetDoc("dos")
        val r = Analizador(listOf(d1, d2), emptyList()).analizar(null, doc, vacio(), cancelado = { cancelar })
        assertEquals(1, d1.llamadas)
        assertEquals(0, d2.llamadas)
        assertEquals(1, r.hallazgos.size)
        assertFalse(r.completo)
    }

    // ---- A8 ----

    @Test
    fun K07r_registro_tieneLosDetectoresDeLaOla2YUnDocumentoLimpioNoDaHallazgos() {
        assertEquals(
            listOf("DetectorTextoCamuflado", "DetectorEnlaces", "DetectorMojibakeDocumento"),
            detectoresDocumentoRegistrados().map { it::class.simpleName },
        )
        assertEquals(
            listOf("DetectorTextoCamufladoPlano", "DetectorTextoOculto", "DetectorCodigoActivo", "DetectorMojibakeTxt"),
            detectoresArchivoRegistrados().map { it::class.simpleName },
        )
        val r = Analizador(detectoresDocumentoRegistrados(), detectoresArchivoRegistrados())
            .analizar(FormatoDocumento.DOCX, doc, vacio())
        assertEquals(0, r.hallazgos.size)
        assertTrue(r.completo)
        assertNull(r.hallazgos.firstOrNull())
    }

    @Test
    fun K07r_registro_extremoAExtremoConArchivosReales() {
        val motor = Analizador(detectoresDocumentoRegistrados(), detectoresArchivoRegistrados())
        fun codigos(formato: FormatoDocumento, texto: String) =
            motor.analizar(formato, null, { texto.toByteArray(Charsets.UTF_8).inputStream() })
                .hallazgos.map { it.codigo }.toSet()
        assertTrue("K20_BIDI_INVERSION" in codigos(FormatoDocumento.TXT, "factura‮txt.exe"))
        val html = codigos(FormatoDocumento.HTML, "<p style=\"display:none\">oculto</p><script>x()</script>")
        assertTrue("K20_OCULTO_HTML" in html)
        assertTrue("K22_SCRIPT_HTML" in html)
        assertTrue(codigos(FormatoDocumento.TXT, "texto normal, sin nada raro").isEmpty())
    }

    // ---- Ronda 2: la entrada cerrada por el detector no se vuelve a leer ----

    private class FlujoQueFallaTrasCerrar(tam: Int) : ByteArrayInputStream(ByteArray(tam)) {
        var cerrado = false
        override fun read(): Int { if (cerrado) throw IOException("cerrado"); return super.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (cerrado) throw IOException("cerrado")
            return super.read(b, off, len)
        }
        override fun close() { cerrado = true }
    }

    private fun correrCerrando(tam: Int, aLeer: Int): ResultadoAnalisis {
        val det = DetArch { e -> e.use { it.readNBytes(aLeer) }; emptyList() }
        return Analizador(emptyList(), listOf(det), maxBytesArchivo = 1000)
            .analizar(FormatoDocumento.DOCX, null, { FlujoQueFallaTrasCerrar(tam) })
    }

    @Test
    fun K07r_entradaAcotada_detectorQueCierraTrasLeerElLimiteExacto() {
        val r = correrCerrando(1000, 1000)
        assertEquals(0, r.hallazgos.size)
        assertTrue(r.completo)
        val r2 = correrCerrando(5000, 1000)
        assertEquals(0, r2.hallazgos.count { it.codigo == "MOTOR_DETECTOR_FALLO" })
        assertEquals(1, r2.hallazgos.count { it.codigo == "MOTOR_ARCHIVO_CORTADO" })
    }

    @Test
    fun K07r_entradaAcotada_detectorQueCierraTrasIntentarLeerMasDelLimite() {
        val r = correrCerrando(5000, 3000)
        assertEquals(0, r.hallazgos.count { it.codigo == "MOTOR_DETECTOR_FALLO" })
        assertEquals(1, r.hallazgos.count { it.codigo == "MOTOR_ARCHIVO_CORTADO" })
        val r2 = correrCerrando(1000, 3000)
        assertEquals(0, r2.hallazgos.size)
    }
}