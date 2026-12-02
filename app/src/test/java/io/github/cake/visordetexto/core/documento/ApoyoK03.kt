package io.github.cake.visordetexto.core.documento

import java.io.ByteArrayOutputStream

/** Salida que registra si alguien la cerró (A8). */
class SalidaQueRegistraCierre : ByteArrayOutputStream() {
    var cerrada = false
        private set

    override fun close() {
        cerrada = true
        super.close()
    }
}

internal fun t(texto: String) = Tramo(texto)

internal fun doc(vararg bloques: Bloque) =
    Documento(Metadatos(FormatoDocumento.MD), bloques.toList(), emptyList())

internal fun parrafo(texto: String) = Parrafo(listOf(t(texto)))

internal fun elemento(texto: String) = ElementoLista(listOf(parrafo(texto)))

internal fun escribirTxt(d: Documento): String {
    val s = ByteArrayOutputStream()
    EscritorTxt().escribir(d, s)
    return s.toString(Charsets.UTF_8.name())
}

internal fun escribirMd(d: Documento): String {
    val s = ByteArrayOutputStream()
    EscritorMarkdown().escribir(d, s)
    return s.toString(Charsets.UTF_8.name())
}

/** Documento de referencia con los 7 tipos de bloque y una lista anidada (A5). */
internal fun documentoReferencia(): Documento = doc(
    Encabezado(1, listOf(t("Título"))),
    Parrafo(
        listOf(
            t("Texto "),
            Tramo("negrita", negrita = true),
            t(" y "),
            Tramo("cursiva", cursiva = true),
            t(" con "),
            Tramo("mono", monoespaciado = true),
            t(" y "),
            Tramo("enlace", enlace = "https://example.com"),
        ),
    ),
    Lista(
        false,
        listOf(
            elemento("uno"),
            ElementoLista(
                listOf(
                    parrafo("dos"),
                    Lista(true, listOf(elemento("a"), elemento("b"))),
                ),
            ),
        ),
    ),
    Tabla(
        listOf(
            listOf(Celda(listOf(t("A"))), Celda(listOf(t("B")))),
            listOf(Celda(listOf(t("1"))), Celda(listOf(t("2|3")))),
        ),
        true,
    ),
    BloqueCodigo("val x = 1", "kotlin"),
    Imagen("Gráfico"),
    Separador,
)
