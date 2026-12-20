package io.github.cake.visordetexto.core.bloqueo

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/*
 * K-56: derivación y verificación del PIN. Solo javax.crypto y java.security (sin Android).
 * El PIN en claro nunca se guarda: se guarda el resultado de PBKDF2 con una sal aleatoria de 16 bytes,
 * junto con el algoritmo y las iteraciones usados, para poder cambiarlos en el futuro sin invalidar los
 * PIN ya creados (cada hash se verifica con SUS propios parámetros).
 *
 * Límite conocido: un PIN de 4 a 8 dígitos tiene pocas combinaciones; si alguien copia la base de datos
 * (teléfono con root o depuración USB) puede probarlas todas sin conexión. Las iteraciones solo lo encarecen.
 * Por eso el bloqueo es reducción de riesgo y no cifra los archivos.
 */

/** Resultado de derivar un PIN. [hash] y [sal] son bytes crudos; [algoritmo] e [iteraciones] se guardan con ellos. */
class HashPin(
    val hash: ByteArray,
    val sal: ByteArray,
    val algoritmo: String,
    val iteraciones: Int,
) {
    override fun equals(other: Any?): Boolean =
        other is HashPin && hash.contentEquals(other.hash) && sal.contentEquals(other.sal) &&
            algoritmo == other.algoritmo && iteraciones == other.iteraciones

    override fun hashCode(): Int =
        ((hash.contentHashCode() * 31 + sal.contentHashCode()) * 31 + algoritmo.hashCode()) * 31 + iteraciones

    // Nunca se imprime el contenido del hash.
    override fun toString(): String = "HashPin($algoritmo, $iteraciones iteraciones)"
}

object DerivadorPin {
    /** PBKDF2 con HMAC-SHA1: disponible desde Android 7.0 (API 24), la versión mínima de la app. */
    const val ALGORITMO = "PBKDF2WithHmacSHA1"
    const val ITERACIONES = 120_000
    const val BYTES_SAL = 16
    const val BYTES_CLAVE = 32

    /** Crea el hash de [pin] con una sal nueva. [iteraciones] se puede reducir en las pruebas. */
    fun crear(
        pin: String,
        iteraciones: Int = ITERACIONES,
        azar: SecureRandom = SecureRandom(),
    ): HashPin {
        require(iteraciones > 0) { "Las iteraciones deben ser positivas." }
        val sal = ByteArray(BYTES_SAL).also { azar.nextBytes(it) }
        return HashPin(derivar(pin, sal, ALGORITMO, iteraciones, BYTES_CLAVE), sal, ALGORITMO, iteraciones)
    }

    /**
     * `true` si [pin] produce el [guardado]. Usa el algoritmo y las iteraciones del propio hash guardado y
     * compara en tiempo constante ([MessageDigest.isEqual]). Un hash ilegible o con un algoritmo que este
     * teléfono no ofrece nunca se considera coincidente.
     */
    fun verificar(pin: String, guardado: HashPin): Boolean =
        try {
            val calculado = derivar(pin, guardado.sal, guardado.algoritmo, guardado.iteraciones, guardado.hash.size)
            MessageDigest.isEqual(calculado, guardado.hash)
        } catch (e: Exception) {
            false
        }

    private fun derivar(pin: String, sal: ByteArray, algoritmo: String, iteraciones: Int, bytes: Int): ByteArray {
        val especificacion = PBEKeySpec(pin.toCharArray(), sal, iteraciones, bytes * 8)
        try {
            return SecretKeyFactory.getInstance(algoritmo).generateSecret(especificacion).encoded
        } finally {
            especificacion.clearPassword()
        }
    }
}
