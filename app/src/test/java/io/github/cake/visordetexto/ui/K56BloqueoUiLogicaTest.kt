package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.android.DisponibilidadHuella
import io.github.cake.visordetexto.android.HuellaBiometrica
import io.github.cake.visordetexto.core.bloqueo.MetodoAcceso
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

/** K-56: textos, formato, manifest, respaldo y dependencias del bloqueo local (sin Android en ejecución). */
class K56BloqueoUiLogicaTest {

    private val garantia = Regex("""\bsegur[oa]s?\b""", RegexOption.IGNORE_CASE)

    private fun leer(ruta: String) = File(ruta).readText(Charsets.UTF_8)

    // ---------------- formato ----------------

    @Test
    fun K56_formato_esperaComoMinutosYSegundosRedondeadaHaciaArriba() {
        assertEquals("0:30", formatearEspera(30_000L))
        assertEquals("0:01", formatearEspera(1L))
        assertEquals("0:29", formatearEspera(28_001L))
        assertEquals("1:00", formatearEspera(60_000L))
        assertEquals("15:00", formatearEspera(900_000L))
        assertEquals("0:00", formatearEspera(0L))
        assertEquals("0:00", formatearEspera(-5L))
    }

    @Test
    fun K56_formato_mensajesDeEsperaEIntentos() {
        assertEquals("Demasiados intentos. Vuelve a intentarlo en 0:30.", textoEsperaPin(30_000L))
        assertEquals("PIN incorrecto. Te quedan 4 intentos antes de una espera.", textoPinIncorrecto(4))
        assertEquals("PIN incorrecto. Te queda 1 intento antes de una espera.", textoPinIncorrecto(1))
        assertEquals("PIN incorrecto.", textoPinIncorrecto(0))
    }

    @Test
    fun K56_formato_descripcionDeDigitosNuncaRevelaCuales() {
        assertEquals("Ningún dígito escrito", descripcionDigitos(0))
        assertEquals("1 dígito escrito", descripcionDigitos(1))
        assertEquals("6 dígitos escritos", descripcionDigitos(6))
    }

    @Test
    fun K56_formato_lineaDeRegistroConFechaMetodoYResultado() {
        val utc = TimeZone.getTimeZone("UTC")
        // 2026-12-20 10:15:30 UTC
        val ms = 1_797_761_730_000L
        assertEquals("20/12/2026 10:15:30", textoFechaRegistro(ms, utc))
        assertEquals("20/12/2026 10:15:30 · PIN · Correcto", textoRegistro(RegistroAcceso(ms, MetodoAcceso.PIN, true), utc))
        assertEquals("20/12/2026 10:15:30 · Huella · Fallido", textoRegistro(RegistroAcceso(ms, MetodoAcceso.HUELLA, false), utc))
    }

    @Test
    fun K56_teclado_tieneLosDiezDigitosUnaSolaVezMasBorrarYEntrar() {
        val teclas = FILAS_TECLADO_PIN.flatten()
        assertEquals(12, teclas.size)
        assertEquals(('0'..'9').map { it.toString() }.toSet(), teclas.filter { it.length == 1 }.toSet())
        assertTrue("BORRAR" in teclas && "ENTRAR" in teclas)
        assertTrue(FILAS_TECLADO_PIN.all { it.size == 3 })
    }

    @Test
    fun K56_teclado_agregarDigitoRespetaElMaximoYIgnoraLoQueNoEsDigito() {
        assertEquals("12", agregarDigito("1", '2', 8))
        assertEquals("12345678", agregarDigito("12345678", '9', 8))
        assertEquals("1", agregarDigito("1", 'a', 8))
        assertEquals("", borrarUltimo(""))
        assertEquals("12", borrarUltimo("123"))
    }

    // ---------------- textos honestos (A10) ----------------

    @Test
    fun K56_textos_olvidePinExplicaQueNoHayRecuperacion() {
        assertEquals(
            "¿Olvidaste el PIN? No hay forma de recuperarlo sin Internet. Puedes borrar los datos de la app desde los " +
                "ajustes de Android: se pierden los ajustes y la lista de recientes, pero tus archivos no se tocan.",
            TEXTO_OLVIDE_PIN,
        )
    }

