package io.github.cake.visordetexto.android

import android.content.ContentResolver
import android.net.Uri
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.detectarFormato
import io.github.cake.visordetexto.core.documento.esArchivoDeCodigo
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.LimitesExtraccion
import io.github.cake.visordetexto.core.zip.ResultadoExtraccion
import io.github.cake.visordetexto.core.zip.extraerEntrada
import io.github.cake.visordetexto.core.zip.nombreVisibleZip
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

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
 *  - La caché no pasa de [topeCacheBytes]: al excederse se borran los archivos más antiguos.
 *
 * @param cacheDir carpeta de caché de la app (`context.cacheDir`).
 */
class CacheZip(
    cacheDir: File,
    private val limites: LimitesExtraccion = LimitesExtraccion(),
    private val topeCacheBytes: Long = TOPE_CACHE,
) {
    private val carpeta = File(cacheDir, NOMBRE_CARPETA)

    /**
     * Extrae [entrada] del ZIP en [uriZip] a la caché. [nivelZip] es el nivel del ZIP que se está navegando:
     * 0 si se abrió desde el almacenamiento y 1 si a su vez salió de otro ZIP. Con nivel 1 o más no se extrae.
     */
    fun extraer(resolver: ContentResolver, uriZip: Uri, entrada: EntradaZip, nivelZip: Int = 0): ResultadoCache {
        if (nivelZip >= 1) return ResultadoCache.Error(MOTIVO_ANIDADO)
        if (entrada.carpeta) return ResultadoCache.Error("Una carpeta no se puede abrir como archivo.")
        val nombreVisible = nombreVisibleDe(entrada.nombre)
        if (!carpeta.isDirectory && !carpeta.mkdirs() && !carpeta.isDirectory) {
            return ResultadoCache.Error("No se pudo preparar la carpeta temporal.")
        }
        val destino = File(carpeta, UUID.randomUUID().toString() + extensionPermitida(nombreVisible))
        var correcto = false
        try {
            val flujo = resolver.openInputStream(uriZip)
                ?: return ResultadoCache.Error("No se pudo abrir el ZIP.")
            val resultado = flujo.use { entradaZip ->
                FileOutputStream(destino).use { salida -> extraerEntrada(entradaZip, entrada, salida, limites) }
            }
            if (resultado is ResultadoExtraccion.Error) return ResultadoCache.Error(resultado.motivo)
            val cabecera = leerCabecera(destino)
            val formato = detectarFormato(nombreVisible, null, cabecera)
            correcto = true
            podar(destino)
            return ResultadoCache.Exito(destino, nombreVisible, formato, nivelZip + 1)
        } catch (e: IOException) {
            return ResultadoCache.Error("No se pudo extraer el archivo: error de lectura o escritura.")
        } catch (e: SecurityException) {
            return ResultadoCache.Error("No se tiene permiso para leer el ZIP.")
        } finally {
            if (!correcto) destino.delete()
        }
    }

    /** Borra toda la carpeta `zip_abiertos`. Se llama al iniciar la app y al cerrar el ZIP. */
    fun limpiar() {
        carpeta.deleteRecursively()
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

    /** Borra los archivos más antiguos hasta que la caché quepa en el tope, sin tocar [conservar]. */
    private fun podar(conservar: File) {
        val archivos = carpeta.listFiles()?.filter { it.isFile } ?: return
        var total = archivos.sumOf { it.length() }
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

        private val EXTENSIONES_BASE = setOf(
            "txt", "md", "csv", "json", "xml", "html", "htm", "rtf", "docx", "odt", "xlsx", "ods", "pptx", "odp",
            "pdf", "zip",
        )

        /** Último componente del nombre, sin ruta y con los caracteres ocultos como `<U+XXXX>`; máximo 255 caracteres. */
        internal fun nombreVisibleDe(nombreEntrada: String): String {
            val ultimo = nombreEntrada.replace('\\', '/').trimEnd('/').substringAfterLast('/')
            val visible = nombreVisibleZip(ultimo.ifEmpty { "archivo" })
            return if (visible.length > 255) visible.substring(0, 255) else visible
        }

        /** ".ext" si la extensión de [nombre] está en la lista permitida (texto, Office, PDF, ZIP, código); si no, ".bin". */
        internal fun extensionPermitida(nombre: String): String {
            val punto = nombre.lastIndexOf('.')
            if (punto < 0 || punto == nombre.length - 1) return ".bin"
            val ext = nombre.substring(punto + 1).lowercase()
            if (!ext.all { it in 'a'..'z' || it in '0'..'9' }) return ".bin"
            val permitida = ext in EXTENSIONES_BASE || esArchivoDeCodigo("x.$ext", null)
            return if (permitida) ".$ext" else ".bin"
        }
    }
}
