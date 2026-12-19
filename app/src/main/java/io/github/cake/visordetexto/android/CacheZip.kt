package io.github.cake.visordetexto.android

import android.content.ContentResolver
import android.net.Uri
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.detectarFormato
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.LimitesExtraccion
import io.github.cake.visordetexto.core.zip.ResultadoExtraccion
import io.github.cake.visordetexto.core.zip.extensionPermitidaZip
import io.github.cake.visordetexto.core.zip.extraerEntrada
import io.github.cake.visordetexto.core.zip.nombreVisibleDe
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Resultado de [CacheZip.extraer]. */
sealed interface ResultadoCache {
    /**
     * @property archivo copia en la caché, con nombre generado (nunca el del ZIP).
     * @property nombreVisible nombre del archivo dentro del ZIP, sin carpetas y con los caracteres ocultos como `<U+XXXX>`.
     * @property formato formato detectado por firma y extensión, o `null` si no se reconoce.
     * @property nivelAnidamiento nivel del archivo extraído: 1 si salió de un ZIP abierto desde el almacenamiento.
     * Si es un ZIP, se puede listar y navegar, pero sus entradas no se extraen.
     */
    data class Exito(
        val archivo: File,
        val nombreVisible: String,
        val formato: FormatoDocumento?,
        val nivelAnidamiento: Int,
    ) : ResultadoCache

    /** Fallo con [motivo] legible en español. */
    data class Error(val motivo: String) : ResultadoCache
}

/**
 * Caché temporal de archivos extraídos de un ZIP, en `cacheDir/zip_abiertos/`. Es reducción de riesgo:
 *
 *  - Los archivos se escriben con un nombre GENERADO (UUID más una extensión de una lista permitida, o ".bin").
 *    Nunca se usa el nombre ni la ruta interna del ZIP para crear archivos.
 *  - Solo se escribe en la caché de la app: nunca en el ZIP original ni en el almacenamiento compartido.
 *  - La caché no pasa de [topeCacheBytes]: se reserva espacio antes de extraer y, al excederse, se borran los
 *    archivos más antiguos.
 *  - Un solo candado cubre extraer, podar y limpiar, así que la poda nunca borra el parcial de otra extracción.
 *
 * Debe usarse una sola instancia por app, y extraer y limpiar se llaman fuera del hilo principal.
 *
 * @param cacheDir carpeta de caché de la app (`context.cacheDir`).
 */