    @Test
    fun K56_textos_limitesHonestosDelBloqueo() {
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("reducción de riesgo"))
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("No cifra tus archivos"))
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("root"))
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("depuración USB"))
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("hash con sal"))
        assertTrue(TEXTO_LIMITES_BLOQUEO.contains("nada sale del dispositivo"))
        for (t in listOf(TEXTO_LIMITES_BLOQUEO, TEXTO_SECCION_BLOQUEO, TEXTO_OLVIDE_PIN, TITULO_SECCION_BLOQUEO)) {
            assertFalse(t, garantia.containsMatchIn(t))
            assertFalse(t, t.contains('!') || t.contains('¡'))
        }
    }

    @Test
    fun K56_textos_privacidadMencionaElUnicoPermisoYElBloqueo() {
        val p = TextosAyuda.PRIVACIDAD
        assertTrue(p.completo.contains("USE_BIOMETRIC"))
        assertTrue(p.completo.contains("apagado por defecto"))
        assertTrue(p.completo.contains("hash con sal"))
        assertTrue(p.completo.contains("nada sale del dispositivo"))
        assertTrue(p.completo.contains("permiso de Internet"))
        assertTrue(p.limites.any { it.contains("no cifra tus archivos") })
        assertTrue(p.limites.any { it.contains("root") && it.contains("depuración USB") })
        // Siguen valiendo las reglas de largo de K-52.
        assertTrue(p.limites.size <= 4)
        assertTrue(p.limites.all { it.length <= 140 && it.endsWith(".") })
        assertTrue(p.limites.none { garantia.containsMatchIn(it) })
        val oraciones = p.detalle.split(Regex("""(?<=[.?])\s+""")).filter { it.isNotBlank() }.size
        assertTrue("oraciones=$oraciones", oraciones in 3..8)
    }

    // ---------------- A8: manifest y respaldo ----------------

    @Test
    fun K56_manifest_unicoPermisoNuevoEsUseBiometric() {
        val xml = leer("src/main/AndroidManifest.xml")
        val permisos = Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()
        assertEquals(listOf("android.permission.USE_BIOMETRIC"), permisos)
        assertFalse(xml.contains("android.permission.INTERNET"))
        assertFalse(xml.contains("EXTERNAL_STORAGE"))
        assertFalse(xml.contains("USE_FINGERPRINT"))
        // La huella es opcional: no filtra la instalación en teléfonos sin lector.
        assertTrue(Regex("""<uses-feature\s+android:name="android.hardware.fingerprint"\s+android:required="false"""").containsMatchIn(xml))
    }

    @Test
    fun K56_manifest_copiasDeSeguridadNoLlevanLaBaseDelBloqueo() {
        val xml = leer("src/main/AndroidManifest.xml")
        assertTrue(xml.contains("android:allowBackup=\"false\""))
        for (ruta in listOf("src/main/res/xml/backup_rules.xml", "src/main/res/xml/data_extraction_rules.xml")) {
            val t = leer(ruta)
            assertTrue("$ruta sin bloqueo.db", t.contains("""<exclude domain="database" path="bloqueo.db" />"""))
            assertTrue("$ruta sin la marca", t.contains("""<exclude domain="sharedpref" path="bloqueo_estado.xml" />"""))
        }
        // En las reglas de Android 12 la exclusión está en la nube y en la transferencia entre teléfonos.
        assertEquals(2, Regex("""path="bloqueo.db"""").findAll(leer("src/main/res/xml/data_extraction_rules.xml")).count())
    }

    @Test
    fun K56_dependencias_gradleYCatalogoSinBibliotecasNuevas() {
        val gradle = leer("build.gradle.kts")
        val catalogo = leer("../gradle/libs.versions.toml")
        for (prohibida in listOf("biometric", "room", "sqlcipher", "security-crypto", "lifecycle-process", "datastore")) {
            assertFalse("build.gradle.kts menciona $prohibida", gradle.contains(prohibida, ignoreCase = true))
            assertFalse("libs.versions.toml menciona $prohibida", catalogo.contains(prohibida, ignoreCase = true))
        }
    }

    // ---------------- A3 / A7 / A9: revisión del código ----------------

    @Test
    fun K56_sqlite_consultasParametrizadasYSinPinEnClaro() {
        val fuente = leer("src/main/java/io/github/cake/visordetexto/android/BaseBloqueo.kt")
        assertTrue(fuente.contains("SQLiteOpenHelper"))
        assertTrue(fuente.contains("\"bloqueo.db\""))
        assertTrue(fuente.contains("const val VERSION = 1"))
        assertTrue(fuente.contains("configuracion_bloqueo") && fuente.contains("registro_accesos"))
        assertFalse("rawQuery concatena valores", fuente.contains("rawQuery("))
        // Los únicos SQL con valores usan "?" (DELETE ... LIMIT ?) y los demás van con selectionArgs/ContentValues.
        assertTrue(fuente.contains("LIMIT ?"))
        assertTrue(fuente.contains("\"id = ?\""))
        // Ninguna función de la base recibe un PIN: solo el hash ya derivado.
        assertFalse(Regex("""fun \w+\([^)]*\bpin\s*:""", RegexOption.IGNORE_CASE).containsMatchIn(fuente))
        assertFalse(fuente.contains("Log."))
        assertTrue(fuente.contains("exigirHiloSecundario()"))
    }

    @Test
    fun K56_codigo_ningunLogRegistraElPin() {
        for (nombre in listOf("BloqueoViewModel.kt", "android/BaseBloqueo.kt", "android/HuellaBiometrica.kt", "ui/PantallaBloqueo.kt", "ui/SeccionBloqueo.kt")) {
            val t = leer("src/main/java/io/github/cake/visordetexto/$nombre")
            assertFalse("$nombre usa Log", Regex("""\bLog\.[a-z]\(""").containsMatchIn(t))
            assertFalse("$nombre imprime", t.contains("println(") || t.contains("printStackTrace"))
        }
    }

    @Test
    fun K56_huella_soloDesdeApi28() {
        assertEquals(28, HuellaBiometrica.API_MINIMA)
        assertFalse(HuellaBiometrica.soportada(24))
        assertFalse(HuellaBiometrica.soportada(27))
        assertTrue(HuellaBiometrica.soportada(28))
        assertTrue(HuellaBiometrica.soportada(34))
    }

    @Test
    fun K56_huella_motivosEnEspanolParaLasOpcionesDeshabilitadas() {
        assertNotNull(DisponibilidadHuella.SIN_HUELLA_REGISTRADA.motivo)
        assertTrue(DisponibilidadHuella.SIN_HUELLA_REGISTRADA.motivo!!.contains("No hay ninguna huella registrada"))
        assertNotNull(DisponibilidadHuella.SIN_SENSOR.motivo)
        assertEquals(null, DisponibilidadHuella.DISPONIBLE.motivo)
        // En Android 7 y 8 la opción no se muestra: sin motivo, porque ni aparece.
        assertEquals(null, DisponibilidadHuella.NO_SOPORTADA.motivo)
    }

    @Test
    fun K56_huella_usaElFrameworkYBiometricStrongDesdeAndroid11() {
        val t = leer("src/main/java/io/github/cake/visordetexto/android/HuellaBiometrica.kt")
        assertTrue(t.contains("import android.hardware.biometrics.BiometricPrompt"))
        assertFalse(Regex("""^\s*import\s+androidx\.biometric""", RegexOption.MULTILINE).containsMatchIn(t))
        assertTrue(t.contains("BIOMETRIC_STRONG"))
        assertTrue(t.contains("Build.VERSION_CODES.R"))
    }

    @Test
    fun K56_revision_alBloquearSePausaElNarradorYLasBarrasDelSistemaVuelven() {
        val t = leer("src/main/java/io/github/cake/visordetexto/MainActivity.kt")
        assertTrue(t.contains("LaunchedEffect(bloqueada) { if (bloqueada) narradorVm.pausar() }"))
        // Modo inmersivo: al salir el contenido de la composición (bloqueo) se muestran las barras del sistema.
        assertTrue(t.contains("onDispose { if (inmersivo) control?.show(WindowInsetsCompat.Type.systemBars()) }"))
        assertTrue(t.contains("alAjustes = { mostrarAjustes = true },"))
    }

    @Test
    fun K56_revision_inicioOfreceAjustesSoloSiSeLePasaLaAccion() {
        val t = leer("src/main/java/io/github/cake/visordetexto/ui/PantallaInicio.kt")
        assertTrue(t.contains("alAjustes: (() -> Unit)? = null"))
        assertTrue(t.contains("if (alAjustes != null)"))
        assertTrue(t.contains("\"boton_ajustes_inicio\""))
    }

    @Test
    fun K56_revision_desactivarBorraElArchivoYElArranqueMiraSiExiste() {
        val t = leer("src/main/java/io/github/cake/visordetexto/BloqueoViewModel.kt")
        assertTrue(t.contains("deleteDatabase(BaseBloqueo.NOMBRE_ARCHIVO)"))
        assertTrue(t.contains("getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO).exists()"))
    }

    @Test
    fun K56_revision_notaSobreArchivoPerdidoSiAndroidCierraLaApp() {
        assertTrue(TEXTO_NOTA_ABRIR_CON.contains("se pierde"))
        assertTrue(TEXTO_NOTA_ABRIR_CON.contains("Abrir con"))
        assertFalse(garantia.containsMatchIn(TEXTO_NOTA_ABRIR_CON))
        assertTrue(leer("src/main/java/io/github/cake/visordetexto/core/bloqueo/GuardiaSesion.kt").contains("se pierde"))
    }

    @Test
    fun K56_pantallaSegura_soloConBloqueoActivado() {
        val t = leer("src/main/java/io/github/cake/visordetexto/MainActivity.kt")
        val funcion = t.substringAfter("private fun aplicarPantallaSegura").substringBefore("/** K-56: tras desbloquear")
        assertTrue(funcion.contains("if (activa) {") && funcion.contains("window.addFlags(") && funcion.contains("window.clearFlags("))
        assertTrue(t.contains("aplicarPantallaSegura(bloqueoVm.activado.value)"))
        assertTrue(t.contains("SideEffect { aplicarPantallaSegura(bloqueoActivado) }"))
        assertTrue(t.contains("window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)"))
        // Ninguna otra parte de la app activa FLAG_SECURE.
        val otros = File("src/main/java").walkTopDown().filter { it.extension == "kt" && it.name != "MainActivity.kt" }
            .filter { it.readText(Charsets.UTF_8).contains("FLAG_SECURE") }.toList()
        assertTrue(otros.map { it.name }.toString(), otros.isEmpty())
    }
}
