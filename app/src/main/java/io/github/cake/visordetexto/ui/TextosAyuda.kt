package io.github.cake.visordetexto.ui

/*
 * K-48: textos de los botones "(i)". Sin Android ni Compose, para probarlos con JUnit local.
 * Cada tema tiene un título, una frase corta para el nivel básico y un detalle formal para quien
 * activa "Información detallada". Los límites mencionados salen de docs/COORDINACION.md (olas 2, 3 y 4).
 * La seguridad se describe siempre como reducción de riesgo, nunca como garantía.
 */

/** Temas que tienen un botón "(i)". */
enum class TemaAyuda {
    ANALISIS,
    METADATOS,
    REPARAR,
    NARRADOR,
    EDITAR_COPIA,
    ORTOGRAFIA,
    CONVERTIR,
    GUARDAR_PDF,
    PRIVACIDAD,
    INFORMACION_DETALLADA,
}

object TextosAyuda {

    /**
     * Ayuda de un tema.
     *
     * @property corto una frase para usuarios básicos.
     * @property detalle explicación formal: qué hace, qué no garantiza y sus límites conocidos.
     */
    data class Ayuda(val titulo: String, val corto: String, val detalle: String)

    val ANALISIS = Ayuda(
        titulo = "Análisis de riesgo",
        corto = "Busca señales comunes de engaño en el archivo, sin abrir enlaces ni ejecutar nada.",
        detalle = "El análisis revisa el archivo en busca de señales conocidas: texto oculto o camuflado, " +
            "enlaces cuyo texto visible no coincide con su destino, y scripts, macros u objetos incrustados. " +
            "La aplicación nunca ejecuta lo que encuentra ni abre enlaces; solo informa. " +
            "Es una reducción de riesgo, no una garantía: que no haya hallazgos no significa que el archivo esté libre de peligros. " +
            "Límites conocidos: la detección de texto camuflado no mira el color de fondo ni estilos heredados o CSS, " +
            "los enlaces se comparan con un dominio registrable aproximado, y los flujos comprimidos de un PDF no se descomprimen, " +
            "por lo que en ese caso el análisis es parcial y se avisa. " +
            "Ante cualquier duda sobre un archivo recibido, conviene confirmarlo con quien lo envió por otro medio.",
    )

    val METADATOS = Ayuda(
        titulo = "Metadatos",
        corto = "Muestra datos ocultos del archivo, como autor y fechas, y permite guardar una copia sin ellos.",
        detalle = "Los metadatos son datos que viajan dentro del archivo sin verse en el texto, como el autor, las fechas o el programa que lo creó. " +
            "Se pueden leer en DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF y RTF. " +
            "En los formatos que lo permiten, la aplicación guarda una copia nueva sin esos campos y no modifica el original. " +
            "Esto reduce el riesgo de revelar información personal, pero no lo elimina. " +
            "Límites conocidos: la copia no quita comentarios, cambios con autor, miniaturas ni los datos de las imágenes, y solo avisa de que existen. " +
            "En un PDF con varias secciones de información, se muestra la última que aparece. " +
            "En PDF y RTF los metadatos solo se pueden ver; no se puede guardar una copia sin ellos.",
    )

    val REPARAR = Ayuda(
        titulo = "Reparar caracteres",
        corto = "Corrige letras mal codificadas, como \"Ã©\" en lugar de \"é\".",
        detalle = "Cuando un texto se lee con una codificación equivocada, aparecen símbolos extraños en lugar de tildes y eñes. " +
            "Esta herramienta detecta esos patrones y muestra el texto corregido. " +
            "Solo actúa sobre texto: archivos TXT y documentos que se muestran con formato. " +
            "En un TXT se guarda una copia reparada como archivo nuevo. " +
            "En los demás documentos se corrige lo que se ve en pantalla y se puede deshacer, y para guardar esa versión se usa Convertir; en ningún caso se modifica el archivo original. " +
            "Límites conocidos: no repara fragmentos pegados a un carácter ya correcto, y usa una lista de alfabetos conocidos para no dañar textos válidos, como los del alemán o el francés. " +
            "Reparar no vuelve a ejecutar el análisis de riesgo. " +
            "Conviene revisar el resultado antes de guardarlo.",
    )

    val NARRADOR = Ayuda(
        titulo = "Leer en voz alta",
        corto = "Lee el texto en voz alta con la voz del sistema, con pausa y control de velocidad.",
        detalle = "La lectura en voz alta usa el motor de voz que ya está instalado en el dispositivo; la aplicación no incluye voces propias. " +
            "El texto se divide en fragmentos y se lee en orden, con pausa, reanudación y velocidad ajustable. " +
            "La aplicación no tiene permiso de Internet; cómo trabaja el motor de voz depende del sistema y de cómo esté configurado. " +
            "Límites conocidos: en un TXT muy grande puede tardar en empezar a hablar, y las líneas de más de 4096 caracteres se leen cortadas. " +
            "Si el motor no tiene el idioma del texto, usa el idioma que tenga por defecto y se avisa. " +
            "La lectura no está disponible en los archivos PDF.",
    )

    val EDITAR_COPIA = Ayuda(
        titulo = "Editar y guardar una copia",
        corto = "Edita el texto y lo guarda como un archivo nuevo; el original no cambia.",
        detalle = "La edición está disponible para archivos TXT y MD de hasta 1 MB. " +
            "Los cambios nunca se escriben sobre el archivo original: al guardar, el selector del sistema pide dónde crear una copia nueva. " +
            "La copia siempre se guarda en UTF-8, aunque el original usara otra codificación. " +
            "Si el original está en una codificación que el detector no distingue bien, por ejemplo un UTF-8 con un byte inválido, puede interpretarse como Windows-1252 y la copia reflejará esa lectura. " +
            "Un archivo cercano al máximo puede tardar unos segundos en cargarse en el editor. " +
            "Si sales sin guardar, los cambios se pierden después de pedir confirmación.",
    )

