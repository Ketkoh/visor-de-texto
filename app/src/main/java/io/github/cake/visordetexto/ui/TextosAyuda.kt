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
    TEMAS_Y_FUENTES,
    RECIENTES,
    GUARDAR_COPIA_ZIP,
    VISTA_PAGINA_HTML,
    EXPLORADOR_ZIP,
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
            "Esta herramienta detecta esos patrones y muestra el texto corregido, solo en archivos TXT y documentos que se muestran con formato. " +
            "En un TXT se guarda una copia reparada como archivo nuevo. " +
            "En un TXT, el archivo se lee como UTF-8: si estaba en otra codificación, algunos caracteres pueden perderse en la copia reparada. " +
            "En los demás documentos se corrige lo que se ve en pantalla y se puede deshacer, y para guardar esa versión se usa Convertir; en ningún caso se modifica el archivo original. " +
            "Límites conocidos: no repara fragmentos pegados a un carácter ya correcto, y solo corrige una secuencia si el resultado cae en bloques de caracteres plausibles; es un criterio conservador y no infalible. " +
            "Reparar no vuelve a ejecutar el análisis de riesgo, y conviene revisar el resultado antes de guardarlo.",
    )

    val NARRADOR = Ayuda(
        titulo = "Leer en voz alta",
        corto = "Lee el texto en voz alta con la voz del sistema, con pausa y control de velocidad.",
        detalle = "La lectura en voz alta usa el motor de voz que ya está instalado en el dispositivo; la aplicación no incluye voces propias. " +
            "El texto se divide en fragmentos y se lee en orden, con pausa, reanudación y velocidad ajustable. " +
            "La aplicación no tiene permiso de Internet; cómo trabaja el motor de voz depende del sistema y de cómo esté configurado. " +
            "Límites conocidos: en un TXT muy grande puede tardar en empezar a hablar, y en un TXT las líneas de más de 4096 caracteres se leen cortadas. " +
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
            "Si el corrector no marca nada, el panel indica cuántas palabras revisó; si marca errores, indica cuántos. " +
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
            "No reproduce fielmente el diseño original. " +
            "Las imágenes no se incluyen: en su lugar aparece una marca con su texto alternativo. Las fuentes, los márgenes y las posiciones también pueden cambiar. " +
            "Por eso la aplicación muestra un aviso antes de abrir el selector de guardado. " +
            "El documento original no se modifica, y el PDF se crea como un archivo nuevo.",
    )

    val PRIVACIDAD = Ayuda(
        titulo = "Privacidad y permisos",
        corto = "La aplicación no usa Internet ni pide acceso general a tus archivos.",
        detalle = "La aplicación no declara permiso de Internet, por lo que no envía ni recibe datos por sí misma. " +
            "Tampoco declara permisos de almacenamiento: solo accede a los archivos que eliges con el selector del sistema. " +
            "Por eso, al guardar una copia aparece ese selector: es el sistema quien te deja elegir dónde crear el archivo nuevo y quien concede el acceso a ese único destino. " +
            "La lista de archivos recientes recuerda solo los archivos para los que el sistema concede un permiso de lectura persistente, y puedes quitarlos de la lista. " +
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

    val TEMAS_Y_FUENTES = Ayuda(
        titulo = "Temas y fuentes",
        corto = "Cambia los colores de la aplicación y la fuente de lectura.",
        detalle = "La aplicación ofrece 5 temas: Sistema, Café, Claro, Oscuro y Negro. " +
            "La fuente de lectura puede ser Sans, Serif, Monoespaciada o Atkinson Hyperlegible. " +
            "Atkinson Hyperlegible fue diseñada por el Braille Institute para distinguir letras parecidas (I, l, 1; O, 0). " +
            "Se distribuye con licencia SIL OFL 1.1. " +
            "No hay una fuente comprobada como la mejor para todas las personas, y el tamaño, el interlineado y el contraste suelen influir más. " +
            "Conviene probar las combinaciones y quedarse con la que resulte más cómoda.",
    )

    val RECIENTES = Ayuda(
        titulo = "Archivos recientes",
        corto = "Recuerda los últimos archivos que abriste para volver a ellos y seguir donde te quedaste.",
        detalle = "Para cada archivo reciente se guarda el nombre, la posición de lectura y el acceso al archivo que concede el sistema. " +
            "Esa información se guarda solo en el dispositivo; el contenido del archivo no se copia. " +
            "La lista conserva como máximo 10 archivos y descarta el más antiguo cuando se llena. " +
            "Puedes quitar un archivo de la lista, y con ello la aplicación libera el acceso que el sistema le había dado. " +
            "Si un archivo se mueve o se borra, normalmente el sistema retira el acceso y desaparece de la lista; si sigue apareciendo y no se abre, quítalo a mano.",
    )

    val GUARDAR_COPIA_ZIP = Ayuda(
        titulo = "Guardar copia del archivo",
        corto = "Guarda donde elijas una copia exacta del archivo que abriste desde un ZIP.",
        detalle = "Para mostrar un archivo de un ZIP, la aplicación lo extrae a su memoria temporal, que solo ella puede leer. " +
            "Cada archivo extraído puede pesar como máximo 20 MiB, y la memoria temporal se borra al cerrar el ZIP y al volver a abrir la aplicación. " +
            "Esta herramienta copia ese archivo, byte por byte, al destino que eliges con el selector del sistema. " +
            "El ZIP original no se modifica. " +
            "Se extrae un solo nivel: los archivos de un ZIP que está dentro de otro ZIP no se pueden abrir ni guardar. " +
            "Extraer no revisa si el archivo es peligroso; es reducción de riesgo frente a rutas engañosas y bombas de compresión, no una garantía.",
    )

    val VISTA_PAGINA_HTML = Ayuda(
        titulo = "Vista de página",
        corto = "Muestra el HTML con su diseño original, sin ejecutar scripts ni cargar nada de Internet.",
        detalle = "La vista de página usa el componente web del sistema con JavaScript desactivado, sin acceso a los archivos del dispositivo y sin cargas externas: " +
            "las imágenes, estilos y fuentes que vienen de fuera no se descargan, y solo se muestran los que van incrustados en el propio archivo. " +
            "Los enlaces no se abren solos: al tocar uno, la aplicación muestra la dirección completa y pregunta si quieres copiarla o abrirla en otra app. " +
            "Esto es reducción de riesgo, no una garantía: el componente web del sistema puede tener fallos propios y conviene mantenerlo actualizado. " +
            "La página no aplica el tema oscuro ni las fuentes de la aplicación; se ve como la diseñó su autor, con el tamaño de letra de los ajustes. " +
            "La búsqueda, la lectura en voz alta y el análisis usan siempre la vista Texto. " +
            "Solo se ofrece para archivos HTML de hasta 5 MiB.",
    )

    val EXPLORADOR_ZIP = Ayuda(
        titulo = "Explorador de ZIP",
        corto = "Recorre las carpetas del ZIP y abre sus archivos sin descomprimir todo.",
        detalle = "El explorador lee solo el índice del ZIP y muestra sus carpetas y archivos con su tamaño, su fecha y las observaciones de riesgo, como cifrado o posible bomba de compresión. " +
            "Las entradas con rutas peligrosas, por ejemplo con dos puntos seguidos o una ruta absoluta, no se recrean como carpetas: se agrupan aparte y se marcan como advertencia. " +
            "Al tocar un archivo, se extrae a la memoria temporal de la aplicación, con un tope de 20 MiB, y se abre con todas las herramientas del visor. " +
            "Buscar filtra por nombre solo la carpeta que estás viendo; para buscar en todo el ZIP, usa \"Ver como tabla\" y luego Buscar. " +
            "Solo se abre un nivel de ZIP dentro de otro. " +
            "Son medidas de reducción de riesgo, no una garantía.",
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
        TemaAyuda.TEMAS_Y_FUENTES to TEMAS_Y_FUENTES,
        TemaAyuda.RECIENTES to RECIENTES,
        TemaAyuda.GUARDAR_COPIA_ZIP to GUARDAR_COPIA_ZIP,
        TemaAyuda.VISTA_PAGINA_HTML to VISTA_PAGINA_HTML,
        TemaAyuda.EXPLORADOR_ZIP to EXPLORADOR_ZIP,
    )

    /** Ayuda del [tema]. */
    fun de(tema: TemaAyuda): Ayuda = todos.getValue(tema)

    /**
     * Mensaje tras guardar.
     *  - Sin [aviso] (o vacío): "Guardado como <nombre>".
     *  - Modo [detallado]: "Guardado como <nombre>. <aviso>".
     *  - Modo básico con un aviso [importante] (el usuario debe saberlo: contenido simplificado,
     *    otra codificación, saltos unificados, caracteres ilegibles): "Guardado como <nombre> (con
     *    avisos)", y [MensajeGuardado.detalle] trae el texto completo para la acción "Ver".
     *  - Modo básico con un aviso no importante (un simple recuento): "Guardado como <nombre>".
     */
    fun mensajeGuardado(
        nombre: String,
        aviso: String?,
        detallado: Boolean,
        importante: Boolean = true,
    ): MensajeGuardado {
        val base = "Guardado como $nombre"
        val extra = aviso?.trim().orEmpty()
        return when {
            extra.isEmpty() -> MensajeGuardado(base, null)
            detallado -> MensajeGuardado("$base. $extra", null)
            !importante -> MensajeGuardado(base, null)
            else -> MensajeGuardado("$base (con avisos)", "$base. $extra")
        }
    }
}

/**
 * Mensaje de guardado listo para un Snackbar.
 *
 * @property texto lo que se muestra.
 * @property detalle texto completo para la acción "Ver"; `null` si [texto] ya lo dice todo.
 */
data class MensajeGuardado(val texto: String, val detalle: String?)
