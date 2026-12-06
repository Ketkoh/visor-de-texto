package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.EscritorMarkdown
import io.github.cake.visordetexto.core.documento.EscritorTxt
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class K43LectorRtfTest {
    private fun bytes(rtf: String) = rtf.toByteArray(Charsets.ISO_8859_1)

    private fun leerResultado(rtf: String, limites: Limites = Limites()): ResultadoLectura =
        LectorRtf().leer(ByteArrayInputStream(bytes(rtf)), limites)

    private fun leer(rtf: String, limites: Limites = Limites()): Documento {
        val r = leerResultado(rtf, limites)
        assertTrue("se esperaba Exito y fue $r", r is ResultadoLectura.Exito)
        return (r as ResultadoLectura.Exito).documento
    }

    private fun textoDe(b: Bloque): String = when (b) {
        is Parrafo -> b.tramos.joinToString("") { it.texto }
        is Encabezado -> b.tramos.joinToString("") { it.texto }
        else -> error("bloque sin texto: $b")
    }

    private fun unParrafo(rtf: String): String {
        val d = leer(rtf)
        assertEquals(1, d.bloques.size)
        return textoDe(d.bloques[0])
    }

    // ---- A1 ----
    @Test fun K43_parrafoSimple() {
        val d = leer("""{\rtf1\ansi Hola mundo\par}""")
        assertEquals(listOf<Bloque>(Parrafo(listOf(Tramo("Hola mundo")))), d.bloques)
        assertEquals(FormatoDocumento.RTF, d.metadatos.formatoOrigen)
    }

    @Test fun K43_negritaYCursivaAnidadasSeRestauran() {
        val d = leer("""{\rtf1 a {\b b {\i c\b0 d}} e\par}""")
        val esperado = Parrafo(
            listOf(
                Tramo("a "),
                Tramo("b ", negrita = true),
                Tramo("c", negrita = true, cursiva = true),
                Tramo("d", cursiva = true),
                Tramo(" e"),
            ),
        )
        assertEquals(listOf<Bloque>(esperado), d.bloques)
    }

    @Test fun K43_plainReiniciaFormato() {
        val d = leer("""{\rtf1 {\b\i x\plain y}\par}""")
        assertEquals(listOf<Bloque>(Parrafo(listOf(Tramo("x", true, true), Tramo("y")))), d.bloques)
    }

    @Test fun K43_lineTabYEspeciales() {
        assertEquals("a\nb\tc", unParrafo("""{\rtf1 a\line b\tab c\par}"""))
        assertEquals("\\{}\u00A0", unParrafo("""{\rtf1 \\\{\}\~\par}"""))
        assertEquals(
            "\u2014\u2013\u2022\u2018\u2019\u201C\u201D",
            unParrafo("""{\rtf1 \emdash\endash\bullet\lquote\rquote\ldblquote\rdblquote\par}"""),
        )
    }

    @Test fun K43_dosParrafos() {
        val d = leer("""{\rtf1 Uno\par Dos\par}""")
        assertEquals(listOf("Uno", "Dos"), d.bloques.map(::textoDe))
    }

    // ---- A2 ----
    @Test fun K43_cp1252_eAcento() {
        assertEquals("caf\u00E9", unParrafo("""{\rtf1\ansi\ansicpg1252 caf\'e9\par}"""))
        assertEquals("caf\u00E9", unParrafo("""{\rtf1\ansi caf\'e9\par}"""))
    }

    @Test fun K43_cp1251_cirilica() {
        assertEquals("\u0410", unParrafo("""{\rtf1\ansi\ansicpg1251 \'c0\par}"""))
    }

    @Test fun K43_codepageNoSoportadaAvisaYUsa1252() {
        val d = leer("""{\rtf1\ansi\ansicpg932 \'e9\par}""")
        assertEquals("\u00E9", textoDe(d.bloques[0]))
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.ESTILO_SIMPLIFICADO })
    }

    @Test fun K43_unicodeSaltaRespaldo() {
        assertEquals("\u20AC", unParrafo("""{\rtf1 \u8364?\par}"""))
        assertEquals("\u20ACz", unParrafo("""{\rtf1 \uc2\u8364ABz\par}"""))
        assertEquals("\u20ACAB", unParrafo("""{\rtf1 \uc0\u8364AB\par}"""))
        assertEquals("\u20ACz", unParrafo("""{\rtf1 \u8364\'80z\par}"""))
    }

    @Test fun K43_unicodeNegativoYParSustituto() {
        assertEquals("\uF0B7", unParrafo("""{\rtf1 \u-3913?\par}"""))
        assertEquals("\uD83D\uDE00", unParrafo("""{\rtf1 \u-10179?\u-8704?\par}"""))
        assertEquals(0x1F600, unParrafo("""{\rtf1 \u-10179?\u-8704?\par}""").codePointAt(0))
    }

    // ---- A3 ----
    @Test fun K43_destinosOmitidosNoDejanTexto() {
        val rtf = """{\rtf1\ansi{\fonttbl{\f0 Arial;}}{\colortbl;\red0\green0\blue0;}""" +
            """{\stylesheet{\s0 Normal;}}{\info{\author Ana}{\title T}}{\*\algo texto oculto}""" +
            """{\header Cabecera}{\footerl Pie}{\*\generator Gen;}Visible\par}"""
        val d = leer(rtf)
        assertEquals(listOf("Visible"), d.bloques.map(::textoDe))
        assertEquals("T", d.metadatos.titulo)
    }

    @Test fun K43_sinTituloQuedaVacio() {
        assertEquals(null, leer("""{\rtf1 Hola\par}""").metadatos.titulo)
    }

    @Test fun K43_pictDejaImagenYAviso() {
        val d = leer("""{\rtf1 Antes\par{\pict\pngblip 89504e47}Despues\par}""")
        assertEquals(3, d.bloques.size)
        assertEquals(Imagen("imagen"), d.bloques[1])
        assertEquals("Despues", textoDe(d.bloques[2]))
        assertEquals(1, d.avisos.count { it.codigo == CodigoAviso.CONTENIDO_OMITIDO })
    }

    @Test fun K43_notaAlPieSeOmiteConAviso() {
        val d = leer("""{\rtf1 Texto{\footnote nota}\par}""")
        assertEquals(listOf("Texto"), d.bloques.map(::textoDe))
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.CONTENIDO_OMITIDO })
    }

    // ---- A4 ----
    @Test fun K43_hyperlinkConservaTextoVisible() {
        val rtf = """{\rtf1 Ir a {\field{\*\fldinst{HYPERLINK "https://example.org/"}}{\fldrslt{\ul visible}}} ya\par}"""
        val d = leer(rtf)
        val p = d.bloques.single() as Parrafo
        assertEquals("Ir a visible ya", p.tramos.joinToString("") { it.texto })
        assertEquals(listOf(Tramo("Ir a "), Tramo("visible", enlace = "https://example.org/"), Tramo(" ya")), p.tramos)
    }

    @Test fun K43_campoSinHyperlinkNoDejaEnlace() {
        val d = leer("""{\rtf1 {\field{\*\fldinst PAGE}{\fldrslt 3}}\par}""")
        assertEquals(listOf<Bloque>(Parrafo(listOf(Tramo("3")))), d.bloques)
    }

    // ---- A5 ----
    @Test fun K43_tabla2x2() {
        val rtf = """{\rtf1\trowd\cellx1000\cellx2000\pard\intbl A\cell B\cell\row""" +
            """\trowd\cellx1000\cellx2000\pard\intbl C\par D\cell E\cell\row\pard Fin\par}"""
        val d = leer(rtf)
        assertEquals(2, d.bloques.size)
        val t = d.bloques[0] as Tabla
        assertEquals(2, t.filas.size)
        assertEquals(listOf(2, 2), t.filas.map { it.size })
        assertEquals(
            listOf(listOf("A", "B"), listOf("C D", "E")),
            t.filas.map { f -> f.map { c -> c.tramos.joinToString("") { it.texto } } },
        )
        assertEquals("Fin", textoDe(d.bloques[1]))
    }

    // ---- A6 ----
    @Test fun K43_outlineLevelDaEncabezado() {
        val d = leer("""{\rtf1\pard\outlinelevel0 Titulo\par\pard\outlinelevel2 Sub\par\pard Normal\par}""")
        assertEquals(
            listOf<Bloque>(
                Encabezado(1, listOf(Tramo("Titulo"))),
                Encabezado(3, listOf(Tramo("Sub"))),
                Parrafo(listOf(Tramo("Normal"))),
            ),
            d.bloques,
        )
    }

    @Test fun K43_listaPlanaSinTextoDeListtext() {
        val d = leer("""{\rtf1\pard\ls1 {\listtext\f1 \'b7\tab}Uno\par\pard\ls1 {\listtext x}Dos\par}""")
        val esperado = Lista(
            false,
            listOf(
                ElementoLista(listOf(Parrafo(listOf(Tramo("Uno"))))),
                ElementoLista(listOf(Parrafo(listOf(Tramo("Dos"))))),
            ),
        )
        assertEquals(listOf<Bloque>(esperado), d.bloques)
        assertEquals(1, d.avisos.count { it.detalle == "las listas RTF se simplificaron" })
    }

    @Test fun K43_listaNumeradaPorListtableYPorPnlvlbody() {
        val a = leer(
            """{\rtf1{\*\listtable{\list\listtemplateid1{\listlevel\levelnfc0\levelstartat1}\listid7}}""" +
                """{\*\listoverridetable{\listoverride\listid7\listoverridecount0\ls1}}\pard\ls1 Uno\par}""",
        )
        assertEquals(true, (a.bloques.single() as Lista).ordenada)
        val b = leer("""{\rtf1\pard{\pntext 1.\tab}{\*\pn\pnlvlbody\pndec}Uno\par}""")
        assertEquals(true, (b.bloques.single() as Lista).ordenada)
        val c = leer("""{\rtf1{\*\listtable{\list{\listlevel\levelnfc23\levelstartat1}\listid7}}\pard\ls1 Uno\par}""")
        assertEquals(false, (c.bloques.single() as Lista).ordenada)
    }

    // ---- A7 ----
    @Test fun K43_sinFirmaEsDanado() {
        for (s in listOf("", "Hola", "rtf", "{\\rt", "{ \\rtf1}")) {
            val r = leerResultado(s)
            assertTrue("'$s' -> $r", r is ResultadoLectura.Error && r.codigo == CodigoError.DANADO)
        }
    }

    @Test fun K43_aceptaEspaciosYBomAntesDeLaFirma() {
        val datos = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), ' '.code.toByte(), '\n'.code.toByte()) +
            bytes("""{\rtf1 Hola\par}""")
        val r = LectorRtf().leer(ByteArrayInputStream(datos), Limites())
        assertTrue(r is ResultadoLectura.Exito)
    }

    @Test fun K43_llavesAnidadasDanLimiteSinStackOverflow() {
        val rtf = "{\\rtf1" + "{".repeat(100_000)
        val t0 = System.nanoTime()
        val r = leerResultado(rtf)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K43 100000 llaves: $ms ms")
        assertTrue("$r", r is ResultadoLectura.Error && r.codigo == CodigoError.LIMITE_EXCEDIDO)
        assertTrue("tardó $ms ms", ms < 2000)
    }

    @Test fun K43_profundidadRespetaLimite() {
        val ok = "{\\rtf1" + "{".repeat(62) + "x" + "}".repeat(62) + "}"
        assertTrue(leerResultado(ok) is ResultadoLectura.Exito)
        val mal = "{\\rtf1" + "{".repeat(64) + "x"
        val r = leerResultado(mal)
        assertTrue(r is ResultadoLectura.Error && r.codigo == CodigoError.LIMITE_EXCEDIDO)
    }

    @Test fun K43_tamanoSobreElLimiteEsLimiteExcedido() {
        val r = leerResultado("""{\rtf1 Hola\par}""", Limites(maxBytesEntrada = 5))
        assertTrue(r is ResultadoLectura.Error && r.codigo == CodigoError.LIMITE_EXCEDIDO)
    }

    @Test fun K43_llavesSinCerrarDanExitoConLoLeido() {
        val d = leer("""{\rtf1 Hola\par {\b Resto""")
        assertEquals("Hola", textoDe(d.bloques[0]))
        assertEquals("Resto", textoDe(d.bloques[1]))
        assertTrue(d.avisos.isNotEmpty())
    }

    @Test fun K43_llaveDeCierreDeMasNoFalla() {
        val d = leer("""{\rtf1 Hola\par}}}""")
        assertEquals(listOf("Hola"), d.bloques.map(::textoDe))
    }

    @Test fun K43_basuraNoLanzaExcepcion() {
        for (s in listOf("{\\rtf1 \\", "{\\rtf1 \\'", "{\\rtf1 \\'4", "{\\rtf1 \\u", "{\\rtf1 \\bin999 x", "{\\rtf1 \\u99999999999999 a")) {
            val r = leerResultado(s)
            assertTrue("'$s' -> $r", r is ResultadoLectura.Exito)
        }
    }

    @Test fun K43_maxBloquesCortaConAviso() {
        val d = leer("""{\rtf1 a\par b\par c\par d\par}""", Limites(maxBloques = 2))
        assertEquals(2, d.bloques.size)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test fun K43_cincoMiBConParCada80SeLeeRapido() {
        val sb = StringBuilder("{\\rtf1\\ansi ")
        val linea = "x".repeat(80) + "\\par\n"
        var lineas = 0
        while (sb.length < 5 * 1024 * 1024) {
            sb.append(linea)
            lineas++
        }
        sb.append("}")
        val datos = bytes(sb.toString())
        val t0 = System.nanoTime()
        val r = LectorRtf().leer(ByteArrayInputStream(datos), Limites())
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K43 5 MiB con \\par cada 80: $ms ms")
        assertTrue(r is ResultadoLectura.Exito)
        val doc = (r as ResultadoLectura.Exito).documento
        assertEquals(lineas, doc.bloques.size)
        assertEquals("x".repeat(80), textoDe(doc.bloques.last()))
        assertTrue("tardó $ms ms", ms < 3000)
    }

    // ---- A8 (el lector y el enrutador coinciden) ----
    @Test fun K43_lectorDeclaraRtf() {
        assertEquals(setOf(FormatoDocumento.RTF), LectorRtf().formatos)
    }

    // ---- A9 ----
    @Test fun K43_idaYVueltaAMarkdownYTxt() {
        val rtf = """{\rtf1\ansi{\fonttbl{\f0 Arial;}}\pard\outlinelevel0 Titulo\par""" +
            """\pard Texto {\b negrita}\par""" +
            """\pard\ls1 {\listtext\'b7\tab}Uno\par\pard\ls1 {\listtext\'b7\tab}Dos\par""" +
            """\pard\trowd\cellx1000\cellx2000\intbl A\cell B\cell\row""" +
            """\trowd\cellx1000\cellx2000\intbl C\cell D\cell\row\pard\par}"""
        val d = leer(rtf)
        val md = ByteArrayOutputStream().also { EscritorMarkdown().escribir(d, it) }.toString("UTF-8")
        val txt = ByteArrayOutputStream().also { EscritorTxt().escribir(d, it) }.toString("UTF-8")
        assertEquals(
            "# Titulo\n\nTexto **negrita**\n\n- Uno\n- Dos\n\n|  |  |\n| --- | --- |\n| A | B |\n| C | D |\n\n",
            md,
        )
        assertEquals("Titulo\n\nTexto negrita\n\n- Uno\n- Dos\n\nA\tB\nC\tD\n\n", txt)
    }

    // ---- ronda 2: tope de unidades y robustez ----
    private fun unidades(d: Documento): Int = d.bloques.sumOf { b ->
        when (b) {
            is Tabla -> 1 + b.filas.sumOf { 1 + it.size }
            is Lista -> 1 + b.elementos.size
            else -> 1
        }
    }

    @Test fun K43_maxBloquesCuentaFilasYCeldasDeTabla() {
        val rtf = "{\\rtf1" + "\\trowd\\cell\\row".repeat(1000) + "}"
        val d = leer(rtf, Limites(maxBloques = 50))
        assertTrue("unidades ${unidades(d)}", unidades(d) in 1..50)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test fun K43_maxBloquesCuentaElementosDeLista() {
        val rtf = "{\\rtf1" + "\\pard\\ls1 x\\par".repeat(1000) + "}"
        val d = leer(rtf, Limites(maxBloques = 50))
        assertTrue("unidades ${unidades(d)}", unidades(d) in 1..50)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
        assertTrue(d.bloques.single() is Lista)
    }

    @Test fun K43_binConLlavesEnLosDatosNoRompeElTexto() {
        assertEquals("AB", unParrafo("{\\rtf1 A{\\*\\x\\bin3 }}}}B\\par}"))
    }

    @Test fun K43_parametroDe20DigitosNoFalla() {
        assertEquals("AB", unParrafo("{\\rtf1 A\\li99999999999999999999 B\\par}"))
        assertEquals("AB", unParrafo("{\\rtf1 A\\b99999999999999999999 B\\par}"))
    }

    @Test fun K43_bytesAltosSeguidosDeDigitosNoFallan() {
        val datos = ("{\\rtf1 \uC999" + "999\\par}").toByteArray(Charsets.UTF_8)
        val r = LectorRtf().leer(ByteArrayInputStream(datos), Limites())
        assertTrue(r is ResultadoLectura.Exito)
        assertTrue(textoDe((r as ResultadoLectura.Exito).documento.bloques[0]).endsWith("999"))
    }
}