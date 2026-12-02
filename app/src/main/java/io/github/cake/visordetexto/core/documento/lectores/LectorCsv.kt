package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream

/**
 * Lector de CSV (RFC 4180) que produce una única [Tabla] con la primera fila como encabezado.
 *
 * Detecta el separador entre `,`, `;` y TAB. Las filas irregulares se conservan tal cual.
 */
class LectorCsv : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.CSV)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura {
        val texto = when (val r = leerTexto(entrada, limites)) {
            is ResultadoTexto.Fallo -> return r.error
            is ResultadoTexto.Texto -> r.texto
        }
        val separador = detectarSeparador(texto)
        val filas = ArrayList<List<Celda>>()
        var omitidas = 0
        val sinCerrar = analizar(texto, separador) { campos ->
            if (filas.size < MAX_FILAS) {
                filas.add(campos.map { Celda(listOf(Tramo(it))) })
            } else {
                omitidas++
            }
        }
        val avisos = mutableListOf<Aviso>()
        if (omitidas > 0) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "se omitieron $omitidas filas (máximo $MAX_FILAS)"))
        }
        if (sinCerrar) avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "comilla sin cerrar"))
        val bloques = if (filas.isEmpty()) emptyList() else listOf(Tabla(filas, true))
        return ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.CSV), bloques, avisos))
    }

    private companion object {
        const val MAX_FILAS = 10_000
        val CANDIDATOS = charArrayOf(',', ';', '\t')

        /** Cuenta separadores fuera de comillas en las primeras 5 líneas lógicas. */
        fun detectarSeparador(texto: String): Char {
            val conteos = Array(CANDIDATOS.size) { IntArray(5) }
            var linea = 0
            var enComillas = false
            for (c in texto) {
                if (c == '"') {
                    enComillas = !enComillas
                } else if (!enComillas) {
                    if (c == '\n') {
                        linea++
                        if (linea >= 5) break
                    } else {
                        val i = CANDIDATOS.indexOf(c)
                        if (i >= 0) conteos[i][linea]++
                    }
                }
            }
            var mejor = 0
            var mejorPuntaje = Pair(-1, -1)
            for (i in CANDIDATOS.indices) {
                val cs = conteos[i]
                val primero = cs.firstOrNull { it > 0 } ?: 0
                val consistentes = if (primero == 0) 0 else cs.count { it == primero }
                val puntaje = Pair(consistentes, cs.sum())
                val mayor = puntaje.first > mejorPuntaje.first ||
                    (puntaje.first == mejorPuntaje.first && puntaje.second > mejorPuntaje.second)
                if (mayor) {
                    mejor = i
                    mejorPuntaje = puntaje
                }
            }
            return if (mejorPuntaje.first <= 0) ',' else CANDIDATOS[mejor]
        }

        /** Recorre el CSV y entrega cada registro. Devuelve `true` si quedó una comilla sin cerrar. */
        fun analizar(texto: String, sep: Char, alFila: (List<String>) -> Unit): Boolean {
            var campos = ArrayList<String>()
            val campo = StringBuilder()
            var enComillas = false
            var habiaComillasFila = false
            var inicioCampo = true
            var sinCerrar = false
            var i = 0
            fun cerrarCampo() {
                campos.add(campo.toString())
                campo.setLength(0)
                inicioCampo = true
            }
            fun cerrarFila() {
                cerrarCampo()
                // Las líneas completamente vacías se ignoran.
                if (!(campos.size == 1 && campos[0].isEmpty() && !habiaComillasFila)) alFila(campos)
                campos = ArrayList()
                habiaComillasFila = false
            }
            while (i < texto.length) {
                val c = texto[i]
                if (enComillas) {
                    if (c == '"') {
                        if (i + 1 < texto.length && texto[i + 1] == '"') {
                            campo.append('"')
                            i++
                        } else {
                            enComillas = false
                        }
                    } else {
                        campo.append(c)
                    }
                } else if (c == '"' && inicioCampo) {
                    enComillas = true
                    habiaComillasFila = true
                    inicioCampo = false
                } else if (c == sep) {
                    cerrarCampo()
                } else if (c == '\n') {
                    cerrarFila()
                } else {
                    campo.append(c)
                    inicioCampo = false
                }
                i++
            }
            if (enComillas) sinCerrar = true
            if (campo.isNotEmpty() || campos.isNotEmpty() || habiaComillasFila) cerrarFila()
            return sinCerrar
        }

    }
}