package io.github.cake.visordetexto.android

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.util.concurrent.CancellationException

/**
 * Metadatos que el proveedor de la URI declara sobre un archivo (K-15). Solo lectura.
 *
 * @property nombre `OpenableColumns.DISPLAY_NAME`; null si el proveedor no lo informa.
 * @property tamanoProveedor `OpenableColumns.SIZE`; null si no se informa. Es lo que dice el
 *   proveedor, no lo que mide el descriptor: el tamaño exacto del archivo abierto por
 *   [FuenteDescriptor] sale de `FuenteDescriptor.tamano` y no de aquí (no se abre otro descriptor).
 * @property mime `ContentResolver.getType`; null si no se informa.
 */
class MetadatosArchivo(
    val nombre: String?,
    val tamanoProveedor: Long?,
    val mime: String?,
) {
    companion object {
        /**
         * Consulta nombre, tamaño y MIME de [uri] sin abrir el archivo ni escribir nada: una
         * `query` de columnas abribles y `getType`. Bloquea (comunicación con el proveedor):
         * llamar fuera del hilo principal. Cualquier fallo del proveedor (permiso, columna
         * ausente, URI sin cursor) se traduce en null para ese dato. Solo una CancellationException
         * (si el hilo se interrumpe por cancelación) se propaga: no se oculta.
         */
        fun consultar(resolver: ContentResolver, uri: Uri): MetadatosArchivo {
            var nombre: String? = null
            var tamano: Long? = null
            try {
                val columnas = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
                resolver.query(uri, columnas, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val iNombre = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (iNombre >= 0 && !cursor.isNull(iNombre)) {
                            nombre = cursor.getString(iNombre)?.takeIf { it.isNotBlank() }
                        }
                        val iTamano = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (iTamano >= 0 && !cursor.isNull(iTamano)) {
                            tamano = cursor.getLong(iTamano).takeIf { it >= 0L }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // El dato queda en null: el panel mostrará "desconocido".
            }
            val mime: String? = try {
                resolver.getType(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            return MetadatosArchivo(nombre = nombre, tamanoProveedor = tamano, mime = mime)
        }
    }
}