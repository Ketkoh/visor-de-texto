package io.github.cake.visordetexto.android

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Looper
import android.os.SystemClock
import io.github.cake.visordetexto.core.bloqueo.AlmacenBloqueo
import io.github.cake.visordetexto.core.bloqueo.ConfiguracionBloqueo
import io.github.cake.visordetexto.core.bloqueo.HashPin
import io.github.cake.visordetexto.core.bloqueo.MetodoAcceso
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import io.github.cake.visordetexto.core.bloqueo.RelojBloqueo

/*
 * K-56: base SQLite del sistema (android.database.sqlite, sin Room ni dependencias) con los datos del
 * bloqueo local. El archivo "bloqueo.db" vive en el almacenamiento interno de la app (nadie más lo lee sin
 * root) y NO se respalda (ver data_extraction_rules.xml y backup_rules.xml; además allowBackup es false).
 *
 * Reglas:
 *  - Todas las consultas llevan parámetros (?) o ContentValues; nunca se concatenan valores.
 *  - El PIN en claro nunca llega aquí: solo el hash PBKDF2, su sal, el algoritmo y las iteraciones.
 *  - Todo acceso exige un hilo que no sea el principal (falla de inmediato si no).
 *  - No se cifra la base (fuera de alcance): protege contra miradas casuales, no contra root.
 */

/** Reloj real del teléfono para el bloqueo: monotónico con elapsedRealtime y hora de pared para el registro. */
object RelojSistema : RelojBloqueo {
    override fun monotonicoMs(): Long = SystemClock.elapsedRealtime()
    override fun fechaMs(): Long = System.currentTimeMillis()
}

