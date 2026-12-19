package io.github.cake.visordetexto

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.CacheZip
import io.github.cake.visordetexto.android.ResultadoCache
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.LimitesExtraccion
import io.github.cake.visordetexto.core.zip.ResultadoIndice
import io.github.cake.visordetexto.core.zip.leerIndiceZip
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class K49CacheZipTest {

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var raiz: File
    private lateinit var carpetaCache: File

    @Before
    fun preparar() {
        raiz = File(contexto.cacheDir, "k49_prueba").also { it.deleteRecursively(); it.mkdirs() }
        carpetaCache = File(raiz, CacheZip.NOMBRE_CARPETA)
    }

    @After
    fun borrar() {
        raiz.deleteRecursively()
    }

    private fun zip(vararg entradas: Pair<String, ByteArray>): Uri {
        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { z ->
            for ((nombre, datos) in entradas) {
                z.putNextEntry(ZipEntry(nombre))
                z.write(datos)
                z.closeEntry()
            }
        }
        val archivo = File(raiz, "origen_${System.nanoTime()}.zip")
        archivo.writeBytes(salida.toByteArray())
        return Uri.fromFile(archivo)
    }

    private fun indice(uri: Uri): List<EntradaZip> =
        contexto.contentResolver.openInputStream(uri)!!.use {
            (leerIndiceZip(it) as ResultadoIndice.Exito).entradas
        }

    private fun cache(tope: Long = CacheZip.TOPE_CACHE, limites: LimitesExtraccion = LimitesExtraccion()) =
        CacheZip(raiz, limites, tope)

    @Test
    fun K49_android_nombreGeneradoYExtensionPermitida() {
        val uri = zip("secreto/Informe.PDF" to "%PDF-1.4".toByteArray(), "x/evil.exe" to byteArrayOf(1, 2))
        val c = cache()
        val rPdf = c.extraer(contexto.contentResolver, uri, indice(uri)[0])
        assertTrue("$rPdf", rPdf is ResultadoCache.Exito)
        val pdf = rPdf as ResultadoCache.Exito
        assertEquals(carpetaCache.canonicalFile, pdf.archivo.canonicalFile.parentFile)
        assertTrue(pdf.archivo.name.matches(Regex("[0-9a-f-]{36}\\.pdf")))
        assertEquals("Informe.PDF", pdf.nombreVisible)
        assertEquals(FormatoDocumento.PDF, pdf.formato)
        assertEquals(1, pdf.nivelAnidamiento)
        val exe = c.extraer(contexto.contentResolver, uri, indice(uri)[1]) as ResultadoCache.Exito
        assertTrue(exe.archivo.name.matches(Regex("[0-9a-f-]{36}\\.bin")))
        assertTrue(File(carpetaCache, pdf.archivo.name).readBytes().contentEquals("%PDF-1.4".toByteArray()))
        // Nada se escribe fuera de zip_abiertos.
        assertEquals(setOf(CacheZip.NOMBRE_CARPETA), raiz.listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet())
    }

    @Test
    fun K49_android_rutaPeligrosaNoDejaArchivosEnLaCache() {
        val uri = zip("../../fuera.txt" to "x".toByteArray())
        val r = cache().extraer(contexto.contentResolver, uri, indice(uri)[0])
        // Android rechaza ".." al leer la propia entrada: error claro, nada en la cache y nada fuera de ella.
        assertEquals(
            ResultadoCache.Error("La ruta del archivo no es segura; por reducción de riesgo no se abre."),
            r,
        )
        assertEquals(0, carpetaCache.listFiles()?.size ?: 0)
        assertFalse(File(raiz.parentFile, "fuera.txt").exists())
    }

    @Test
    fun K49_android_fileDentroDeLaCacheCuentaComoNivelUnoAunqueSeaNivelCero() {
        val uri = zip("a.txt" to "hola".toByteArray())
        val c = cache()
        val primero = c.extraer(contexto.contentResolver, uri, indice(uri)[0]) as ResultadoCache.Exito
        // Se extrae un ZIP anidado, y quien llama "olvida" pasar el nivel: se bloquea igual por su ubicacion.
        val interno = zip("b.txt" to "x".toByteArray())
        val copia = File(carpetaCache, "interno.zip")
        File(interno.path!!).copyTo(copia)
        val uriInterno = Uri.fromFile(copia)
        val entradas = indice(uriInterno)
        assertEquals(ResultadoCache.Error(CacheZip.MOTIVO_ANIDADO), c.extraer(contexto.contentResolver, uriInterno, entradas[0], 0))
        // Una ruta con ".." que resuelve dentro de la cache tambien se detecta (ruta canonica).
        val rodeo = Uri.fromFile(File(carpetaCache, "../${CacheZip.NOMBRE_CARPETA}/interno.zip"))
        assertEquals(ResultadoCache.Error(CacheZip.MOTIVO_ANIDADO), c.extraer(contexto.contentResolver, rodeo, entradas[0], 0))
        assertTrue(primero.archivo.exists())
    }

    @Test
    fun K49_android_extensionDeCodigoPermitida() {
        val uri = zip("src/main.py" to "print(1)".toByteArray())
        val r = cache().extraer(contexto.contentResolver, uri, indice(uri)[0]) as ResultadoCache.Exito
        assertTrue(r.archivo.name.endsWith(".py"))
    }

    @Test
    fun K49_android_fallaYBorraElParcial() {
        val uri = zip("grande.txt" to ByteArray(3 * 1024 * 1024))
        val c = cache(limites = LimitesExtraccion(maxBytesArchivo = 1024 * 1024))
        val r = c.extraer(contexto.contentResolver, uri, indice(uri)[0])
        assertTrue("$r", r is ResultadoCache.Error)
        assertTrue((r as ResultadoCache.Error).motivo.contains("supera 1 MiB"))
        assertEquals(0, carpetaCache.listFiles()?.size ?: 0)
    }

    @Test
    fun K49_android_topeDeCacheBorraLosMasAntiguos() {
        val uri = zip("a.bin" to ByteArray(300_000).also { java.util.Random(1).nextBytes(it) })
        val entrada = indice(uri)[0]
        val c = cache(tope = 700_000)
        val archivos = (1..3).map {
            val r = c.extraer(contexto.contentResolver, uri, entrada) as ResultadoCache.Exito
            r.archivo.setLastModified(1_000_000L * it)
            r.archivo
        }
        val cuarto = c.extraer(contexto.contentResolver, uri, entrada) as ResultadoCache.Exito
        assertFalse("el mas antiguo debe borrarse", archivos[0].exists())
        assertTrue(cuarto.archivo.exists())
        assertTrue(carpetaCache.listFiles()!!.sumOf { it.length() } <= 700_000)
    }

    @Test
    fun K49_android_limpiarBorraTodaLaCarpeta() {
        val uri = zip("a.txt" to "hola".toByteArray())
        val c = cache()
        c.extraer(contexto.contentResolver, uri, indice(uri)[0])
        assertTrue(carpetaCache.exists())
        c.limpiar()
        assertFalse(carpetaCache.exists())
    }

    @Test
    fun K49_android_nivelUnoBloqueaLaExtraccion() {
        val uri = zip("a.txt" to "hola".toByteArray())
        val c = cache()
        val r = c.extraer(contexto.contentResolver, uri, indice(uri)[0], nivelZip = 1)
        assertEquals(ResultadoCache.Error(CacheZip.MOTIVO_ANIDADO), r)
        assertEquals("Por reducción de riesgo solo se abre un nivel de ZIP dentro de otro.", CacheZip.MOTIVO_ANIDADO)
        assertFalse(carpetaCache.exists())
    }

    @Test
    fun K49_android_zipAnidadoSeExtraeConNivelUnoYSeNavegaSinExtraer() {
        val interno = ByteArrayOutputStream().also { b ->
            ZipOutputStream(b).use { z ->
                z.putNextEntry(ZipEntry("dentro.txt")); z.write("x".toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        val uri = zip("anidado.zip" to interno)
        val c = cache()
        val r = c.extraer(contexto.contentResolver, uri, indice(uri)[0]) as ResultadoCache.Exito
        assertEquals(FormatoDocumento.ZIP, r.formato)
        assertEquals(1, r.nivelAnidamiento)
        val uriInterno = Uri.fromFile(r.archivo)
        assertEquals(1, indice(uriInterno).size) // se puede listar
        val bloqueado = c.extraer(contexto.contentResolver, uriInterno, indice(uriInterno)[0], r.nivelAnidamiento)
        assertTrue(bloqueado is ResultadoCache.Error)
    }

    @Test
    fun K49_android_copiarAGuardaLosMismosBytes() {
        val datos = ByteArray(50_000) { (it % 200).toByte() }
        val uri = zip("a.bin" to datos)
        val c = cache()
        val r = c.extraer(contexto.contentResolver, uri, indice(uri)[0]) as ResultadoCache.Exito
        val salida = ByteArrayOutputStream()
        assertEquals(datos.size.toLong(), c.copiarA(r.archivo, salida))
        assertArrayEquals(datos, salida.toByteArray())
        // Un archivo fuera de la cache se rechaza.
        val ajeno = File(raiz, "ajeno.txt").also { it.writeText("x") }
        val rechazo = runCatching { c.copiarA(ajeno, ByteArrayOutputStream()) }
        assertTrue(rechazo.isFailure)
    }
}