class CacheZip(
    cacheDir: File,
    private val limites: LimitesExtraccion = LimitesExtraccion(),
    private val topeCacheBytes: Long = TOPE_CACHE,
) {
    private val carpeta = File(cacheDir, NOMBRE_CARPETA)
    private val candado = ReentrantLock()

    /**
     * Extrae [entrada] del ZIP en [uriZip] a la caché. [nivelZip] es el nivel del ZIP que se está navegando:
     * 0 si se abrió desde el almacenamiento y 1 si a su vez salió de otro ZIP. Con nivel 1 o más no se extrae.
     * Además, un `file://` dentro de la propia caché cuenta como nivel 1 aunque quien llama diga 0.
     */
    fun extraer(resolver: ContentResolver, uriZip: Uri, entrada: EntradaZip, nivelZip: Int = 0): ResultadoCache {
        if (nivelZip >= 1 || estaEnLaCache(uriZip)) return ResultadoCache.Error(MOTIVO_ANIDADO)
        if (entrada.carpeta) return ResultadoCache.Error("Una carpeta no se puede abrir como archivo.")
        val nombreVisible = nombreVisibleDe(entrada.nombre)
        return candado.withLock { extraerBloqueado(resolver, uriZip, entrada, nombreVisible, nivelZip) }
    }

    private fun extraerBloqueado(
        resolver: ContentResolver,
        uriZip: Uri,
        entrada: EntradaZip,
        nombreVisible: String,
        nivelZip: Int,
    ): ResultadoCache {
        if (!carpeta.isDirectory && !carpeta.mkdirs() && !carpeta.isDirectory) {
            return ResultadoCache.Error("No se pudo preparar la carpeta temporal.")
        }
        // Se reserva espacio: el tamaño declarado (acotado por el límite real) debe caber en el tope.
        podar(conservar = null, reservar = minOf(maxOf(entrada.sinComprimir, 0L), limites.maxBytesArchivo))
        val destino = File(carpeta, UUID.randomUUID().toString() + extensionPermitidaZip(nombreVisible))
        var correcto = false
        try {
            val flujo = resolver.openInputStream(uriZip)
                ?: return ResultadoCache.Error("No se pudo abrir el ZIP.")
            val resultado = flujo.use { entradaZip ->
                FileOutputStream(destino).use { salida -> extraerEntrada(entradaZip, entrada, salida, limites) }
            }
            if (resultado is ResultadoExtraccion.Error) return ResultadoCache.Error(resultado.motivo)
            val formato = detectarFormato(nombreVisible, null, leerCabecera(destino))
            correcto = true
            podar(conservar = destino, reservar = 0)
            return ResultadoCache.Exito(destino, nombreVisible, formato, nivelZip + 1)
        } catch (e: IOException) {
            return ResultadoCache.Error("No se pudo extraer el archivo: error de lectura o escritura.")
        } catch (e: RuntimeException) {
            val detalle = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            return ResultadoCache.Error("No se pudo abrir el ZIP: $detalle")
        } finally {
            if (!correcto) destino.delete()
        }
    }

    /** `true` si [uri] es un `file://` cuya ruta canónica está dentro de `zip_abiertos`. */
    private fun estaEnLaCache(uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val ruta = uri.path ?: return false
        return try {
            File(ruta).canonicalPath.startsWith(carpeta.canonicalPath + File.separator)
        } catch (e: IOException) {
            false
        }
    }

    /** Borra toda la carpeta `zip_abiertos`. Se llama al iniciar la app y al cerrar el ZIP. */
    fun limpiar() {
        candado.withLock { carpeta.deleteRecursively() }
    }

    /**
     * Copia [archivo] (de la caché) a [salida] para "Guardar copia" y devuelve los bytes copiados. [salida] debe
     * obtenerse con [abrirSalidaSegura]. No cierra [salida]: la cierra quien la abrió.
     */
    fun copiarA(archivo: File, salida: OutputStream): Long {
        require(archivo.canonicalFile.parentFile == carpeta.canonicalFile) { "El archivo no está en la caché del ZIP." }
        var copiados = 0L
        archivo.inputStream().use { entrada ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                salida.write(buffer, 0, n)
                copiados += n
            }
        }
        salida.flush()
        return copiados
    }

    /** Borra los archivos más antiguos hasta que (uso + [reservar]) quepa en el tope, sin tocar [conservar]. Requiere el candado. */
    private fun podar(conservar: File?, reservar: Long) {
        val archivos = carpeta.listFiles()?.filter { it.isFile } ?: return
        var total = archivos.sumOf { it.length() } + reservar
        if (total <= topeCacheBytes) return
        for (f in archivos.filter { it != conservar }.sortedBy { it.lastModified() }) {
            if (total <= topeCacheBytes) break
            val tam = f.length()
            if (f.delete()) total -= tam
        }
    }

    private fun leerCabecera(f: File): ByteArray =
        f.inputStream().use { entrada ->
            val b = ByteArray(16)
            var n = 0
            while (n < b.size) {
                val k = entrada.read(b, n, b.size - n)
                if (k < 0) break
                n += k
            }
            b.copyOf(n)
        }

    companion object {
        /** Nombre de la carpeta dentro de `cacheDir`. */
        const val NOMBRE_CARPETA = "zip_abiertos"

        /** Tope total de la caché: 100 MiB. */
        const val TOPE_CACHE = 100L * 1024 * 1024

        /** Motivo cuando se intenta extraer de un ZIP que ya salió de otro ZIP. */
        const val MOTIVO_ANIDADO = "Por reducción de riesgo solo se abre un nivel de ZIP dentro de otro."
    }
}
