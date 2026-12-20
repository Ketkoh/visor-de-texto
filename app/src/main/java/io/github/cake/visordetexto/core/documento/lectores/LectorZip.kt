package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.zip.ResultadoIndice
import io.github.cake.visordetexto.core.zip.leerIndiceZipConVentana
import io.github.cake.visordetexto.core.zip.nombreVisibleZip
import java.io.InputStream

/**
 * Lista el contenido de un ZIP leyendo solo su directorio central. No descomprime nada
 * (no usa ZipInputStream, ZipFile ni Inflater) y no abre los ZIP anidados: se listan como una entrada más.
 *
 * Lee la entrada en flujo y conserva solo los últimos 16 MiB (ventana circular): el directorio central
 * debe caber en esa ventana. No usa `Limites.maxBytesEntrada`: el tope de lectura propio es de 4 GiB.
 *
 * Señala riesgos (ruta peligrosa, cifrado, posible bomba, nombre engañoso, doble extensión ejecutable,
 * duplicados); no garantiza que el archivo sea seguro.
 */
class LectorZip internal constructor(
    private val tamVentana: Int,
    private val topeLectura: Long,
) : LectorDocumento {
    /** Lector con la ventana (16 MiB) y el tope de lectura (4 GiB) normales. */
    constructor() : this(VENTANA_FINAL, TOPE_LECTURA)

    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.ZIP)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura =
        when (val r = leerIndiceZipConVentana(entrada, limites, tamVentana, topeLectura)) {
            is ResultadoIndice.Error -> ResultadoLectura.Error(r.codigo, r.detalle)
            is ResultadoIndice.Exito -> ResultadoLectura.Exito(construir(r))
        }

    private fun construir(indice: ResultadoIndice.Exito): Documento {
        val entradas = indice.entradas
        var archivos = 0
        var carpetas = 0
        var sumaSin = 0L
        var sumaComp = 0L
        for (e in entradas) {
            if (e.carpeta) carpetas++ else archivos++
            sumaSin = sumarSaturado(sumaSin, e.sinComprimir)
            sumaComp = sumarSaturado(sumaComp, e.comprimido)
        }

        val filas = ArrayList<List<Celda>>(entradas.size + 1)
        filas.add(listOf("Nombre", "Tamaño", "Comprimido", "Fecha", "Observaciones").map(::celda))
        for (e in entradas) {
            filas.add(
                listOf(
                    celda(nombreVisibleZip(acortar(e.nombre))),
                    celda(if (e.carpeta) "-" else formatearTamano(e.sinComprimir)),
                    celda(if (e.carpeta) "-" else formatearTamano(e.comprimido)),
                    celda(e.fecha),
                    celda(e.observaciones.joinToString(", ")),
                ),
            )
        }

        val resumen = "$archivos archivos, $carpetas carpetas. " +
            "Tamaño sin comprimir: ${formatearTamano(sumaSin)}. Tamaño comprimido: ${formatearTamano(sumaComp)}."
        val bloques = listOf(
            Encabezado(1, listOf(Tramo("Contenido del archivo ZIP"))),
            Parrafo(listOf(Tramo(resumen))),
            Tabla(filas, true),
        )
        return Documento(Metadatos(FormatoDocumento.ZIP), bloques, indice.avisos)
    }

    private fun celda(texto: String) = Celda(if (texto.isEmpty()) emptyList() else listOf(Tramo(texto)))

    private fun sumarSaturado(a: Long, b: Long): Long = if (a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b

    private fun acortar(n: String): String = if (n.length > 255) n.substring(0, 255) + "\u2026" else n

    private companion object {
        const val VENTANA_FINAL = 16 * 1024 * 1024
        const val TOPE_LECTURA = 4L * 1024 * 1024 * 1024
    }
}
