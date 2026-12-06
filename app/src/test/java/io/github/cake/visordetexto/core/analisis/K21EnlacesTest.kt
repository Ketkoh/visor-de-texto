package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K21EnlacesTest {
    private fun doc(vararg b: Bloque) = Documento(Metadatos(FormatoDocumento.HTML), b.toList(), emptyList())
    private fun enl(texto: String, url: String) = Parrafo(listOf(Tramo(texto, enlace = url)))
    private fun detectar(vararg b: Bloque) = DetectorEnlaces().detectar(doc(*b))
    private fun codigos(texto: String, url: String) = detectar(enl(texto, url)).map { it.codigo }

    @Test
    fun K21_A1_cadaCodigoConSuGravedad() {
        fun gravedad(texto: String, url: String, codigo: String) =
            detectar(enl(texto, url)).first { it.codigo == codigo }.gravedad
        assertEquals(Gravedad.PELIGRO, gravedad("x", "javascript:alert(1)", "K21_ESQUEMA_PELIGROSO"))
        assertEquals(Gravedad.PELIGRO, gravedad("x", "https://banco.com@malo.example/", "K21_USUARIO_EN_URL"))
        assertEquals(Gravedad.PELIGRO, gravedad("www.banco.com", "https://malo.example/", "K21_TEXTO_DISTINTO"))
        assertEquals(Gravedad.PRECAUCION, gravedad("x", "http://10.0.0.1/", "K21_IP"))
        assertEquals(Gravedad.PRECAUCION, gravedad("x", "http://xn--pypal-4ve.com/", "K21_PUNYCODE"))
        assertEquals(Gravedad.PRECAUCION, gravedad("x", "http://españa.es", "K21_HOST_INTERNACIONAL"))
        assertEquals(Gravedad.PELIGRO, gravedad("x", "http://pаypal.com", "K21_HOST_MEZCLADO"))
        assertEquals(Gravedad.INFORMATIVO, gravedad("x", "https://bit.ly/abc", "K21_ACORTADOR"))
        val h = detectar(enl("x", "javascript:1")).first()
        assertEquals(CategoriaHallazgo.ENLACE_ENGANOSO, h.categoria)
        assertTrue(h.titulo.length <= 60 && h.detalle.length <= 300)
    }

    @Test
    fun K21_A2_variantesDeEsquema() {
        for (u in listOf(
            "JavaScript:alert(1)", "  javascript:alert(1)", "java\tscript:alert(1)", "java\nscript:alert(1)",
            "data:text/html;base64,PGgxPg==", "VBScript:x", "file:///etc/passwd",
        )) {
            assertTrue(u, "K21_ESQUEMA_PELIGROSO" in codigos("clic", u))
        }
    }

    @Test
    fun K21_A3_textoDistinto() {
        assertTrue("K21_TEXTO_DISTINTO" in codigos("www.banco.com", "https://banco.com.malo.example/"))
        assertTrue("K21_TEXTO_DISTINTO" !in codigos("https://banco.com/login", "https://www.banco.com/otra"))
        assertTrue(codigos("Haz clic aquí", "https://malo.example/").isEmpty())
        assertTrue("K21_TEXTO_DISTINTO" !in codigos("banco.com.mx", "https://login.banco.com.mx/"))
        assertTrue("K21_TEXTO_DISTINTO" in codigos("banco.com.mx", "https://otro.com.mx/"))
    }

    @Test
    fun K21_A4_tramosConsecutivosFormanUnEnlace() {
        val p = Parrafo(
            listOf(
                Tramo("www.", negrita = true, enlace = "https://malo.example/"),
                Tramo("banco.com", enlace = "https://malo.example/"),
            ),
        )
        val r = detectar(p)
        assertEquals(1, r.size)
        assertEquals("K21_TEXTO_DISTINTO", r[0].codigo)
        assertEquals(1, r[0].ocurrencias)
        assertTrue(r[0].muestra!!.startsWith("«www.banco.com»"))
    }

    @Test
    fun K21_A5_ip() {
        for (u in listOf("http://192.168.0.1/", "http://3232235777/", "http://0xC0A80001/", "http://[::1]/", "http://0300.0250.0.1/")) {
            assertTrue(u, "K21_IP" in codigos("x", u))
        }
        assertTrue(codigos("x", "http://1.2.3.4.example.com/").isEmpty())
    }

    @Test
    fun K21_A6_punycodeEInternacional() {
        val p = detectar(enl("x", "http://xn--pypal-4ve.com/")).first { it.codigo == "K21_PUNYCODE" }
        assertTrue(p.muestra!!, p.muestra!!.contains("xn--pypal-4ve.com") && p.muestra!!.contains("pаypal.com"))
        val m = detectar(enl("x", "http://pаypal.com")).map { it.codigo to it.gravedad }
        assertTrue(("K21_HOST_MEZCLADO" to Gravedad.PELIGRO) in m)
        assertTrue(m.none { it.first == "K21_HOST_INTERNACIONAL" })
        val i = detectar(enl("x", "http://españa.es"))
        assertEquals(listOf("K21_HOST_INTERNACIONAL"), i.map { it.codigo })
        assertEquals(Gravedad.PRECAUCION, i[0].gravedad)
    }

    @Test
    fun K21_A7_noSalen() {
        for (u in listOf("mailto:a@b.com", "tel:+123456", "#seccion", "capitulo2.html", "", "   ")) {
            assertTrue(u, codigos("Ir", u).isEmpty())
        }
        assertTrue(codigos("Ejemplo", "https://ejemplo.com").isEmpty())
        assertTrue(detectar(Parrafo(listOf(Tramo("sin enlace")))).isEmpty())
    }

    @Test
    fun K21_A8_agrupado() {
        val bloques = (1..300).map { enl("clic", "https://bit.ly/a$it") }.toTypedArray()
        val r = detectar(*bloques)
        assertEquals(1, r.size)
        assertEquals("K21_ACORTADOR", r[0].codigo)
        assertEquals(300, r[0].ocurrencias)
        assertEquals("Bloque 1 (párrafo)", r[0].ubicacion)
    }

    @Test
    fun K21_A9_celdaYListaAnidada() {
        val mal = Tramo("x", enlace = "javascript:1")
        val tabla = Tabla(listOf(listOf(Celda(listOf(Tramo("a"))), Celda(listOf(mal)))), false)
        val r = detectar(Encabezado(1, listOf(Tramo("t"))), tabla)
        assertEquals("Bloque 2 (tabla)", r.single().ubicacion)

        var interior: Bloque = Parrafo(listOf(mal))
        repeat(50) { interior = Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(Tramo("y"))), interior)))) }
        val l = detectar(BloqueCodigo("c"), interior)
        assertEquals("Bloque 2 (lista)", l.single().ubicacion)
        val t = detectar(Encabezado(2, listOf(mal)))
        assertEquals("Bloque 1 (título)", t.single().ubicacion)
    }

    @Test
    fun K21_A10_robustez() {
        val enorme = "a".repeat(100_000)
        val casos = listOf(
            "http://$enorme.com/", "http://" + "a.".repeat(50_000), "javascript:$enorme", "http://" + "@".repeat(100_000),
            "http://xn--$enorme.com", "http://[$enorme", enorme, "http://", "http://@", "http://[", "://x", "http:///",
            "//", ":", "http://:80", "http://" + "é".repeat(100_000),
        )
        repeat(3) { detectar(enl(enorme, "http://$enorme.com/")) } // calentamiento
        for (u in casos) {
            val t0 = System.nanoTime()
            val r = detectar(enl(enorme, u))
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertNotNull(r)
            assertTrue("${u.take(30)} tardó $ms ms", ms < 100)
        }
        assertEquals(1, detectar(enl("x", "http://@")).size)
    }

    @Test
    fun K21_A10_maximo50Hallazgos() {
        val bloques = (1..200).map { enl("x", "http://h$it.example.com@malo$it.example/") }.toTypedArray()
        assertEquals(50, detectar(*bloques).size)
    }

    @Test
    fun K21_A12_muestraSegura() {
        val r = detectar(enl("a‮b", "javascript:x"))
        assertTrue(r.single().muestra!!.contains("⟨U+202E⟩"))
    }

    @Test
    fun K21_R2_nombresDeArchivoNoSonDireccion() {
        for (n in listOf("informe.pdf", "notas.md", "datos.xlsx", "etc.etc", "app.kt")) {
            assertTrue(n, codigos(n, "https://drive.example/x").isEmpty())
        }
        for (n in listOf("banco.com", "banco.mx", "pagos.io")) {
            assertTrue(n, "K21_TEXTO_DISTINTO" in codigos(n, "https://malo.example/"))
        }
    }
    @Test
    fun K21_R3_barrasRaras() {
        for (u in listOf("https:/malo.example", "https:///malo.example", "https:/\\malo.example", "http:\\\\malo.example")) {
            assertTrue(u, "K21_TEXTO_DISTINTO" in codigos("www.banco.com", u))
        }
        assertTrue("K21_USUARIO_EN_URL" in codigos("x", "https:/banco.com@malo.example/"))
    }

    @Test
    fun K21_R3_textoConPalabrasAlrededor() {
        assertTrue(codigos("www.ejemplo.com para mas informacion", "https://ejemplo.com/").isEmpty())
        assertTrue(codigos("https://ejemplo.com y mas", "https://ejemplo.com/").isEmpty())
        assertTrue("K21_TEXTO_DISTINTO" in codigos("Visita www.banco.com.", "https://malo.example/"))
        assertTrue(codigos("www.banco.com.", "https://banco.com/").isEmpty())
    }

    @Test
    fun K21_R3_peligroNoSePierde() {
        val bloques = (1..1000).map { enl("x", "http://10.0.${it / 250}.${it % 250}/") }.toMutableList<Bloque>()
        bloques.add(enl("x", "javascript:alert(1)"))
        val r = detectar(*bloques.toTypedArray())
        assertTrue(r.any { it.codigo == "K21_ESQUEMA_PELIGROSO" })
        assertEquals(50, r.size)
    }}
