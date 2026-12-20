package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.ui.theme.Apariencia
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.aparienciaDe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.hypot

/** K-53: ícono y logo hechos con la ilustración del equipo (PNG), con un logo por apariencia. */
class K53ImagenesTest {

    private val res = File("src/main/res")
    private fun leer(ruta: String): BufferedImage {
        val f = File(res, ruta)
        assertTrue("Falta $ruta", f.isFile)
        return ImageIO.read(f)
    }

    private fun alfa(img: BufferedImage, x: Int, y: Int) = img.getRGB(x, y) ushr 24

    @Test
    fun K53_iconoAdaptativoUsaLasTresCapasPng() {
        for (n in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val xml = File(res, "mipmap-anydpi-v26/$n").readText(Charsets.UTF_8)
            assertTrue(xml.contains("@drawable/ic_launcher_background"))
            assertTrue(xml.contains("@drawable/ic_launcher_foreground"))
            assertTrue(xml.contains("@drawable/ic_launcher_monochrome"))
        }
        // Las capas son PNG; no quedan las versiones vectoriales de K-52 (dos recursos con el mismo nombre
        // no compilarían, pero se deja explícito).
        for (n in listOf("ic_launcher_background", "ic_launcher_foreground", "ic_launcher_monochrome")) {
            assertTrue(File(res, "drawable-nodpi/$n.png").isFile)
            assertTrue(!File(res, "drawable/$n.xml").exists())
        }
    }

    @Test
    fun K53_gafasDelIconoDentroDeLaZonaSegura() {
        // Android garantiza mostrar un círculo de 66 dp en la capa de 108 dp: radio 33/108 del lado.
        for (capa in listOf("drawable-nodpi/ic_launcher_foreground.png", "drawable-nodpi/ic_launcher_monochrome.png")) {
            val img = leer(capa)
            assertEquals(img.width, img.height)
            val c = img.width / 2.0
            val radio = img.width * 33.0 / 108.0
            var visibles = 0
            for (y in 0 until img.height) for (x in 0 until img.width) {
                if (alfa(img, x, y) > 16) {
                    visibles++
                    val d = hypot(x + 0.5 - c, y + 0.5 - c)
                    assertTrue("$capa: píxel ($x,$y) a $d px del centro (máx. $radio)", d <= radio)
                }
            }
            assertTrue("$capa está vacía", visibles > img.width * img.height / 50)
            // Fondo transparente real (no un patrón de cuadros dibujado).
            assertEquals(0, alfa(img, 0, 0))
        }
    }

    @Test
    fun K53_siluetaMonocromaEsBlanca() {
        val img = leer("drawable-nodpi/ic_launcher_monochrome.png")
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val argb = img.getRGB(x, y)
            if (argb ushr 24 > 200) {
                val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
                assertTrue("Píxel ($x,$y) no es blanco", r > 230 && g > 230 && b > 230)
            }
        }
    }

    @Test
    fun K53_fondoDelIconoOpacoYCuadrado() {
        val img = leer("drawable-nodpi/ic_launcher_background.png")
        assertEquals(img.width, img.height)
        for ((x, y) in listOf(0 to 0, img.width - 1 to 0, 0 to img.height - 1, img.width - 1 to img.height - 1)) {
            assertEquals("Esquina ($x,$y) transparente", 255, alfa(img, x, y))
        }
    }

    @Test
    fun K53_iconoParaAndroid7EnCadaDensidadSinPlantilla() {
        val lados = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        for ((d, lado) in lados) for (n in listOf("ic_launcher", "ic_launcher_round")) {
            val img = leer("mipmap-$d/$n.png")
            assertEquals("$d/$n", lado, img.width)
            assertEquals("$d/$n", lado, img.height)
            assertEquals("$d/$n: la esquina debe ser transparente (forma recortada)", 0, alfa(img, 0, 0))
            assertEquals("$d/$n: el centro debe ser opaco", 255, alfa(img, lado / 2, lado / 4))
        }
        val webp = res.walkTopDown().filter { it.name.startsWith("ic_launcher") && it.extension == "webp" }.toList()
        assertTrue("Quedan íconos de plantilla: $webp", webp.isEmpty())
        // Un mipmap-anydpi sin versión (o con una versión < 26) taparía los PNG en Android 7.
        val anydpi = res.listFiles().orEmpty().map { it.name }.filter { it.startsWith("mipmap-anydpi") }
        assertEquals(listOf("mipmap-anydpi-v26"), anydpi)
    }

    @Test
    fun K53_unLogoPorAparienciaYSistemaSigueAlTelefono() {
        assertEquals(Apariencia.CAFE, aparienciaDe(Tema.SISTEMA, sistemaOscuro = false))
        assertEquals(Apariencia.OSCURO, aparienciaDe(Tema.SISTEMA, sistemaOscuro = true))
        for (t in listOf(Tema.CAFE, Tema.CLARO, Tema.OSCURO, Tema.NEGRO)) {
            assertEquals(t.name, aparienciaDe(t, sistemaOscuro = true).name)
            assertEquals(t.name, aparienciaDe(t, sistemaOscuro = false).name)
        }
        val ids = Apariencia.values().map { logoDe(it) }
        assertEquals("Cada apariencia tiene su propio logo", ids.size, ids.toSet().size)
        assertEquals(R.drawable.logo_gafas_negro, logoDe(Apariencia.NEGRO))
        for (a in Apariencia.values()) {
            val img = leer("drawable-nodpi/logo_gafas_${a.name.lowercase()}.png")
            assertEquals(512, img.width)
            assertTrue("Proporción inesperada", img.height in 200..260)
            assertEquals("Fondo del logo transparente", 0, alfa(img, 0, 0))
        }
    }

    @Test
    fun K53_fuentesYGeneradorEnElRepo() {
        val arte = File("../arte")
        assertTrue(File(arte, "generar_iconos.ps1").isFile)
        for (n in listOf("gafas_crema", "silueta", "fondo_cafe", "logo_cafe", "logo_claro", "logo_oscuro", "logo_negro")) {
            assertTrue("Falta la fuente $n", File(arte, "fuentes/$n.png").isFile)
        }
    }
}
