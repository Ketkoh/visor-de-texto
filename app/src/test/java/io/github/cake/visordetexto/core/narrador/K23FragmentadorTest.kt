package io.github.cake.visordetexto.core.narrador

import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class K23FragmentadorTest {

    private fun doc(vararg b: Bloque) = Documento(Metadatos(FormatoDocumento.TXT), b.toList(), emptyList())
    private fun p(t: String) = Parrafo(listOf(Tramo(t)))
    private fun textos(d: Documento) = FragmentadorNarracion.desdeDocumento(d).map { it.texto }

    @Test
    fun K23_A1_parrafoLargoSinPuntosNoPasaDelMaximo() {
        val f = FragmentadorNarracion.desdeDocumento(doc(p("a".repeat(20_000))), 3500)
        assertTrue(f.size >= 6)
        assertTrue(f.all { it.texto.length <= 3500 })
        assertEquals(20_000, f.sumOf { it.texto.length })
    }

    @Test
    fun K23_A1_emojisEnElBordeNoSePartenYNoSuperanElMaximo() {
        val emoji = "😀"
        for (relleno in 0..3) {
            val texto = "a".repeat(relleno) + emoji.repeat(5000)
            val f = FragmentadorNarracion.desdeDocumento(doc(p(texto)), 100)
            assertTrue(f.all { it.texto.length <= 100 })
            for (fr in f) {
                assertFalse(Character.isLowSurrogate(fr.texto.first()))
                assertFalse(Character.isHighSurrogate(fr.texto.last()))
            }
            assertEquals(texto, f.joinToString("") { it.texto })
        }
    }

    @Test
    fun K23_A1_cortaEnFinDeOracionYLuegoEnComaYEspacio() {
        val oracion = "Esta es una oracion de prueba. "
        val f = FragmentadorNarracion.desdeDocumento(doc(p(oracion.repeat(30))), 100)
        assertTrue(f.size > 1)
        assertTrue(f.all { it.texto.length <= 100 && it.texto.endsWith(".") })
        val comas = FragmentadorNarracion.desdeDocumento(doc(p("uno dos tres, cuatro cinco seis, siete ocho nueve")), 20)
        assertEquals("uno dos tres,", comas.first().texto)
        val espacios = FragmentadorNarracion.desdeDocumento(doc(p("palabra ".repeat(10))), 20)
        assertTrue(espacios.all { it.texto.length <= 20 && !it.texto.startsWith(" ") && !it.texto.endsWith(" ") })
        assertTrue(espacios.all { it.texto.split(" ").all { w -> w == "palabra" } })
    }

    @Test
    fun K23_A2_encabezadoParrafoCodigoImagenYSeparador() {
        val t = textos(
            doc(
                Encabezado(1, listOf(Tramo("Titulo "), Tramo("uno", negrita = true))),
                p("Hola."),
                BloqueCodigo("val x = 1\nval y = 2"),
                Imagen("Un gato"),
                Imagen(null),
                Imagen("  "),
                Separador,
                p("Fin."),
            ),
        )
        assertEquals(
            listOf(
                "Titulo uno", "Hola.", "Bloque de código. val x = 1 val y = 2",
                "Imagen: Un gato", "Imagen sin descripción", "Imagen sin descripción", "Fin.",
            ),
            t,
        )
    }

    @Test
    fun K23_A2_listaAnidadaSeAplanaEnOrden() {
        val interna = Lista(false, listOf(ElementoLista(listOf(p("hijo uno"))), ElementoLista(listOf(p("hijo dos")))))
        val lista = Lista(
            true,
            listOf(ElementoLista(listOf(p("primero"), interna)), ElementoLista(listOf(p("segundo")))),
        )
        assertEquals(
            listOf("Elemento 1: primero", "Elemento 1: hijo uno", "Elemento 2: hijo dos", "Elemento 2: segundo"),
            textos(doc(lista)),
        )
    }

    @Test
    fun K23_A2_tablaDe250FilasAvisaLas50Restantes() {
        val filas = (1..250).map { listOf(Celda(listOf(Tramo("a$it"))), Celda(listOf(Tramo("b"))), Celda(listOf(Tramo("c")))) }
        val f = FragmentadorNarracion.desdeDocumento(doc(Tabla(filas, true)))
        assertEquals(201, f.size)
        assertEquals("Tabla. Fila 1: a1; b; c.", f[0].texto)
        assertEquals("Fila 2: a2; b; c.", f[1].texto)
        assertEquals("Fila 200: a200; b; c.", f[199].texto)
        assertEquals("La tabla continúa con 50 filas más.", f[200].texto)
        assertEquals((0..200).toList(), f.map { it.indice })
    }

    @Test
    fun K23_A3_quitaInvisiblesYConservaAcentosYEmojis() {
        val sucio = "a‮b​c\u0007d﻿e⁦f"
        val f = textos(doc(p(sucio)))
        assertEquals(listOf("abcdef"), f)
        val bueno = "Canción año ñandú 😀"
        assertEquals(listOf(bueno), textos(doc(p(bueno))))
        assertEquals("uno dos", FragmentadorNarracion.limpiar("uno\ndos"))
    }

    @Test
    fun K23_A4_lineasSeUnenSeparanYConservanElNumeroDeLinea() {
        val lineas = sequenceOf(
            10L to "Primera linea", 11L to "sigue aqui.", 12L to "", 13L to "  ",
            14L to "Otro parrafo", 15L to "​", 16L to "Tercero",
        )
        val f = FragmentadorNarracion.desdeLineas(lineas)
        assertEquals(listOf("Primera linea sigue aqui.", "Otro parrafo", "Tercero"), f.map { it.texto })
        assertEquals(listOf(10, 14, 16), f.map { it.indiceBloque })
        assertEquals(listOf(0, 1, 2), f.map { it.indice })
    }

    @Test
    fun K23_A4_lineasRespetanMaxFragmentosYNoConsumenDeMas() {
        var consumidas = 0
        val lineas = generateSequence(1L) { it + 1 }.map { consumidas++; it to if (it % 2 == 0L) "" else "texto $it" }
        val f = FragmentadorNarracion.desdeLineas(lineas, maxFragmentos = 5)
        assertEquals(5, f.size)
        assertTrue(consumidas < 50)
        val largo = FragmentadorNarracion.desdeLineas(sequenceOf(1L to "x".repeat(10_000)), maxCaracteres = 100, maxFragmentos = 7)
        assertEquals(7, largo.size)
        assertTrue(largo.all { it.texto.length <= 100 })
    }

    @Test
    fun K23_A5_documentoDe200000BloquesEnMenosDe2sSinDesbordarPila() {
        var anidada: Lista = Lista(false, listOf(ElementoLista(listOf(p("fondo")))))
        repeat(64) { anidada = Lista(false, listOf(ElementoLista(listOf(p("nivel $it"), anidada)))) }
        val bloques = ArrayList<Bloque>(200_000)
        bloques.add(anidada)
        for (i in 1 until 200_000) bloques.add(if (i % 3 == 0) Encabezado(2, listOf(Tramo("t$i"))) else p("Parrafo numero $i. Con dos oraciones."))
        val d = Documento(Metadatos(FormatoDocumento.TXT), bloques, emptyList())
        val ini = System.nanoTime()
        val f = FragmentadorNarracion.desdeDocumento(d)
        val ms = (System.nanoTime() - ini) / 1_000_000
        assertTrue("tardó $ms ms", ms < 2000)
        assertTrue(f.size >= 200_000)
        assertEquals("Elemento 1: nivel 63", f.first().texto)
        assertEquals("Elemento 1: fondo", f[64].texto)
    }
}
