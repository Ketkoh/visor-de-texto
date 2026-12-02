package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.EscritorMarkdown
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class K41LectoresTest {
    private fun leer(l: LectorDocumento, bytes: ByteArray, lim: Limites = Limites()) =
        l.leer(ByteArrayInputStream(bytes), lim)

    private fun leer(l: LectorDocumento, s: String, lim: Limites = Limites()) =
        leer(l, s.toByteArray(Charsets.UTF_8), lim)

    private fun exito(r: ResultadoLectura): Documento = (r as ResultadoLectura.Exito).documento

    private fun tabla(d: Documento): List<List<String>> =
        (d.bloques.single() as Tabla).filas.map { f -> f.map { c -> c.tramos.joinToString("") { it.texto } } }

    private fun c(vararg s: String) = s.toList()

    // ---- CSV ----
    @Test
    fun K41_csv_puntoYComaWindows1252() {
        val bytes = "Nombre;Bebida\nAna;Café\n".toByteArray(Charset.forName("windows-1252"))
        val d = exito(leer(LectorCsv(), bytes))
        assertEquals(listOf(c("Nombre", "Bebida"), c("Ana", "Café")), tabla(d))
        assertTrue((d.bloques.single() as Tabla).primeraFilaEsEncabezado)
    }

    @Test
    fun K41_csv_rfc4180() {
        val d = exito(leer(LectorCsv(), "a,b\r\n\"x,y\",\"di \"\"hola\"\"\"\r\n\"linea1\nlinea2\",z\r\n"))
        assertEquals(
            listOf(c("a", "b"), c("x,y", "di \"hola\""), c("linea1\nlinea2", "z")),
            tabla(d),
        )
    }

    @Test
    fun K41_csv_tabulador() {
        val d = exito(leer(LectorCsv(), "a\tb\n1\t2\n"))
        assertEquals(listOf(c("a", "b"), c("1", "2")), tabla(d))
    }

    @Test
    fun K41_csv_bomNoApareceEnPrimeraCelda() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a,b\n1,2".toByteArray()
        assertEquals(listOf(c("a", "b"), c("1", "2")), tabla(exito(leer(LectorCsv(), bytes))))
    }

    @Test
    fun K41_csv_vacioNoEsError() {
        val d = exito(leer(LectorCsv(), ""))
        assertTrue(d.bloques.isEmpty())
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K41_csv_empateUsaComa() {
        assertEquals(listOf(c("abc")), tabla(exito(leer(LectorCsv(), "abc\n"))))
    }

    @Test
    fun K41_csv_filasIrregularesSeConservan() {
        assertEquals(listOf(c("a", "b", "c"), c("1"), c("1", "2")), tabla(exito(leer(LectorCsv(), "a,b,c\n1\n1,2\n"))))
    }

    @Test
    fun K41_csv_comillaSinCerrar() {
        val d = exito(leer(LectorCsv(), "a,b\n1,\"resto\nsin cerrar"))
        assertEquals(listOf(c("a", "b"), c("1", "resto\nsin cerrar")), tabla(d))
        assertEquals(listOf(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "comilla sin cerrar")), d.avisos)
    }

    @Test
    fun K41_csv_tope10000Filas() {
        val sb = StringBuilder()
        for (i in 1..10_001) sb.append(i).append(",x\n")
        val d = exito(leer(LectorCsv(), sb.toString()))
        assertEquals(10_000, (d.bloques.single() as Tabla).filas.size)
        assertEquals(1, d.avisos.size)
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, d.avisos[0].codigo)
        assertTrue(d.avisos[0].detalle.contains("1 filas"))
    }

    // ---- JSON ----
    @Test
    fun K41_json_formateoExacto() {
        val entrada = "{\"a\":1,\"b\":[true,null,{\"c\":\"x\"}],\"d\":{},\"e\":[]}"
        val esperado = "{\n  \"a\": 1,\n  \"b\": [\n    true,\n    null,\n    {\n      \"c\": \"x\"\n    }\n  ],\n" +
            "  \"d\": {},\n  \"e\": []\n}"
        val d = exito(leer(LectorJson(), entrada))
        assertEquals(listOf<Bloque>(BloqueCodigo(esperado, "json")), d.bloques)
    }

    @Test
    fun K41_json_escapesYNumerosTalCual() {
        val entrada = "[ \"caf\\u00e9 \\\"q\\\"\" , -1.5e10, 0, 2E+3 ]"
        val esperado = "[\n  \"caf\\u00e9 \\\"q\\\"\",\n  -1.5e10,\n  0,\n  2E+3\n]"
        assertEquals(esperado, (exito(leer(LectorJson(), entrada)).bloques.single() as BloqueCodigo).texto)
    }

    private fun codigoError(r: ResultadoLectura) = r as ResultadoLectura.Error

    @Test
    fun K41_json_comaFinalEsDanado() {
        val e = codigoError(leer(LectorJson(), "[1,2,]"))
        assertEquals(CodigoError.DANADO, e.codigo)
        assertTrue(e.detalle.startsWith("posición 5:"))
    }

    @Test
    fun K41_json_comillaSinCerrarEsDanado() {
        val e = codigoError(leer(LectorJson(), "{\"a\": \"hola}"))
        assertEquals(CodigoError.DANADO, e.codigo)
        assertTrue(e.detalle.startsWith("posición "))
    }

    @Test
    fun K41_json_basuraDespuesDelValor() {
        val e = codigoError(leer(LectorJson(), "{} x"))
        assertEquals(CodigoError.DANADO, e.codigo)
        assertTrue(e.detalle.startsWith("posición 3:"))
    }

    @Test
    fun K41_json_vacioEsDanado() {
        assertEquals(CodigoError.DANADO, codigoError(leer(LectorJson(), "  ")).codigo)
    }

    @Test
    fun K41_json_profundidad70ExcedeLimite() {
        val s = "[".repeat(70) + "]".repeat(70)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigoError(leer(LectorJson(), s)).codigo)
        val ok = "[".repeat(64) + "]".repeat(64)
        assertTrue(leer(LectorJson(), ok) is ResultadoLectura.Exito)
    }

    // ---- Markdown ----
    private val mdCompleto = "# Título\n\nTexto con **negrita**, *cursiva* y [enlace](https://example.com).\n\n" +
        "- uno\n  - anidado\n- dos\n\n```kotlin\nval x = 1\n```\n\n---\n\n![logo](a.png)\n\n> cita\n"

    @Test
    fun K41_md_bloquesYAvisosExactos() {
        val d = exito(leer(LectorMarkdown(), mdCompleto))
        val esperados = listOf(
            Encabezado(1, listOf(Tramo("Título"))),
            Parrafo(
                listOf(
                    Tramo("Texto con "),
                    Tramo("negrita", negrita = true),
                    Tramo(", "),
                    Tramo("cursiva", cursiva = true),
                    Tramo(" y "),
                    Tramo("enlace", enlace = "https://example.com"),
                    Tramo("."),
                ),
            ),
            Lista(
                false,
                listOf(
                    ElementoLista(
                        listOf(
                            Parrafo(listOf(Tramo("uno"))),
                            Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(Tramo("anidado"))))))),
                        ),
                    ),
                    ElementoLista(listOf(Parrafo(listOf(Tramo("dos"))))),
                ),
            ),
            BloqueCodigo("val x = 1", "kotlin"),
            Separador,
            Imagen("logo"),
            Parrafo(listOf(Tramo("cita"))),
        )
        assertEquals(esperados, d.bloques)
        assertEquals(listOf(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "cita en bloque simplificada")), d.avisos)
        assertEquals("Título", d.metadatos.titulo)
    }

    @Test
    fun K41_md_saltosCodigoEnLineaYHtml() {
        val d = exito(leer(LectorMarkdown(), "a\nb  \nc `x`\n\n<div>hola</div>\n"))
        assertEquals(
            listOf<Bloque>(
                Parrafo(listOf(Tramo("a b\nc "), Tramo("x", monoespaciado = true))),
                Parrafo(listOf(Tramo("<div>hola</div>"))),
            ),
            d.bloques,
        )
        assertEquals(1, d.avisos.size)
        assertEquals(CodigoAviso.ESTILO_SIMPLIFICADO, d.avisos[0].codigo)
    }

    @Test
    fun K41_md_tablaSinGfmSaleComoParrafo() {
        val d = exito(leer(LectorMarkdown(), "| a | b |\n|---|---|\n| 1 | 2 |\n"))
        assertTrue(d.bloques.single() is Parrafo)
    }

    @Test
    fun K41_md_idaYVuelta() {
        val fuente = "# Título\n\nTexto con **negrita** y *cursiva* y [enlace](https://example.com) y `mono`.\n\n" +
            "- uno\n  1. a\n  2. b\n- dos\n\n```kotlin\nval x = 1\n```\n\n---\n\nFin\n"
        val d1 = exito(leer(LectorMarkdown(), fuente))
        val sal = ByteArrayOutputStream()
        EscritorMarkdown().escribir(d1, sal)
        val d2 = exito(leer(LectorMarkdown(), sal.toByteArray()))
        assertEquals(d1.bloques, d2.bloques)
    }

    // ---- Comunes ----
    private val lectores = listOf<LectorDocumento>(LectorCsv(), LectorJson(), LectorMarkdown())

    @Test
    fun K41_binarioEsNoSoportado() {
        val bin = byteArrayOf(0x00, 0x01, 0x02, 0xFF.toByte())
        for (l in lectores) {
            assertEquals(CodigoError.NO_SOPORTADO, codigoError(leer(l, bin)).codigo)
        }
    }

    @Test
    fun K41_entradaMayorQueLimiteEsLimiteExcedido() {
        val lim = Limites(maxBytesEntrada = 10)
        for (l in lectores) {
            assertEquals(CodigoError.LIMITE_EXCEDIDO, codigoError(leer(l, "a".repeat(11), lim)).codigo)
        }
        assertTrue(leer(LectorCsv(), "a".repeat(10), lim) is ResultadoLectura.Exito)
    }

    @Test
    fun K41_utf16ConBomSeDecodifica() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "a;b\n1;é".toByteArray(Charsets.UTF_16LE)
        assertEquals(listOf(c("a", "b"), c("1", "é")), tabla(exito(leer(LectorCsv(), bytes))))
    }

    // ---- Correcciones de revisión ----
    @Test
    fun K41_csv_topeDe200000Celdas() {
        val fila = (1..250_000).joinToString(",") { "x" }
        val d = exito(leer(LectorCsv(), fila))
        val filas = (d.bloques.single() as Tabla).filas
        assertEquals(1, filas.size)
        assertEquals(200_000, filas.sumOf { it.size })
        assertEquals(1, d.avisos.size)
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, d.avisos[0].codigo)
        assertTrue(d.avisos[0].detalle.contains("celdas"))
    }

    @Test
    fun K41_csv_separadorIgnoraComillaEnMedioDeCampo() {
        val d = exito(leer(LectorCsv(), "a;b\"c;d\n1;2;3"))
        assertEquals(listOf(c("a", "b\"c", "d"), c("1", "2", "3")), tabla(d))
    }

    private fun entradaQueFalla(e: Throwable) = object : java.io.InputStream() {
        override fun read(): Int = throw e
        override fun read(b: ByteArray, off: Int, len: Int): Int = throw e
    }

    @Test
    fun K41_r2_runtimeExceptionEsDanado() {
        for (l in lectores) {
            val r = l.leer(entradaQueFalla(RuntimeException("x")), Limites())
            assertEquals(CodigoError.DANADO, codigoError(r).codigo)
        }
    }

    @Test
    fun K41_r2_cancelacionSePropaga() {
        for (l in lectores) {
            var propagada = false
            try {
                l.leer(entradaQueFalla(java.util.concurrent.CancellationException("c")), Limites())
            } catch (e: java.util.concurrent.CancellationException) {
                propagada = true
            }
            assertTrue(propagada)
        }
    }
}