class BaseBloqueo(
    contexto: Context,
    nombre: String = NOMBRE_ARCHIVO,
) : SQLiteOpenHelper(contexto.applicationContext, nombre, null, VERSION), AlmacenBloqueo {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLA_CONFIGURACION (" +
                "id INTEGER PRIMARY KEY CHECK (id = 1), " +
                "activado INTEGER NOT NULL, " +
                "hash BLOB, " +
                "sal BLOB, " +
                "algoritmo TEXT, " +
                "iteraciones INTEGER, " +
                "huella_activada INTEGER NOT NULL DEFAULT 0, " +
                "fallos INTEGER NOT NULL DEFAULT 0, " +
                "ultimo_fallo INTEGER NOT NULL DEFAULT 0, " +
                "creado INTEGER NOT NULL, " +
                "actualizado INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE $TABLA_REGISTRO (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "fecha INTEGER NOT NULL, " +
                "metodo TEXT NOT NULL, " +
                "exito INTEGER NOT NULL)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, versionAnterior: Int, versionNueva: Int) {
        // Versión 1: todavía no hay migraciones. Las futuras irán aquí, versión por versión.
    }

    override fun leerConfiguracion(): ConfiguracionBloqueo? {
        exigirHiloSecundario()
        readableDatabase.query(
            TABLA_CONFIGURACION,
            arrayOf("activado", "hash", "sal", "algoritmo", "iteraciones", "huella_activada", "fallos", "ultimo_fallo", "creado", "actualizado"),
            "id = ?",
            arrayOf(ID_UNICO.toString()),
            null,
            null,
            null,
        ).use { c ->
            if (!c.moveToFirst()) return null
            val hash = if (c.isNull(1) || c.isNull(2) || c.isNull(3) || c.isNull(4)) {
                null
            } else {
                HashPin(c.getBlob(1), c.getBlob(2), c.getString(3), c.getInt(4))
            }
            return ConfiguracionBloqueo(
                activado = c.getInt(0) != 0,
                hash = hash,
                huellaActivada = c.getInt(5) != 0,
                fallos = c.getInt(6),
                ultimoFallo = c.getLong(7),
                creado = c.getLong(8),
                actualizado = c.getLong(9),
            )
        }
    }

    override fun guardarConfiguracion(configuracion: ConfiguracionBloqueo) {
        exigirHiloSecundario()
        val valores = ContentValues().apply {
            put("id", ID_UNICO)
            put("activado", if (configuracion.activado) 1 else 0)
            val h = configuracion.hash
            if (h != null) {
                put("hash", h.hash)
                put("sal", h.sal)
                put("algoritmo", h.algoritmo)
                put("iteraciones", h.iteraciones)
            } else {
                putNull("hash")
                putNull("sal")
                putNull("algoritmo")
                putNull("iteraciones")
            }
            put("huella_activada", if (configuracion.huellaActivada) 1 else 0)
            put("fallos", configuracion.fallos)
            put("ultimo_fallo", configuracion.ultimoFallo)
            put("creado", configuracion.creado)
            put("actualizado", configuracion.actualizado)
        }
        writableDatabase.insertWithOnConflict(TABLA_CONFIGURACION, null, valores, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun guardarIntentos(fallos: Int, ultimoFallo: Long, actualizado: Long) {
        exigirHiloSecundario()
        val valores = ContentValues().apply {
            put("fallos", fallos)
            put("ultimo_fallo", ultimoFallo)
            put("actualizado", actualizado)
        }
        writableDatabase.update(TABLA_CONFIGURACION, valores, "id = ?", arrayOf(ID_UNICO.toString()))
    }

    override fun guardarHuella(activada: Boolean, actualizado: Long) {
        exigirHiloSecundario()
        val valores = ContentValues().apply {
            put("huella_activada", if (activada) 1 else 0)
            put("actualizado", actualizado)
        }
        writableDatabase.update(TABLA_CONFIGURACION, valores, "id = ?", arrayOf(ID_UNICO.toString()))
    }

    override fun agregarRegistro(registro: RegistroAcceso) {
        exigirHiloSecundario()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val valores = ContentValues().apply {
                put("fecha", registro.fecha)
                put("metodo", registro.metodo.name)
                put("exito", if (registro.exito) 1 else 0)
            }
            db.insert(TABLA_REGISTRO, null, valores)
            // Tope: se conservan solo las TOPE_REGISTROS filas más recientes (id crece con cada inserción).
            db.execSQL(
                "DELETE FROM $TABLA_REGISTRO WHERE id NOT IN (SELECT id FROM $TABLA_REGISTRO ORDER BY id DESC LIMIT ?)",
                arrayOf<Any>(AlmacenBloqueo.TOPE_REGISTROS),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun listarRegistros(): List<RegistroAcceso> {
        exigirHiloSecundario()
        val lista = ArrayList<RegistroAcceso>()
        readableDatabase.query(
            TABLA_REGISTRO,
            arrayOf("fecha", "metodo", "exito"),
            null,
            null,
            null,
            null,
            "id DESC",
            AlmacenBloqueo.TOPE_REGISTROS.toString(),
        ).use { c ->
            while (c.moveToNext()) {
                val metodo = runCatching { MetodoAcceso.valueOf(c.getString(1)) }.getOrNull() ?: continue
                lista.add(RegistroAcceso(c.getLong(0), metodo, c.getInt(2) != 0))
            }
        }
        return lista
    }

    override fun borrarRegistros() {
        exigirHiloSecundario()
        writableDatabase.delete(TABLA_REGISTRO, null, null)
    }

    override fun borrarTodo() {
        exigirHiloSecundario()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLA_CONFIGURACION, null, null)
            db.delete(TABLA_REGISTRO, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // Compacta el archivo para que los bytes borrados no queden en páginas libres.
        db.execSQL("VACUUM")
    }

    private fun exigirHiloSecundario() {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "La base del bloqueo no se puede usar en el hilo principal."
        }
    }

    companion object {
        const val NOMBRE_ARCHIVO = "bloqueo.db"
        const val VERSION = 1
        const val TABLA_CONFIGURACION = "configuracion_bloqueo"
        const val TABLA_REGISTRO = "registro_accesos"
        private const val ID_UNICO = 1
    }
}