    val ORTOGRAFIA = Ayuda(
        titulo = "Revisión ortográfica",
        corto = "Marca posibles errores de escritura usando el corrector del sistema.",
        detalle = "La revisión usa el corrector ortográfico del sistema, no uno propio de la aplicación. " +
            "Los resultados dependen de los diccionarios instalados y del idioma configurado en el dispositivo. " +
            "El panel indica cuántas palabras revisó el corrector y cuántos posibles errores marcó. " +
            "Un resultado sin errores solo significa que el corrector no marcó nada, no que el texto esté libre de faltas. " +
            "Si el corrector no tiene diccionarios, puede dar por buenas todas las palabras o no revisar ninguna. " +
            "Cuando la revisión no cubre todo el texto, el panel lo indica.",
    )

    val CONVERTIR = Ayuda(
        titulo = "Convertir",
        corto = "Crea un archivo nuevo en otro formato; el original no cambia.",
        detalle = "La conversión lee el documento tal como se muestra y escribe un archivo nuevo en TXT, MD o, para DOCX y ODT, también PDF. " +
            "El archivo original no se modifica; el selector del sistema pide dónde guardar el resultado. " +
            "El TXT conserva solo el texto; el MD intenta conservar también la estructura básica, como títulos, listas y tablas simples. En ningún caso se reproduce el diseño original. " +
            "Los PDF no se pueden convertir, y un documento que supera los límites de tamaño de la aplicación no se muestra con formato ni se convierte. " +
            "Se recomienda revisar el resultado antes de usarlo en lugar del original.",
    )

    val GUARDAR_PDF = Ayuda(
        titulo = "Guardar como PDF",
        corto = "Crea un PDF a partir de un documento de Word o LibreOffice, sin reproducir su diseño exacto.",
        detalle = "Esta opción está disponible para documentos DOCX y ODT. " +
            "La conversión a PDF conserva el texto y el formato básico, como títulos, negrita, cursiva, listas y tablas simples. " +
            "No reproduce fielmente el diseño original: las fuentes, los márgenes, las imágenes y las posiciones pueden cambiar. " +
            "Por eso la aplicación muestra un aviso antes de abrir el selector de guardado. " +
            "El documento original no se modifica, y el PDF se crea como un archivo nuevo.",
    )

    val PRIVACIDAD = Ayuda(
        titulo = "Privacidad y permisos",
        corto = "La aplicación no usa Internet ni pide acceso general a tus archivos.",
        detalle = "La aplicación no declara permiso de Internet, por lo que no envía ni recibe datos por sí misma. " +
            "Tampoco declara permisos de almacenamiento: solo accede a los archivos que eliges con el selector del sistema. " +
            "Por eso, al guardar una copia aparece ese selector: es el sistema quien te deja elegir dónde crear el archivo nuevo y quien concede el acceso a ese único destino. " +
            "La lista de archivos recientes recuerda solo los archivos que abriste con el selector, y puedes quitarlos de la lista. " +
            "Estas medidas reducen el riesgo para tu información, pero no reemplazan los cuidados normales al abrir archivos de origen desconocido. " +
            "La aplicación es de código abierto, de modo que su comportamiento se puede revisar.",
    )

    val INFORMACION_DETALLADA = Ayuda(
        titulo = "Información detallada",
        corto = "Muestra más explicaciones y avisos técnicos en la aplicación.",
        detalle = "Con el interruptor apagado, la aplicación muestra mensajes breves, por ejemplo \"Guardado como informe.txt\". " +
            "Con el interruptor encendido, los mensajes incluyen también los avisos técnicos, como las limitaciones de una conversión o un guardado parcial. " +
            "Este ajuste no cambia lo que la aplicación hace con tus archivos, solo cuánta información te presenta. " +
            "Los botones \"(i)\" siempre están disponibles y no dependen de este interruptor. " +
            "La preferencia se guarda en el dispositivo y puede cambiarse en cualquier momento.",
    )

    /** Todos los temas, en el orden del enum [TemaAyuda]. */
    val todos: Map<TemaAyuda, Ayuda> = linkedMapOf(
        TemaAyuda.ANALISIS to ANALISIS,
        TemaAyuda.METADATOS to METADATOS,
        TemaAyuda.REPARAR to REPARAR,
        TemaAyuda.NARRADOR to NARRADOR,
        TemaAyuda.EDITAR_COPIA to EDITAR_COPIA,
        TemaAyuda.ORTOGRAFIA to ORTOGRAFIA,
        TemaAyuda.CONVERTIR to CONVERTIR,
        TemaAyuda.GUARDAR_PDF to GUARDAR_PDF,
        TemaAyuda.PRIVACIDAD to PRIVACIDAD,
        TemaAyuda.INFORMACION_DETALLADA to INFORMACION_DETALLADA,
    )

    /** Ayuda del [tema]. */
    fun de(tema: TemaAyuda): Ayuda = todos.getValue(tema)

    /**
     * Mensaje tras guardar. En modo básico: "Guardado como <nombre>". En modo [detallado] agrega el
     * [aviso], si hay y no está vacío, separado por un punto.
     */
    fun mensajeGuardado(nombre: String, aviso: String?, detallado: Boolean): String {
        val base = "Guardado como $nombre"
        val extra = aviso?.trim().orEmpty()
        if (!detallado || extra.isEmpty()) return base
        return "$base. $extra"
    }
}
