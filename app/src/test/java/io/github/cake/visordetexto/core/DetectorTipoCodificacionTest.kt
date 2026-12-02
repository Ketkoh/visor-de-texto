package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class DetectorTipoCodificacionTest {

    @Test
    fun K05_tablaCasosDeterministas() {
        data class Caso(
            val nombre: String,
            val entrada: ByteArray,
            val muestraTruncada: Boolean = false,
            val esperado: ResultadoDeteccion,
        )

        val casos = listOf(
            Caso("01_vacio", ByteArray(0), false, ResultadoDeteccion(TipoArchivo.VACIO, null, false, Confianza.ALTA)),
            Caso("02_ascii_puro", "Hola mundo 123\n\tLinea 2\r\n".toByteArray(Charsets.US_ASCII), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, true, Confianza.ALTA)),
            Caso("03_utf8_tildes_enie", "Canción de otoño en España: áéíóúüñ ÁÉÍÓÚÜÑ €".toByteArray(Charsets.UTF_8), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.ALTA)),
            Caso("04_utf8_con_bom", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Texto con BOM".toByteArray(Charsets.UTF_8), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8_CON_BOM, false, Confianza.ALTA)),
            Caso("05_utf16le_con_bom", byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Hola UTF-16LE".toByteArray(Charsets.UTF_16LE), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF16LE, false, Confianza.ALTA)),
            Caso("06_utf16be_con_bom", byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "Hola UTF-16BE".toByteArray(Charsets.UTF_16BE), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF16BE, false, Confianza.ALTA)),
            Caso("07_utf16le_sin_bom", "Configuración del sistema en español".toByteArray(Charsets.UTF_16LE), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF16LE, false, Confianza.MEDIA)),
            Caso("08_utf16be_sin_bom", "Configuración del sistema en español".toByteArray(Charsets.UTF_16BE), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF16BE, false, Confianza.MEDIA)),
            Caso("09_windows1252_bytes_sueltos", byteArrayOf(0xF1.toByte(), 0xE9.toByte()), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.WINDOWS_1252, false, Confianza.MEDIA)),
            Caso("10_utf8_invalido_en_medio", byteArrayOf(0x41, 0x42, 0xC3.toByte(), 0x28, 0x43, 0x44), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.WINDOWS_1252, false, Confianza.MEDIA)),
            Caso("11_binario_nul_dispersos", byteArrayOf(0x48, 0x6F, 0x6C, 0x61, 0x00, 0x4D, 0x75, 0x6E, 0x00, 0x64, 0x6F), false, ResultadoDeteccion(TipoArchivo.BINARIO, null, false, Confianza.ALTA)),
            Caso("12_binario_controles", byteArrayOf(0x41, 0x42, 0x01, 0x02, 0x03, 0x43, 0x44, 0x45, 0x46, 0x47), false, ResultadoDeteccion(TipoArchivo.BINARIO, null, false, Confianza.ALTA)),
            Caso("13_pdf", "%PDF-1.7\n%âãÏÓ\n".toByteArray(Charsets.ISO_8859_1), false, ResultadoDeteccion(TipoArchivo.PDF, null, false, Confianza.ALTA)),
            Caso("14_zip", byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00), false, ResultadoDeteccion(TipoArchivo.ZIP, null, false, Confianza.ALTA)),
            Caso("15_7z", byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C, 0x00, 0x04), false, ResultadoDeteccion(TipoArchivo.SIETE_Z, null, false, Confianza.ALTA)),
            Caso("16_rar", byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00), false, ResultadoDeteccion(TipoArchivo.RAR, null, false, Confianza.ALTA)),
            Caso("17_gzip", byteArrayOf(0x1F, 0x8B.toByte(), 0x08, 0x00, 0x00, 0x00, 0x00, 0x00), false, ResultadoDeteccion(TipoArchivo.GZIP, null, false, Confianza.ALTA)),
            Caso("18_k05b_hola_e9_no_truncado", byteArrayOf(0x48, 0x6F, 0x6C, 0x61, 0x20, 0xE9.toByte()), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.WINDOWS_1252, false, Confianza.MEDIA)),
            Caso("19_k05b_hola_e9_truncado", byteArrayOf(0x48, 0x6F, 0x6C, 0x61, 0x20, 0xE9.toByte()), true, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.MEDIA)),
            Caso("20_k05b_cafe_utf8_completo", byteArrayOf(0x43, 0x61, 0x66, 0xC3.toByte(), 0xA9.toByte()), false, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.ALTA)),
            Caso("21_k05b_cafe_utf8_truncado", byteArrayOf(0x43, 0x61, 0x66, 0xC3.toByte()), true, ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.MEDIA)),
        )

        for (caso in casos) {
            val obtenido = detectar(caso.entrada, caso.muestraTruncada)
            assertEquals("Falló caso ${caso.nombre}", caso.esperado, obtenido)
        }
        println("[K-05b] Total casos en tabla determinista: ${casos.size}")
    }

    private val cafe4Bytes = byteArrayOf(0x43, 0x61, 0x66, 0xE9.toByte())

    @Test
    fun K16r_cafe4Bytes_noTruncada() {
        assertEquals(
            ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.WINDOWS_1252, false, Confianza.MEDIA),
            detectar(cafe4Bytes, false),
        )
    }

    @Test
    fun K16r_cafe4Bytes_truncada() {
        assertEquals(
            ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.MEDIA),
            detectar(cafe4Bytes, true),
        )
    }

    @Test
    fun K16r_cafeAlFinalDe64KiB() {
        val entrada = ByteArray(65_532) { 0x61 } + cafe4Bytes
        assertEquals(65_536, entrada.size)
        assertEquals(
            ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.WINDOWS_1252, false, Confianza.MEDIA),
            detectar(entrada, false),
        )
    }

    @Test
    fun K05_utf8RechazaSobrelargasSustitutosYFueraDeRango() {
        assertEquals(Codificacion.WINDOWS_1252, detectar(byteArrayOf(0x41, 0xC0.toByte(), 0xAF.toByte(), 0x42)).codificacion)
        assertEquals(Codificacion.WINDOWS_1252, detectar(byteArrayOf(0x41, 0xED.toByte(), 0xA0.toByte(), 0x80.toByte(), 0x42)).codificacion)
        assertEquals(Codificacion.WINDOWS_1252, detectar(byteArrayOf(0x41, 0xF4.toByte(), 0x90.toByte(), 0x80.toByte(), 0x80.toByte(), 0x42)).codificacion)
    }

    @Test
    fun K05_controlesPermitidosNoMarcanBinario() {
        val res = detectar("\t\n\r\u000C\t\n\r\u000CHola".toByteArray(Charsets.UTF_8))
        assertEquals(TipoArchivo.TEXTO, res.tipo)
        assertEquals(Codificacion.UTF8, res.codificacion)
        assertTrue(res.soloAscii)
    }

    @Test
    fun K05_bomUtf16ConCerosPosterioresNoEsCasoEspecial() {
        val res = detectar(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00, 0x41, 0x00))
        assertEquals(TipoArchivo.TEXTO, res.tipo)
        assertEquals(Codificacion.UTF16LE, res.codificacion)
        assertEquals(Confianza.ALTA, res.confianza)
    }

    @Test
    fun K05b_propiedadDeCorteUtf8Truncado() {
        val texto = "Texto UTF-8 con tildes áéíóúüñ ÁÉÍÓÚÜÑ, euro € y emoji 😀 fin."
        val completo = texto.toByteArray(Charsets.UTF_8)
        val primerByteMultibyte = completo.indexOfFirst { (it.toInt() and 0xFF) >= 0x80 }
        val finPrimerMultibyteCompleto = primerByteMultibyte + 1

        for (corte in 1..completo.size) {
            val res = detectar(completo.copyOf(corte), muestraTruncada = true)
            assertEquals("En corte=$corte, debe ser TEXTO", TipoArchivo.TEXTO, res.tipo)
            assertEquals("En corte=$corte, debe ser UTF8", Codificacion.UTF8, res.codificacion)

            val esSoloAscii = corte <= primerByteMultibyte
            val tieneMultibyteCompleto = corte > finPrimerMultibyteCompleto
            val confianzaEsperada = if (esSoloAscii || tieneMultibyteCompleto) Confianza.ALTA else Confianza.MEDIA
            assertEquals("Confianza incorrecta en corte=$corte", confianzaEsperada, res.confianza)
            assertEquals("soloAscii incorrecto en corte=$corte", esSoloAscii, res.soloAscii)
        }
    }

    @Test
    fun K05b_propiedadDeCorteUtf8NoTruncado() {
        val texto = "Texto UTF-8 con tildes áéíóúüñ ÁÉÍÓÚÜÑ, euro € y emoji 😀 fin."
        val completo = texto.toByteArray(Charsets.UTF_8)

        val limitesValidos = mutableSetOf<Int>()
        var idx = 0
        while (idx < completo.size) {
            val b0 = completo[idx].toInt() and 0xFF
            idx += when {
                b0 < 0x80 -> 1
                b0 in 0xC2..0xDF -> 2
                b0 in 0xE0..0xEF -> 3
                else -> 4
            }
            limitesValidos.add(idx)
        }

        for (corte in 1..completo.size) {
            val res = detectar(completo.copyOf(corte), muestraTruncada = false)
            assertEquals("En corte=$corte, debe ser TEXTO", TipoArchivo.TEXTO, res.tipo)
            if (corte in limitesValidos) {
                assertEquals("Corte=$corte en límite -> UTF8", Codificacion.UTF8, res.codificacion)
                assertEquals(Confianza.ALTA, res.confianza)
            } else {
                assertEquals("Corte=$corte a mitad -> WINDOWS_1252", Codificacion.WINDOWS_1252, res.codificacion)
                assertEquals(Confianza.MEDIA, res.confianza)
            }
        }
    }

    @Test
    fun K05_medicionTiempo64KiB() {
        val patron = "Línea de prueba con caracteres UTF-8: áéíóúüñ ÁÉÍÓÚÜÑ y símbolos €.\n".toByteArray(Charsets.UTF_8)
        val muestra64K = ByteArray(MAX_BYTES_DETECCION) { i -> patron[i % patron.size] }
        repeat(20) { detectar(muestra64K, muestraTruncada = true) }

        val iteraciones = 100
        val inicioNs = System.nanoTime()
        repeat(iteraciones) {
            assertEquals(Codificacion.UTF8, detectar(muestra64K, muestraTruncada = true).codificacion)
        }
        val promedioUs = ((System.nanoTime() - inicioNs) / iteraciones) / 1_000.0
        println(String.format(Locale.ROOT, "[K-05] Tiempo promedio 64 KiB (%d iter): %.2f us", iteraciones, promedioUs))
    }

    @Test
    fun K05_corpus_archivosExistentes() {
        val carpeta = ApoyoPruebas.directorioCorpus()
        assumeTrue("VISOR_CORPUS no está definida", carpeta != null)

        val archivosEsperados = mapOf(
            "vacio.txt" to ResultadoDeteccion(TipoArchivo.VACIO, null, false, Confianza.ALTA),
            "saltos_mixtos.txt" to ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, true, Confianza.ALTA),
            "una_linea_10mb.txt" to ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, true, Confianza.ALTA),
            "tildes_utf8.txt" to ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, false, Confianza.ALTA),
            "grande_utf8.txt" to ResultadoDeteccion(TipoArchivo.TEXTO, Codificacion.UTF8, true, Confianza.ALTA),
        )

        val usados = mutableListOf<String>()
        for ((nombre, esperado) in archivosEsperados) {
            val archivo = File(carpeta, nombre)
            if (!archivo.isFile) continue
            usados.add(nombre)
            val muestra = leerPrimerosBytes(archivo, MAX_BYTES_DETECCION)
            assertEquals("Falló $nombre", esperado, detectar(muestra, muestraTruncada = archivo.length() > muestra.size))
        }
        assertTrue(usados.isNotEmpty())
    }

    private fun leerPrimerosBytes(archivo: File, maxBytes: Int): ByteArray {
        FuenteArchivo(archivo).use { fuente ->
            val aLeer = minOf(fuente.tamano, maxBytes.toLong()).toInt()
            if (aLeer == 0) return ByteArray(0)
            val buf = ByteArray(aLeer)
            var total = 0
            while (total < aLeer) {
                val n = fuente.leer(total.toLong(), buf, aLeer - total)
                if (n <= 0) break
                total += n
            }
            return if (total == aLeer) buf else buf.copyOf(total)
        }
    }
}
