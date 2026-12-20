package io.github.cake.visordetexto.android

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/*
 * K-56: huella con el framework de Android (sin androidx.biometric ni otras dependencias).
 * Solo existe desde Android 9 (API 28, android.hardware.biometrics.BiometricPrompt); en Android 7 y 8 la opción
 * no aparece y solo se usa el PIN. Desde Android 11 (API 30) se exige BIOMETRIC_STRONG.
 * La huella es un atajo: el PIN siempre funciona. La verificación la hace el sistema; esta app nunca ve la huella.
 */

/** Por qué la huella puede o no ofrecerse. */
enum class DisponibilidadHuella(val motivo: String?) {
    DISPONIBLE(null),

    /** Android 7 u 8: la opción ni se muestra. */
    NO_SOPORTADA(null),
    SIN_SENSOR("Este teléfono no tiene lector de huella."),
    SIN_HUELLA_REGISTRADA("No hay ninguna huella registrada en el teléfono. Regístrala en los ajustes de Android."),
    NO_DISPONIBLE_AHORA("El lector de huella no está disponible en este momento."),
}

object HuellaBiometrica {

    /** Primera versión de Android que ofrece la huella en esta app. */
    const val API_MINIMA = Build.VERSION_CODES.P

    fun soportada(api: Int = Build.VERSION.SDK_INT): Boolean = api >= API_MINIMA

    fun disponibilidad(contexto: Context): DisponibilidadHuella {
        val api = Build.VERSION.SDK_INT
        if (!soportada(api)) return DisponibilidadHuella.NO_SOPORTADA
        val paquetes = contexto.packageManager
        if (!paquetes.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) return DisponibilidadHuella.SIN_SENSOR
        return try {
            when {
                api >= Build.VERSION_CODES.R -> desdeCodigo(
                    contexto.getSystemService(BiometricManager::class.java)
                        ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG),
                )
                api >= Build.VERSION_CODES.Q -> {
                    @Suppress("DEPRECATION")
                    desdeCodigo(contexto.getSystemService(BiometricManager::class.java)?.canAuthenticate())
                }
                else -> disponibilidadApi28(contexto)
            }
        } catch (e: Exception) {
            DisponibilidadHuella.NO_DISPONIBLE_AHORA
        }
    }

    /**
     * Android 9 (API 28) no tiene BiometricManager. El único modo de saber si hay huellas registradas es el
     * FingerprintManager (ya obsoleto y ausente de las bibliotecas de compilación nuevas), así que se consulta por
     * reflexión. Si algo falla se informa "no disponible ahora": el PIN sigue funcionando.
     */
    private fun disponibilidadApi28(contexto: Context): DisponibilidadHuella {
        val gestor = contexto.getSystemService("fingerprint") ?: return DisponibilidadHuella.SIN_SENSOR
        val clase = gestor.javaClass
        val hayLector = clase.getMethod("isHardwareDetected").invoke(gestor) as? Boolean
        val hayHuellas = clase.getMethod("hasEnrolledFingerprints").invoke(gestor) as? Boolean
        return when {
            hayLector == null || hayHuellas == null -> DisponibilidadHuella.NO_DISPONIBLE_AHORA
            !hayLector -> DisponibilidadHuella.SIN_SENSOR
            !hayHuellas -> DisponibilidadHuella.SIN_HUELLA_REGISTRADA
            else -> DisponibilidadHuella.DISPONIBLE
        }
    }

    private fun desdeCodigo(codigo: Int?): DisponibilidadHuella = when (codigo) {
        BiometricManager.BIOMETRIC_SUCCESS -> DisponibilidadHuella.DISPONIBLE
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> DisponibilidadHuella.SIN_SENSOR
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> DisponibilidadHuella.SIN_HUELLA_REGISTRADA
        else -> DisponibilidadHuella.NO_DISPONIBLE_AHORA
    }

    /** Resultado de pedir la huella al sistema. */
    interface Escucha {
        fun alAcertar()

        /** Una huella no reconocida (el cuadro del sistema sigue abierto). */
        fun alFallar()

        /** El cuadro terminó sin acierto; [cancelado] es `true` si el usuario eligió usar el PIN. */
        fun alTerminarSinAcierto(cancelado: Boolean)
    }

    /**
     * Muestra el cuadro de huella del sistema. Devuelve la señal para cancelarlo, o `null` si no se pudo mostrar.
     * Solo se llama con [disponibilidad] == DISPONIBLE (API 28 o más).
     */
    fun autenticar(contexto: Context, titulo: String, textoPin: String, escucha: Escucha): CancellationSignal? {
        if (!soportada()) return null
        return try {
            val constructor = BiometricPrompt.Builder(contexto)
                .setTitle(titulo)
                .setNegativeButton(textoPin, contexto.mainExecutor) { _, _ -> escucha.alTerminarSinAcierto(true) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                constructor.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            }
            val senal = CancellationSignal()
            constructor.build().authenticate(
                senal,
                contexto.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = escucha.alAcertar()
                    override fun onAuthenticationFailed() = escucha.alFallar()
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        // El botón "Usar PIN" ya avisó por su propio oyente; aquí llegan cancelaciones y bloqueos del sensor.
                        val cancelado = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        escucha.alTerminarSinAcierto(cancelado)
                    }
                },
            )
            senal
        } catch (e: Exception) {
            null
        }
    }
}
