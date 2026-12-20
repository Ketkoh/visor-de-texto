package io.github.cake.visordetexto

import android.graphics.Bitmap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.documento.DatosImagen
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.TipoImagen
import io.github.cake.visordetexto.ui.VistaBloques
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import java.io.ByteArrayOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-54: la vista decodifica y muestra imágenes incrustadas, y vuelve al marcador si no se puede decodificar. */
@RunWith(AndroidJUnit4::class)
class K54ImagenDocxInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    private fun pngValido(): DatosImagen {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFFF0000.toInt())
        val s = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, s)
        return DatosImagen(s.toByteArray(), TipoImagen.PNG, 8, 8)
    }

    private fun mostrar(img: Imagen) {
        val doc = Documento(Metadatos(FormatoDocumento.DOCX), listOf(img), emptyList())
        regla.setContent { VisorDeTextoTheme { VistaBloques(doc, AjustesLectura()) } }
    }

    private fun esperarImagen() {
        regla.waitUntil(5_000) { regla.onAllNodesWithTag("imagen_docx").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun K54_vistaBloques_imagenValida_seMuestraConTagYDescripcion() {
        mostrar(Imagen("un cuadro rojo", pngValido()))
        esperarImagen()
        regla.onNodeWithTag("imagen_docx").assertContentDescriptionEquals("un cuadro rojo")
    }

    @Test
    fun K54_vistaBloques_imagenSinTextoAlternativo_usaDescripcionPorDefecto() {
        mostrar(Imagen(null, pngValido()))
        esperarImagen()
        regla.onNodeWithTag("imagen_docx").assertContentDescriptionEquals("Imagen sin descripción")
    }

    @Test
    fun K54_vistaBloques_bytesQueNoSeDecodifican_muestraElMarcadorDeTexto() {
        val roto = DatosImagen(ByteArray(64) { 3 }, TipoImagen.PNG, 8, 8)
        mostrar(Imagen("rota", roto))
        regla.waitUntil(5_000) { regla.onAllNodesWithText("[Imagen: rota]").fetchSemanticsNodes().isNotEmpty() }
        regla.onAllNodesWithText("[Imagen: rota]").assertCountEquals(1)
        regla.onAllNodesWithTag("imagen_docx").assertCountEquals(0)
    }
}
