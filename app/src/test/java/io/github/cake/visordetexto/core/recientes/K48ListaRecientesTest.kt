package io.github.cake.visordetexto.core.recientes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class K48ListaRecientesTest {

    private fun r(n: Int, pos: Long = 0L) = Reciente("content://x/$n", "f$n.txt", "TXT", n.toLong(), pos)

    @Test
    fun K48_recientes_agregarPoneElNuevoPrimero() {
        val res = agregar(listOf(r(1), r(2)), r(3))
        assertEquals(listOf(r(3), r(1), r(2)), res.lista)
        assertTrue(res.expulsados.isEmpty())
    }

    @Test
    fun K48_recientes_duplicadoSeMueveAlPrincipioSinRepetir() {
        val res = agregar(listOf(r(1), r(2), r(3)), r(2).copy(abiertoEnMs = 99))
        assertEquals(listOf("content://x/2", "content://x/1", "content://x/3"), res.lista.map { it.uri })
        assertEquals(99L, res.lista[0].abiertoEnMs)
        assertTrue(res.expulsados.isEmpty())
    }

    @Test
    fun K48_recientes_conservaPosicionAnteriorSiLaNuevaEsCero() {
        val res = agregar(listOf(r(1, pos = 42)), r(1))
        assertEquals(42L, res.lista[0].posicion)
        val res2 = agregar(listOf(r(1, pos = 42)), r(1, pos = 7))
        assertEquals(7L, res2.lista[0].posicion)
    }

    @Test
    fun K48_recientes_topeDe10ExpulsaAlMasAntiguo() {
        var lista = emptyList<Reciente>()
        for (i in 1..MAX_RECIENTES) lista = agregar(lista, r(i)).lista
        assertEquals(MAX_RECIENTES, lista.size)
        val res = agregar(lista, r(11))
        assertEquals(MAX_RECIENTES, res.lista.size)
        assertEquals(listOf(r(1)), res.expulsados)
        assertEquals(r(11), res.lista.first())
    }

    @Test
    fun K48_recientes_repetirUnoExistenteConListaLlenaNoExpulsa() {
        var lista = emptyList<Reciente>()
        for (i in 1..MAX_RECIENTES) lista = agregar(lista, r(i)).lista
        val res = agregar(lista, r(1))
        assertTrue(res.expulsados.isEmpty())
        assertEquals(MAX_RECIENTES, res.lista.size)
    }

    @Test
    fun K48_recientes_quitarYActualizarPosicion() {
        val lista = listOf(r(1), r(2))
        assertEquals(listOf(r(2)), quitar(lista, "content://x/1"))
        assertEquals(lista, quitar(lista, "content://x/9"))
        val act = actualizarPosicion(lista, "content://x/2", 15)
        assertEquals(listOf(0L, 15L), act.map { it.posicion })
        assertEquals(lista, actualizarPosicion(lista, "content://x/9", 5))
    }

    @Test
    fun K48_recientes_idaYVueltaConTabulacionesYSaltosEnElNombre() {
        val lista = listOf(
            Reciente("content://a/b\tc", "raro\tnombre\ncon\r\nsaltos\\y barra", "DOCX", 1234567890123L, 55L),
            Reciente("content://a/2", null, null, 5L),
            Reciente("content://a/3", "", "", 6L, 3L),
            Reciente("content://a/4", "\\0", "\\n", 7L),
        )
        val texto = serializar(lista)
        assertEquals(lista.size, texto.split('\n').size)
        assertEquals(lista, deserializar(texto))
    }

    @Test
    fun K48_recientes_lineaCorruptaSeDescartaSinError() {
        val buena = serializar(listOf(r(1)))
        val texto = "basura\n$buena\ncontent://x\tnombre\tTXT\tNOES\t0\ncontent://x\ta\\q\tTXT\t1\t0\n\ta\tb\t1\t0"
        assertEquals(listOf(r(1)), deserializar(texto))
    }

    @Test
    fun K48_recientes_posicionNegativaSeLlevaACero() {
        assertEquals(0L, agregar(emptyList(), r(1, pos = -5)).lista[0].posicion)
        assertEquals(0L, actualizarPosicion(listOf(r(1, pos = 4)), "content://x/1", -9)[0].posicion)
    }

    @Test
    fun K48_recientes_nuloOVacioDaListaVacia() {
        assertTrue(deserializar(null).isEmpty())
        assertTrue(deserializar("").isEmpty())
    }

    @Test
    fun K48_recientes_leerRespetaElMaximoYQuitaRepetidos() {
        val muchos = (1..25).map { r(it) }
        val texto = muchos.joinToString("\n") { serializar(listOf(it)) } + "\n" + serializar(listOf(r(1)))
        val leida = deserializar(texto)
        assertEquals(MAX_RECIENTES, leida.size)
        assertEquals(muchos.take(MAX_RECIENTES), leida)
        assertEquals(1, deserializar(serializar(listOf(r(1))) + "\n" + serializar(listOf(r(1)))).size)
    }
}