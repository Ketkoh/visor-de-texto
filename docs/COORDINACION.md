# COORDINACION.md: estado del proyecto (corte 02-12-2026, auditado; alcance nuevo)

Fuente: auditoría del coordinador sobre el repo (git log, ramas, refs de PR, código en main y `./gradlew test`). Lo que no se pudo comprobar en el repo se marca con su nivel de evidencia (N0 palabra, N1 pruebas en texto, N2 revisión por otra IA).

## CAMBIO DE ALCANCE (02-12-2026, decisión de Camilo por exigencia del profesor)
Se anula "solo texto" (antes K-13 y K-14 estaban fuera). La app pasa a ser un **lector y convertidor de formatos comunes**.
- **Lectura:** TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT y PDF (este último renderizado con PdfRenderer).
- **Conversión:** DOCX, ODT, RTF y HTML a TXT o MD. Word (DOCX) a PDF con formato básico mediante PdfDocument.
- **PDF a TXT:** solo si Camilo aprueba una librería. La extracción de texto de PDF es opcional.
- **Fidelidad:** Word a PDF no garantiza fidelidad visual. Debe decirse en la interfaz y en el informe.
- **Reglas que se mantienen:** sin permisos de INTERNET ni de almacenamiento (abrir y guardar con SAF: `ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT`); el original nunca se modifica; `core/` sin android.*.
- **Arquitectura:** modelo intermedio de bloques en `core` (K-03, especificada en docs/K-03.md).
- **Plazo:** 03-12 al 08-12 (6 días). **Plan, tarjetas, librerías y agentes APROBADOS por Camilo el 02-12-2026.**
- **Dependencia aprobada:** `org.commonmark:commonmark:0.33.0` (BSD-2-Clause), solo para K-41. No aprobadas: jsoup, PdfBox-Android y Apache POI.
- **Sigue pendiente de decisión:** espresso 3.7.0, que el PR #4 subió sin aprobación.

## Auditoría 02-12-2026
- main = `fc20179`. PR #1 a #14: los 14 están fusionados en main. No hay PR abiertos con código pendiente. Sin cambios en el remoto desde la mañana.
- No verificado: estado del CI de cada PR (falta `gh` en esta máquina).
- Pruebas: `.\gradlew.bat clean testDebugUnitTest --no-daemon --rerun-tasks --no-build-cache` → BUILD SUCCESSFUL. **170 pruebas: 159 ejecutadas, 0 fallos, 11 saltadas** (dependen del corpus externo VISOR_CORPUS).
- Reglas: el manifest no declara permisos y tiene `allowBackup="false"`; `core/` no importa android.*; minSdk 24; Java 11.
- Cambios locales sin commit: este archivo (movido de la raíz a docs/), docs/K-03.md y `.claude/agents/`.

## Plan extendido hasta el 14-12 (APROBADO por Camilo el 06-12)
- **Contexto:** la entrega se movió al 14-12. Camilo pidió retomar las funciones de la tabla original que se habían omitido.
- **Estado de main** antes de empezar: `ee792ae` (K-43 RTF en main, PR #25). 433 pruebas unitarias. 9 de 9 formatos del alcance visibles en la app. Prueba manual del RTF OK (N0, Camilo, 06-12).
- **Regla del plan:** cada ola queda completa al fusionarse, así que se puede parar al final de cualquier ola. El recorte empieza por la última. El informe tiene día fijo.

| Ola | Fechas | Tarjetas | RF | Librerías |
|---|---|---|---|---|
| 0 | 07-12 | Pruebas de Camilo: búsqueda (RF-07) y ODT en el Redmi | RF-07 | — |
| 1 | 07–08-12 | K-46 (preparación de formatos), K-14b (XLSX, ODS, PPTX, ODP), K-11b (XML), K-12 (ZIP sin extraer) | E4, RF-14, RF-08 | ninguna |
| 2 | 09–10-12 | K-07r (hallazgos y panel Análisis; RF-05 reducido), K-20 (texto camuflado), K-21 (enlaces engañosos), K-22 (scripts y macros) | RF-05, RF-10, RF-12, RF-21 | ninguna |
| 3 | 11-12 | K-16 (reparar caracteres), K-23 (narrador TTS), K-19 (metadatos: ver; quitar en una copia) | RF-11, RF-01, RF-02 | ninguna |
| 4 | 12-12 | K-24 (edición mínima, guarda copia), K-25 (ortografía del sistema) | RF-19, RF-18 | ninguna |
| Fija | 13–14-12 | K-09 (licencias), K-32 (informe final) | — | — |

**Fuera del plan:**
- **K-28:** necesita INTERNET; descartada.
- **K-27:** necesita modelos grandes; descartada.
- **K-29 y K-30 (OCR):** necesitarían Tesseract más sus datos de idioma; solo entran si sobra tiempo y Camilo aprueba la librería.
- **K-31 (Magika):** necesita ONNX Runtime; descartada.
- **K-12:** 7z necesitaría commons-compress, que no está aprobada. RAR tiene una licencia incompatible con AGPL. Solo se hace ZIP.
- **Ya cubiertas:** K-10, K-26 y K-06 (esta se absorbe en el panel de K-07r).

**Organización de la ola 1** (evita choques en archivos compartidos):
1. K-46 va sola. Agrega los formatos al enum, la detección, las rutas y el manifest. Deja `lectorPara` en null para los formatos nuevos.
2. K-14b, K-11b y K-12 van en paralelo. Cada una crea solo sus archivos de lector y de prueba.
3. La conexión en `lectorPara` la hace el coordinador al final; es un cambio trivial.

### Ola 1: ramas listas (verificadas por el coordinador; falta el PR de Camilo)

| Tarjeta | Rama @ commit | Pruebas (total / saltadas / fallos) | Revisión |
|---|---|---|---|
| K-46 | k-46-formatos-nuevos @ baac4dd | 454 / 11 / 0 | Leída por el coordinador (solo enum, detección, rutas y MIME) |
| K-11b XML | k-11b-xml @ fc7c36d | 471 / 11 / 0 | Sonnet: CAMBIOS REQUERIDOS (DOCTYPE repetidos cuadráticos, salida sin tope) → corregido en ronda 2 |
| K-12 ZIP | k-12-zip @ c87072a | 479 / 11 / 0 | Sonnet: CAMBIOS REQUERIDOS (nombres sin tope, falso positivo .js) → corregido. Decisión del coordinador: lectura en flujo con ventana de 16 MiB y tope de 4 GiB |
| K-14b XLSX, ODS, PPTX y ODP | k-14b-hojas-presentaciones @ 7b82309 | 477 / 11 / 0 | Sonnet: CAMBIOS REQUERIDOS (text:s sin tope, relleno no cobrado) → corregido. Tope de 1000 columnas |
| K-46b conexión | k-46b-conexion @ 689781c (une las 3 anteriores) | **519 / 11 / 0**; assembleDebug y compileDebugAndroidTestKotlin OK | Cambio trivial del coordinador: `lectorPara` y tope de vista ZIP a 2 GiB |

- Cuenta: 454 + 17 (K11b) + 25 (K12) + 23 (K14b) = 519.
- Orden de fusión: K-46 → K-11b → K-12 → K-14b → K-46b.
- Seguimiento:
  - XmlSeguro crea un parser por archivo, así que un XLSX con 2000 hojas tarda 3,6 s. Se aceptó porque no es un archivo realista.
  - Fechas de XLSX: se muestran como número serial, con aviso.
  - detectarFormatoZip descomprime hasta 200 MiB en un ZIP genérico antes de listarlo.

### Ola 1: fusionada en main (`92d016a`, PR #28 a #32). Prueba manual OK (N0, Camilo, 06-12)
- Incidente del 06-12: GitHub Desktop operó sobre un worktree del coordinador y la carpeta de Camilo quedó en una rama vieja, por lo que la app instalada no tenía RTF ni XLSX. Se corrigió y se borraron los worktrees fusionados. El código de main estaba bien.

### Ola 2: fusionada en main (`1787051`, PR #33 a #37, 07-12)
- El contenido de main es idéntico al verificado por el coordinador (`git diff 2e6c721 1787051` vacío): 645 pruebas, 11 saltadas, 0 fallos.
- Prueba manual OK (N0, Camilo, 07-12): botón Análisis visible y conteos de Peligro/Precaución iguales a los esperados en las 3 muestras. **RF-05 con evidencia.**
- Ola 0 OK (N0, Camilo, 07-12): búsqueda en grande_utf8.txt ("L00"), la primera coincidencia y "siguiente" avanzan de una en una. **RF-07 con evidencia.**
- **Núcleo: 7 de 7 con evidencia.**

### Ola 3: fusionada en main (`f921709`, PR #38 a #41, 09-12)
- El contenido de main es idéntico al verificado (`git diff d058d8c f921709` vacío): 720 pruebas, 11 saltadas, 0 fallos.
- Incidente: el PR #41 mostró un conflicto falso en NarradorViewModel.kt. Causa: la rama de interfaz unía las tres de núcleo y, una vez fusionadas en main, Git veía 3 bases de unión (GitHub toma una). Se resolvió uniendo main en la rama (`f1d9a84`, contenido sin cambios). **Regla nueva:** las ramas de cada ola se entregan en cadena (cada una sale de la anterior), nunca una rama que une varias en paralelo.
- Prueba manual OK (N0, Camilo, 09-12):
  - Menú oculto sin archivo.
  - TXT con caracteres rotos: el análisis los señala, "Reparar caracteres" crea una copia legible y la tercera línea queda igual. **RF-11 con evidencia.**
  - DOCX: reparar en la vista y deshacer; metadatos (8 campos) y copia sin metadatos ("No se encontraron metadatos"). OnlyOffice no muestra los metadatos en la copia (probado también con informes propios de Camilo). RTF muestra sus metadatos. **RF-02 con evidencia.**
  - Narrador en TXT y DOCX (voz en inglés del emulador leyendo español). **RF-01 con evidencia.**
- Lista de cambios de Camilo para el final: el texto "En este formato los metadatos solo se pueden ver" se entiende mal; propuesta: "En RTF no se puede guardar una copia sin metadatos; solo se pueden ver."

### Plan final hasta la entrega del 21-12 (APROBADO por Camilo el 18-12)
| Ola | Fecha | Contenido |
|---|---|---|
| 5 | 19-12 | Interfaz: inicio con recientes, barras que se ocultan con un toque, herramientas opacas con motivo, "(i)", "Información detallada", temas Café/Claro/Oscuro/Negro/Sistema, fuentes (Atkinson Hyperlegible, OFL), código con números de línea, frase de RTF |
| 6 | 19–20-12, si la ola 5 queda limpia | ZIP navegable (extracción a cacheDir con tope por archivo, un nivel, guardar un archivo por SAF) y HTML en WebView aislado (sin JS, sin acceso a archivos, sin cargas) |
| Fija | 20-12 | K-09 licencias (incluye OFL de Atkinson), K-32 informe técnico |
| Recortado | — | Estilos de DOCX (las imágenes se recuperan en K-54), colores de sintaxis, "Extraer todo" |

### Iteración final (decidida por Camilo el 20-12, sin esperar la respuesta del profesor sobre el login)
Orden: K-53 ícono y logo con las ilustraciones del equipo → imágenes dentro de DOCX (con tope de tamaño y sin cargar imágenes externas) → EPUB si alcanza → marca en main de la versión sin login → bloqueo local (PIN o huella, SQLite del sistema, opcional y apagado por defecto) en rama propia. El login con servidor se descarta: rompería "sin Internet".

### K-53: ícono y logo con imágenes, rama lista (20-12; falta el PR de Camilo)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-53 imágenes | k-53-imagenes (sobre main 2a383c0) | Ícono adaptativo con 3 capas PNG (fondo café, gafas crema al 56 % del ancho, silueta blanca para íconos temáticos); íconos PNG para Android 7 en 5 densidades; logo del inicio y "Acerca de" por apariencia (Café, Claro, Oscuro, Negro; Sistema sigue al teléfono) mediante `LocalApariencia`. Fuentes en `arte/fuentes` y generador reproducible `arte/generar_iconos.ps1` (System.Drawing, Windows). Inventario de licencias actualizado | N1: 972 en total = 961 pasan + 11 omitidas, 0 fallos (corregido el 20-12: antes se anotó "972 pasan"); instrumentadas 130 / 1 / 0 (suite completa en emulator-5554). N2: revisor Opus, APROBAR; regeneró los 17 archivos y salieron idénticos byte a byte; menores corregidos (inventario, comentario del script, prueba de mipmap-anydpi*) |

- Peso: +0,6 MB al APK (12,94 MB), +2,0 MB al repo (1,43 MB son fuentes). Sugerencia no aplicada: logos en WebP (−0,34 MB).
- Captura N1 en emulador: inicio en tema Café y cajón de apps. Los otros 3 temas solo están cubiertos por K53_android_logoDelInicioCambiaConElTema.

### K-54: imágenes incrustadas en DOCX, rama lista (20-12; publicar DESPUÉS de K-53)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-54 imágenes DOCX | k-54-imagenes-docx (sobre k-53-imagenes 8bd8dc6; commits a8428a4, 91d2d3a y el de coordinación) | La vista de lectura muestra las imágenes guardadas dentro del DOCX (PNG, JPEG, GIF, BMP, WebP, reconocidas por firma). Topes como reducción de riesgo: 8 MiB por imagen, 24 MiB en total, 200 imágenes, lado ≤ 10 000 px y ≤ 40 MP; se decodifica a lo sumo a 2048 px, fuera del hilo principal, 2 a la vez, con caché de hasta 32 MiB que no retiene los bytes. Las externas o vinculadas nunca se cargan (aviso "la app no descarga nada"); rutas fuera de `word/media/` o que escapan del paquete no se leen. Lo que no se puede mostrar queda como "[Imagen: …]" con aviso | N1: unidad 1001 en total = 990 pasan + 11 omitidas, 0 fallos (+29 pruebas K54); instrumentadas: suite completa 133 / 0 fallos en emulator-5554 (antes de las correcciones) y K54 + K44 7 / 0 fallos después. N2: revisor Opus, APROBAR CON CAMBIOS sin bloqueantes; corregidos caché, paralelismo, rechazo por dimensiones, texto del aviso y 5 pruebas más |

- Fuera de alcance (pendiente): DOCX a PDF sigue con "[Imagen: …]"; ODT, PPTX y ODP sin imágenes; sin orientación EXIF (una foto de teléfono puede verse girada); sin zoom.
- Muestra para la prueba manual: `app\build\k54\k54_prueba_imagenes.docx` (también copiada al emulador en Descargas): logo café incrustado + una imagen externa.

### K-55: lectura de EPUB, rama lista (20-12; publicar DESPUÉS de K-54)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-55 EPUB | k-55-epub (sobre k-54-imagenes-docx b8471c4; commits 56609fd, 35a682e y el de coordinación) | EPUB 2 y 3 sin DRM en la vista por bloques: capítulos en el orden del libro con separador, título y autor, imágenes internas con los topes de K-54 (las externas y `data:` nunca se cargan). Detección por extensión, MIME y contenido (`mimetype` o, sin él, `META-INF/container.xml` si no hay marca de otro formato); "Abrir con" para `application/epub+zip`. DRM → "El archivo está protegido (contraseña o DRM) y no se puede abrir". Reducción de riesgo: límites de ZIP existentes, tope de 64 MiB de texto por libro, cada capítulo se lee una vez aunque el índice lo repita, XML con DOCTYPE rechazado. Conversión a TXT y MD; PDF, metadatos y editar deshabilitados con su motivo | N1: unidad 1057 en total = 1046 pasan + 11 omitidas, 0 fallos (+56 pruebas K55; 2 pruebas K46/K14 cambiaron su mimetype de ejemplo, sin debilitarse); instrumentadas: suite completa 133 / 0 fallos en emulator-5554 sobre 35a682e (un primer intento se cortó en 110 porque el emulador se cerró). N2: revisor Opus, APROBAR CON CAMBIOS sin bloqueantes; corregidos itemref repetidos, mensaje DRM, tope de texto, EPUB sin mimetype, constante de aviso y una prueba trivial |

- Fuera de alcance (pendiente): paginación de libro, índice navegable, estilos CSS, portadas SVG, EPUB a PDF. Imágenes dentro de tablas o encabezados de un EPUB quedan como texto.
- Muestra para la prueba manual: `app\build\k55\k55_prueba.epub`, también copiada al emulador en Descargas (2 capítulos, una imagen incrustada y una externa que debe quedar como marcador).

- Prueba manual de K-54 y K-55 (N0, Camilo, 20-12): las dos muestras se ven bien y sus informes propios anteriores con imágenes muestran las imágenes.

### K-56: bloqueo local opcional, rama "después del login" (20-12; publicar DESPUÉS de K-55, solo si se decide usar esta versión)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-56 bloqueo local | k-56-bloqueo-local (sobre k-55-epub ee3c7c4; commits 98b2d4d, 2c8d2cb, 64b15e9, 070ef2a y el de coordinación) | Bloqueo APAGADO por defecto. PIN propio de 4 a 8 dígitos (rechaza triviales) con teclado de la app; hash PBKDF2-SHA1 con sal de 16 B y 120 000 iteraciones; 5 fallos → 30 s, se duplica hasta 15 min, persistido en la base. SQLite del sistema `bloqueo.db` con `configuracion_bloqueo` y `registro_accesos` (tope 100), consultas parametrizadas, fuera del hilo principal, excluida del respaldo. Huella con BiometricPrompt del framework en Android 9 o superior (sin dependencias). Bloquea al abrir y tras 60 s fuera; "Abrir con" espera al PIN; FLAG_SECURE solo con bloqueo; el narrador se pausa al bloquear. Ajustes accesible desde el inicio. Textos: no cifra archivos, sin recuperación del PIN | N1: unidad 1119 en total = 1108 pasan + 11 omitidas, 0 fallos (+62 pruebas K56); instrumentadas: suite completa 169 / 0 fallos / 0 omitidas en emulator-5554 sobre 070ef2a (+36 K56). N2: revisor Opus, APROBAR CON CAMBIOS sin bloqueantes y sin camino para saltarse el PIN; corregidos narrador, arranque si se pierde la marca, PIN para borrar el registro, barras al bloquear, pruebas de rotación y "Abrir con" en caliente |

- Permiso nuevo: `USE_BIOMETRIC` (normal, sin diálogo, solo para la huella). La app ya no es "sin permisos"; INTERNET y almacenamiento siguen ausentes. La prueba K55 de permisos ahora exige la lista exacta `[USE_BIOMETRIC]`.
- Límites documentados: un PIN de 4 a 8 dígitos se puede probar completo con root; el archivo recibido por "Abrir con" se pierde si Android cierra la app antes del PIN; en multiventana sin salir de la app no se vuelve a bloquear.
- Android 7 y 8 (API 24 a 27): solo PIN.

### K-51 y K-52: fusionadas en main (2a383c0, PR #53 y #54)

### K-51 y K-52: detalle de ramas (histórico)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-51 Acerca de | k-51-acerca-de @ bdc704a (sobre main c3f7122) | Pantalla "Acerca de" desde el inicio: versión, licencia AGPL, componentes con su licencia y visor de textos de licencia (Apache-2.0 y BSD-2-Clause agregados a `assets/licencias/`) | N1: 957 pruebas / 11 saltadas / 0 fallos; 5 instrumentadas en emulador. Manifiesto y gradle sin cambios |
| K-52 pulido visual | k-52-pulido-visual @ 3acb825 (sobre K-51) | Ayuda compacta con recuadro "Ten en cuenta" y "Más detalles" plegable; glifos dibujados (el "(i)", cada herramienta, diálogos); Privacidad pasa de Herramientas a "Acerca de"; inicio sin leyenda, con logo y línea de formatos; ícono nuevo (lentes de media montura en perspectiva, vector, capa monocroma, versión para Android 7; se borran los 10 .webp de plantilla); acción "Abrir" tras guardar; fundidos entre pantallas | N1: 966 / 11 / 0; instrumentadas: 128 / 1 / 0 (suite completa sobre fa75529) y 33 / 0 / 0 (K-52, K-51, ola 5 tras las correcciones). N2: revisor Opus, CAMBIOS MENORES sin bloqueantes; corregidos en 3acb825 (ver abajo) |

- Orden de fusión: k-51-acerca-de → k-52-pulido-visual. El PR de K-52 debe mostrar solo los commits posteriores a bdc704a (código, correcciones y esta coordinación).
- Correcciones de la revisión K-52: "Abrir" captura el destino al mostrar el mensaje; el destino solo se recuerda si el guardado fue aceptado; ícono reducido a escala 0,89 (patilla dentro del radio 33); se recuperan "no infalible" (Reparar) y "como la diseñó su autor" (Vista de página); los formatos se listan por extensión (DOCX, XLSX…) para no prometer .doc/.xls/.ppt.
- Decisión del coordinador (difiere del revisor): en modo "Información detallada" sí se ofrece "Abrir", porque el aviso ya va completo en el texto del mensaje; con aviso escondido (modo básico) manda "Ver". Probado en K52_abrirSoloTrasUnGuardadoCorrectoSinAvisos.
- Pendiente, no bloqueante: el recuadro de límites usa `errorContainer`, que en las paletas es igual a SUPERFICIE2; se distingue por el título y el triángulo en color de error. La copia editada no ofrece "Abrir". El ícono de Android 7 no se probó en un dispositivo con API 24/25. Con un aviso de ZIP, el mensaje ya no se repite tras rotar la pantalla.
- Se resuelve el seguimiento de K-09c: ya no quedan .webp de plantilla y ya existe "Acerca de".

### Fija: K-09c y K-32, fusionadas en main (c3f7122, PR #51 y #52)
| Tarjeta | Rama @ commit | Contenido | Verificación |
|---|---|---|---|
| K-09c licencias | k-09c-licencias @ 96c8895 (sobre main 5987e77) | Inventario regenerado con Gradle: 134 filas = 131 artefactos + 3 plugins (+1 commonmark). App distribuida: 104 (103 Apache-2.0, 1 BSD-2-Clause). Atkinson: la tabla `name` de los .ttf trae copyright y licencia. El coordinador agregó los textos completos de la OFL y de la AGPL al APK (`assets/licencias/`) | Script del coordinador: las 104 de releaseRuntimeClasspath tienen fila con versión igual y alcance "app"; 0 faltantes |
| K-32 informe técnico | k-32-informe (sobre K-09c) | docs/K-32-informe-tecnico.md y este documento | Redactado por el coordinador con cifras de este documento y del repo |

- Orden de fusión: k-09c-licencias → k-32-informe.
- Seguimiento: los 10 .webp de mipmap son de la plantilla inicial (solo se usan en Android 7.0/7.1); no hay pantalla "Acerca de" que muestre las licencias.

### Ola 6: fusionada en main (`5987e77`, PR #48 a #50; contenido idéntico a d8ca68a)

### Ola 6: detalle de ramas (histórico)
Organización: fase A con K-49 y K-50 (núcleo, sin interfaz) en paralelo sobre main 9299d43; luego K-50 se rebasó sobre K-49 y la interfaz salió de K-50. Revisiones con Opus en modo atacante, con sondas compiladas contra las clases.

| Tarjeta | Rama @ commit | Pruebas nuevas | Revisión (N2) |
|---|---|---|---|
| K-49 ZIP navegable (núcleo) | k-49-zip-navegable @ 504c4c6 | 32 (+10 instrumentadas) | R1: CAMBIOS (el índice mostraba "a.txt" y se podía abrir otro contenido: búsqueda por nombre en cabeceras locales) → R2: extracción por offset del directorio central con nombre, método, CRC y tamaño verificados; **APROBADO** tras 8 ataques nuevos sin éxito → R3 (revisada por el coordinador): salto sin tope de 50 MiB, marca UTF-8 en nombres ASCII |
| K-50 HTML como página (núcleo) | k-50-html-pagina @ 9ebafec (sobre K-49) | 26 (+15 instrumentadas) | R1: CAMBIOS (cierre en API 24-25 por importantForAutofill; CSP anulable con `<head>` en comentario; refresh sin gesto; pruebas que pasaban sin la protección) → R2: CAMBIOS (comentarios abruptos, comilla suelta, desborde de pila) → R3: **APROBADO** tras 22 ataques nuevos |
| K-ola6 interfaz | k-ola6-interfaz @ 4dca82d + este documento (sobre K-50) | 14 (+15 instrumentadas) | R1: CAMBIOS (**otra app podía hacer mostrar archivos privados de la app con un VIEW file://; el fallo ya existía en main**) → R2: rechazo de todo file:// y de content:// propios, 11 variantes de ataque rechazadas; **APROBADO** |

- Cuenta (corrida del coordinador en copia aparte, 4dca82d): **948 / 11 saltadas / 0 fallos**; compila app y pruebas instrumentadas. Instrumentadas completas: 105 verificadas por el coordinador en la cadena K-49+K-50; 120 / 0 fallos en la interfaz (agente y revisor, por separado).
- Manifiesto: solo se quitó `<data android:scheme="file"/>`. Sin permisos ni dependencias nuevas.
- Orden de fusión: k-49-zip-navegable → k-50-html-pagina → k-ola6-interfaz. **Prioridad: la ola 6 corrige un fallo de seguridad presente en main.**
- Límites y pendientes: frenar con un toque no cubre la vista PDF; la página HTML no aplica el tema oscuro ni las fuentes; en horizontal la vista Página ocupa el 49 % de la pantalla; la búsqueda del explorador filtra solo la carpeta actual; lint tiene 2 errores previos (MainActivity.kt:339, XmlSeguro.kt:110) y la CI no corre lint; MainActivity compara "content" distinguiendo mayúsculas (falso rechazo inofensivo).

### Ola 5: fusionada en main (`9299d43`, PR #45 a #47; contenido idéntico a abd6dc1)
| Tarjeta | Rama @ commit | Pruebas nuevas | Revisión (N2) |
|---|---|---|---|
| K-47 temas y fuentes | k-47-temas-fuentes @ fbaf560 (sobre main 96fc226) | 15 − 4 de ModoTema eliminadas (+2 instrumentadas) | Sonnet: APROBADO con observaciones (fuente en el editor, muestra leída letra a letra, strings sin uso) → resueltas en la interfaz |
| K-48 ayuda, disponibilidad, recientes | k-48-ayuda-recientes @ 028a294 (sobre K-47) | 37 (+4 instrumentadas) | CAMBIOS REQUERIDOS (textos inexactos frente al código, borrado de recientes por permisos transitorios) → ronda 2; el coordinador precisó textos de metadatos y reparar (6d4647a) |
| K-ola5 interfaz | k-ola5-interfaz @ 5503681 + este documento (sobre K-48) | 34 (+25 instrumentadas KOla5) | Opus, 3 rondas. R1: CAMBIOS (con letra al 200 % "Herramientas" salía de pantalla; tocar para frenar alternaba barras; avisos ocultos en modo básico) → R2: CAMBIOS (frenar seguía fallando; el código sin ajuste no mostraba el final de líneas largas) → R3: **APROBADO con observaciones**, ambos defectos reproducidos y corregidos en el emulador |

- Cuenta (corrida limpia del coordinador en copia aparte, 5503681): **876 / 11 saltadas / 0 fallos**; compila app y pruebas instrumentadas. Instrumentadas completas en el emulador (agente): 80, 0 fallos, 1 saltada por `assumeTrue` (permisos persistidos de pruebas manuales; sola sobre instalación limpia pasa 4/4).
- Sin cambios en el manifiesto ni en Gradle respecto de main (sin permisos ni dependencias nuevas). Fuente Atkinson Hyperlegible con licencia OFL en docs/licencias.
- Orden de fusión: k-47-temas-fuentes → k-48-ayuda-recientes → k-ola5-interfaz.
- Decisiones del coordinador: la leyenda pasa de "privado" a "sin Internet" (verificable); las copias de seguridad del sistema excluyen recientes e interfaz (nombres y última carpeta), pero el tema y los ajustes de lectura sí pasan a otro teléfono; el código se muestra sin ajuste de línea por defecto (interruptor "Ajustar líneas largas en código").
- Límites y observaciones menores (para la ola 6 o el informe): frenar con un toque no cubre la vista PDF; la búsqueda en código sin ajuste lleva a la primera aparición de la línea; con Ñ/É puede elegir otra aparición (pliegue de mayúsculas distinto); una coincidencia más allá del tope de 60 000 px no se ve; los toques se ignoran 300 ms tras abrir un archivo; "Ir a línea" quedó dentro del panel Buscar.
- Capturas en `app\build\ola5`.

### Ola 4: fusionada en main (`96fc226`, PR #42 a #44). Prueba manual en el emulador OK (N0, Camilo); falta el teléfono (RF-18 ortografía real)
Organización: K-24 y K-25 (núcleo) en paralelo; luego K-25 se rebasó sobre K-24 y la interfaz salió de K-25. Cada PR tiene una sola base de unión.

| Tarjeta | Rama @ commit | Pruebas nuevas | Revisión (N2) |
|---|---|---|---|
| K-24 edición mínima (RF-19), núcleo | k-24-edicion @ 36faf1a | 34 | Sonnet: APROBADO con observaciones (fin de línea mixto y bytes ilegibles unificados en silencio, posible bucle con read()=0) → avisos y corrección en ronda 2 |
| K-25 ortografía (RF-18), núcleo + CorrectorSistema | k-25-ortografia @ 2a40baf (sobre K-24) | 27 (+4 instrumentadas) | Sonnet: CAMBIOS REQUERIDOS (con idioma explícito no activado la sesión es null y decía "no hay corrector"; prueba instrumentada que aprobaba sin corrector) → ronda 2. El coordinador corrigió tildes con mojibake en CorrectorSistema.kt y quitó la exigencia del número de secuencia |
| K-ola4 interfaz (editor, panel de ortografía) | k-ola4-interfaz @ e7ccf14 + este documento | 24 (+20 instrumentadas) | Opus: CAMBIOS REQUERIDOS (podía borrar un destino sin comprobar identidad en un guardado doble; el visor perdía su estado; 2 s congelado sin aviso) → ronda 2 con `mismoArchivo` (fstat en modo "r"), estado del visor conservado y aviso "Preparando el editor…" |

- Cuenta: 720 + 34 + 27 = 781 en la rama K-25 (corrida limpia del coordinador); + 24 de la interfaz = **805 / 11 saltadas / 0 fallos**. Instrumentadas en el emulador (agentes): KOla4EditorTest 20/20, K25CorrectorInstrumentadoTest 4/4.
- Orden de fusión: K-24 → K-25 → k-ola4-interfaz.
- Muestras en `app\build\ola4`: muestra_editar.txt (UTF-8, CRLF, palabras mal escritas), muestra_mixto.txt (Windows-1252 con saltos mezclados), muestra_nota.md y muestra_grande.txt (1,1 MB, debe rechazarse).
- Límites conocidos:
  - El Gboard del emulador da por buenas todas las palabras (sin diccionarios): **la detección real de errores (RF-18) solo se puede comprobar en un teléfono** (Redmi de Kevin).
  - Un TXT de 1 MiB tarda unos 2 s en cargarse en el editor (con aviso).
  - La copia siempre se guarda en UTF-8; un UTF-8 con un byte inválido se detecta como Windows-1252 (límite del detector K-05).
  - Si el proveedor no admite descriptores, `mismoArchivo` devuelve null y el destino descartado no se borra (queda un archivo vacío).

### Ola 3: detalle de ramas (histórico)
Organización: fase A con tres tarjetas de núcleo en paralelo, sin tocar la interfaz; fase B con un solo agente que conecta todo (es el único que toca MainActivity y los ViewModels).

| Tarjeta | Rama @ commit | Pruebas nuevas | Revisión (N2) |
|---|---|---|---|
| K-16 reparar caracteres (RF-11), núcleo | k-16-reparar-caracteres @ 588ca84 | 19 | Sonnet: CAMBIOS REQUERIDOS (dañaba alemán y francés correctos: "groß“" → "groߓ") → lista blanca de alfabetos en ronda 2 |
| K-23 narrador (RF-01), núcleo + Narrador Android | k-23-narrador @ 97ca57e | 10 (+3 instrumentadas) | Sonnet: CAMBIOS REQUERIDOS (estado Error sin salida, init tardío) → ronda 2 |
| K-19 metadatos (RF-02), núcleo | k-19-metadatos @ 6a96bae | 34 | Sonnet: CAMBIOS REQUERIDOS (PDF entero en memoria, ruta absoluta de XLSX sin quitar) → ronda 2. El coordinador aflojó un tope de tiempo de prueba (3 → 10 s) |
| K-ola3 interfaz (fase B) | k-ola3-interfaz @ 4951865 + este documento | 12 (+8 instrumentadas) | Opus: APROBADO con observaciones → ronda 2: `abrirSalidaSegura` compara el archivo físico (st_dev/st_ino) antes de escribir, en las tres escrituras |

- Cuenta (corrida del coordinador con `clean --rerun-tasks`): 645 + 19 + 10 + 34 + 12 = **720 / 11 saltadas / 0 fallos**; assembleDebug y compileDebugAndroidTestKotlin OK. Instrumentadas en el emulador (agentes): KOla3PanelesTest 5/5, KOla3DestinoSeguroTest 3/3, K23NarradorInstrumentadoTest 3/3, K44VistaBloquesInstrumentadoTest 4/4.
- Orden de fusión: K-16 → K-23 → K-19 → k-ola3-interfaz.
- Muestras en `app\build\ola3`; resultado esperado del motor en `app\build\ola3\resultado.txt`.
- Límites conocidos:
  - K-16 no repara fragmentos pegados a un carácter correcto ("ñÃ©").
  - K-19 no quita comentarios, cambios con autor, miniaturas ni datos de las imágenes (solo avisa). En PDF gana la última aparición de /Info.
  - K-23: un TXT muy grande tarda en empezar a hablar, y las líneas de más de 4096 caracteres se narran cortadas.
  - Si el proveedor no admite "rw", el destino se compara solo por URI.
  - Reparar no rehace el análisis K-07r.

### Ola 2: detalle de ramas (histórico)
Diseño: docs/K-07r.md (modelo de hallazgos, detectores de documento y de archivo, motor y panel). Todo se comunica como reducción de riesgo; sin hallazgos el panel dice "No se encontraron señales de riesgo conocidas", nunca "seguro".

| Tarjeta | Rama @ commit | Pruebas nuevas | Revisión (N2) |
|---|---|---|---|
| K-07r hallazgos, motor y panel Análisis | k-07r-analisis @ af64f85 | 19 | Sonnet: CAMBIOS REQUERIDOS (carrera al publicar el resultado, falso "análisis incompleto" al cerrar la entrada, textos sin filtrar) → corregido en ronda 2 |
| K-20 texto camuflado | k-20-texto-camuflado @ 91f22a6 | 46 | Sonnet: APROBADO con observaciones (falso positivo con griego científico "5μm") → corregido en ronda 2 |
| K-21 enlaces engañosos | k-21-enlaces @ 2b2da54 | 16 | Coordinador: falso positivo con nombres de archivo (ronda 2). Sonnet: CAMBIOS REQUERIDOS (barras raras, texto con palabras alrededor, PELIGRO perdido por cupo) → corregido en ronda 3 |
| K-22 scripts y macros | k-22-codigo-activo @ b95c0e9 | 44 | Sonnet: CAMBIOS REQUERIDOS (regex cuadrático: 49 s con 40 000 caracteres) → sin regex en ronda 2 (8 MiB hostil en 127 ms). Ronda 3: `href="javascript:"` en HTML, que LectorHtml descarta antes de K-21 |
| Conexión ola 2 | k-ola2-conexion | 1 (extremo a extremo) | Coordinador: registro de los 5 detectores |

- Cuenta en la rama de conexión: 519 + 19 + 46 + 16 + 44 + 1 = **645 / 11 saltadas / 0 fallos** (634 ejecutadas); assembleDebug y compileDebugAndroidTestKotlin OK. Corrida del coordinador con `--rerun-tasks`.
- Muestras: el motor da 3 hallazgos en el TXT, 8 en el HTML y 4 en el DOCX (insignia esperada: 3, 7 y 4, porque la insignia no cuenta los informativos).
- Orden de fusión: K-07r → K-20 → K-21 → K-22 → conexión.
- Muestras para la prueba manual en `app\build\ola2` (TXT, HTML, DOCX); el resultado esperado del motor está en `app\build\ola2\resultado.txt`.
- Límites conocidos: K-20 no mira el color de fondo ni estilos heredados o CSS. K-21 usa un dominio registrable aproximado, sin lista de sufijos públicos. K-22 no descomprime flujos de PDF, solo avisa que el análisis es parcial. Los detectores de archivo deducen el formato por los primeros bytes porque la interfaz no lo recibe.

## Estado de main al 06-12 (K-44 fusionada; verificado por el coordinador)
- main = `4e36c5e` (PR #24, K-44, CI verde). Antes, el PR #23 trajo el estado del 02-12.
- **K-44:** dos rondas, ambas sobre la rama `k-44-integracion`.
  - Ronda 1 (`0893a91`): el revisor Opus dio CAMBIOS REQUERIDOS, sin bloqueantes. Encontró 4 problemas importantes: el visor PDF y el de texto no se cerraban al cambiar de vista, tablas muy anchas y líneas enormes en código.
  - Ronda 2 (`b03d910`): se corrigieron los 4 importantes y 6 de los menores. El coordinador autorizó agregar `cerrar()` a VisorPdfViewModel y `cerrarArchivo()` a VisorViewModel, sin otros cambios en esos archivos. El coordinador leyó el diff; no hubo segunda revisión de Opus.
- **Pruebas unitarias:** 396 en total (360 + 36 de K44), 385 ejecutadas, 0 fallos, 11 saltadas. Las corrió el coordinador.
- **Pruebas instrumentadas:** 13 de 13 OK en el Medium Phone API 37 (las corrió Camilo; el coordinador leyó el XML). K13: 2, K14: 3, K44: 4, K45: 3, más la de ejemplo.
- **PDF de K-45, revisión visual:** cumple los 8 puntos (N0, Camilo, 03-12).
- **Prueba manual de K-44 en el emulador** (N0, Camilo, 06-12):
  - Funcionaron TXT (sin cambios), PDF, DOCX (las 3 conversiones, con el aviso de fidelidad y la franja de avisos), HTML, CSV, JSON y MD.
  - Funcionaron la rotación, los cambios rápidos de archivo y abrir desde la app Archivos. El original conserva su tamaño y su fecha.
  - **ODT sin probar a mano (limitación del entorno de prueba):**
    - El archivo `muestra_visor.odt` (2462 bytes) está en `/sdcard/Download`, y MediaStore lo registra con `application/vnd.oasis.opendocument.text`. El coordinador lo comprobó con `adb shell ls` y `content query`.
    - Aun así, el explorador del emulador no lo muestra. Camilo probó refrescar, reiniciar el emulador y volver a copiarlo (N0, 06-12). No se conoce la causa y no se atribuye a la app.
    - Evidencia que sí existe: el lector ODT pasa en el emulador (K14_android_odt_encabezadoSpanListaTablaEnlaceYEspacios). El enrutado ODT → bloques y las conversiones ODT → TXT, MD y PDF pasan en pruebas unitarias (K44_*). Falta ver el ODT en la pantalla de la app.
    - Pendiente: probarlo en el Redmi, o sacar el ODT del corpus si no se consigue.
- **Formatos visibles en la app:** 8 de 9 (TXT, MD, HTML, CSV, JSON, DOCX, ODT y PDF). Falta RTF (K-43).
- **Conversiones visibles en la app:**
  - DOCX y ODT a TXT, MD o PDF.
  - HTML, CSV y JSON a TXT o MD.
  - MD a TXT.
- **Seguimiento nuevo:**
  - Si se cambia de archivo justo cuando un PDF termina de abrirse, el renderizador puede quedar abierto hasta el próximo PDF. El caso ya existía en K-13.
  - Un párrafo gigante de una sola línea no se trocea; solo se trocea el código.

## Estado de main al 02-12, 23:30 (verificado por el coordinador)
- main = `536bf9e`. PR #15 a #22 fusionados con merge commit y CI verde (N0: Camilo; la ascendencia la verificó el coordinador con git).
- **PR #20:** GitHub mostró conflictos por bases cruzadas (K-41 nació de una versión intermedia de K-03). Se resolvió integrando main en K-41 (`c729d77`) y K-41 en K-42 (`bb07bde`).
- **Pruebas unitarias en main:** 360 en total (= 170 + 3 + 64 + 18 + 39 + 27 + 25 + 14), 349 ejecutadas, 0 fallos, 11 saltadas. assembleDebug OK.
- **Pruebas instrumentadas en el emulador** Medium Phone API 37 (corridas por Camilo; XML leído por el coordinador): 9 de 9 OK. K13: 2, K14: 3, K45: 3, más la de ejemplo.
  - Laguna: la prueba de XXE con BOM UTF-8 solo existe en JVM; el emulador corre el caso sin BOM.
- **PDF de K-45** extraído con `am instrument`, porque `connectedDebugAndroidTest` desinstala la app y borra el archivo. Falta la revisión visual de Camilo.
- **Núcleo: 5 de 7 con evidencia** (se suma RF-16 por K-16r en main). RF-07 sigue pendiente de la prueba manual de búsqueda. RF-05 recortado.
- **Formatos con lector en core y en main:** DOCX, ODT, HTML, CSV, JSON y MD, además de TXT (K-04b) y PDF (K-13, visor). RTF sin lector (K-43 en espera).
- **Conversiones:** escritores TXT y MD, y generador PDF. **Nada de esto se ve todavía en la app: falta K-44.**

## Avance 02-12 (D1 y D2 adelantados)
Verificación del coordinador en cada rama: suite completa ejecutada por él, diff leído y revisor con veredicto por criterio. Nada cuenta como hecho hasta que exista el PR con CI verde.

| Tarjeta | Rama @ commit | Pruebas (total / saltadas / fallos) | Revisión | Pendiente |
|---|---|---|---|---|
| K-40 | k-40-coordinacion | solo docs | — | PR |
| K-16r | k-16r-regresion-cafe @ 7738ab1 | 173 / 11 / 0 | APROBAR | PR |
| K-03 | k-03-modelo-bloques @ 31e8749 | 234 / 11 / 0 | APROBAR (Opus, 2 rondas) | PR |
| K-13 | k-13-visor-pdf @ f2188fa | 188 / 11 / 0 | APROBAR; correcciones verificadas por el coordinador | PR + prueba instrumentada en emulador |
| K-14 | k-14-docx-odt @ 6dca422 | 254 / 11 / 0 | CAMBIOS REQUERIDOS (XXE con BOM UTF-8) → corregido y verificado | PR + prueba instrumentada |
| K-41 | k-41-csv-json-md @ 07e7c92 (incluye K-14) | 297 / 11 / 0 | APROBAR + correcciones | PR después de K-14 |
| K-45 | k-45-docx-pdf @ a8e4943 | 248 / 11 / 0 | APROBAR + correcciones (tope de 500 páginas, bloques de 200k caracteres) | PR + prueba instrumentada + revisión visual del PDF |
| K-42 | k-42-html @ 89eb116 (sobre K-41) | 322 / 11 / 0 | APROBAR (estrés: 1M de etiquetas en menos de 1,3 s) | PR después de K-41 |

**Orden de fusión:** K-40 → K-16r → K-03 → K-13 → K-14 → K-41 → K-42 → K-45.

**Seguimiento (después de K-44):**
- Tope global de elementos anidados (ítems y celdas) en todos los lectores; hoy maxBloques solo cuenta el primer nivel y el OOM se devuelve como error.
- En HTML: texto del head tras un script, y comentarios vacíos `<!-->`.
- En MD: estilos pegados dentro de una palabra.

**K-43 (RTF):** en espera. Es la primera en recortarse; se lanza solo si K-44 avanza.

**Incidente:** K-14 y K-41 declararon el mismo `protegido` en el mismo paquete; habría roto main al fusionar. Se resolvió integrando K-14 en K-41.
**Regla nueva:** si dos tarjetas en paralelo escriben en el mismo paquete, el encargo fija los nombres compartidos y la segunda rama parte de la primera.

**Pendientes conocidos para K-44:**
- MD de más de 1 MB → texto plano (5 MB tardan unos 3 s en analizarse).
- El aviso de fidelidad de Word a PDF.

## Estado por tarjeta (antes del cambio de alcance)
| Tarjeta | Estado verificado en main | Evidencia / pendientes |
|---|---|---|
| K-01, K-02, K-04a, K-08, K-33, K-34 | En main | Informes N1. K-04a sin revisión N2. |
| K-04c | En main (PR #1) | N1. |
| K-04b | En main (PR #4) | espresso 3.5.1 → 3.7.0 sin aprobación registrada (solo androidTest). Falta la medición de PSS. |
| K-05 + K-05b | En main (PR #2, #6) | Falta la nota de K-05b en docs/K-05.md. |
| K-09 + K-09b | En main (PR #3, #11) | Deberá ampliarse si se aprueban librerías (K-09c). |
| K-15 + K-15b | En main (PR #8, #12) | El código pasa `muestraTruncada`. Falta la prueba con `43 61 66 E9` (K-16r). |
| K-18 | En main (PR #9) | 75 pruebas. Sin cambios en core/ existente ni en Gradle. |
| K-17a, K-17b | En main (PR #7, #10) | Sin informe escrito. |
| Integración de búsqueda | En main (PR #14 "Emergencia") | Sin pruebas, sin informe y sin revisión. |
| K-35 | En main (PR #13) | N1 manual. Pendientes: TalkBack y el ícono monocromático. |

## Núcleo (7 RF), contado con evidencia
- 4 de 7 con evidencia: RF-13, RF-04, RF-09, RF-20.
- En la app sin evidencia suficiente: RF-16 y RF-07.
- RF-05 sin empezar. **Propuesta: recortarlo** (ver el plan).

## Librerías: propuesta para aprobación (fuentes oficiales, consultadas el 02-12-2026)
| Librería | Uso | Licencia | Tamaño | Android | Recomendación |
|---|---|---|---|---|---|
| Ninguna (JDK: `java.util.zip` + SAX `javax.xml`) | DOCX, ODT | — | 0 | Sí | **Usar.** DOCX y ODT son ZIP + XML. Rechazar DOCTYPE (riesgo XXE), aplicar límites de ZIP (zip bomb). La paridad entre el parser de Android y el del JDK se comprueba con una prueba en dispositivo. |
| Ninguna (parser propio) | CSV, JSON, RTF, HTML básico | — | 0 | Sí | **Usar.** CSV RFC 4180, JSON solo para formatear, RTF solo texto y estilos básicos, HTML con un tokenizador tolerante. |
| PdfRenderer / PdfDocument (framework) | Ver PDF / generar PDF | parte de Android | 0 | API 21 / API 19 | **Usar.** PdfRenderer: descriptor buscable; con contraseña lanza SecurityException. |
| commonmark-java 0.33.0 | Leer MD con formato | BSD-2-Clause | 217 KiB, sin dependencias | minSdk 24, Java 11 | **Aprobar (opcional).** Sin ella, MD se muestra como texto plano. |
| jsoup 1.24.1 | HTML robusto | MIT | 581 KiB, sin dependencias | Requiere desugaring de NIO | **No por ahora.** El desugaring agrega `desugar_jdk_libs` y cambia el build. Parser propio primero. |
| PdfBox-Android 2.0.27.0 | PDF a TXT | Apache-2.0 | 3,1 MB + BouncyCastle 1.72 (3 artefactos) | "API 19+" | **No aprobar esta semana.** Última versión de 2023-01; manifest y PDFTextStripper no verificados (GitHub devolvió 503). |
| Apache POI | DOCX | Apache-2.0 | grande | El FAQ no menciona Android; 6.x exige Java 17 | **Rechazar.** |

## Tarjetas nuevas propuestas (archivos sin superposición, salvo K-44)
| ID | Contenido | Archivos | Depende de |
|---|---|---|---|
| K-03 | Modelo de bloques + EscritorTxt + EscritorMarkdown + detectarFormato | core/documento/* | — |
| K-16r | Prueba de regresión `43 61 66 E9` | DetectorTipoCodificacionTest.kt | — |
| K-41 | Lectores CSV, JSON y MD a bloques | core/documento/lectores/{Csv,Json,Md}* | K-03 |
| K-14 | Lectores DOCX y ODT (ZIP + SAX, límites, rechazo de DOCTYPE) | core/documento/lectores/{Docx,Odt,ZipSeguro}* | K-03 |
| K-13 | Visor PDF con PdfRenderer (pantalla propia, sin tocar MainActivity) | ui/VisorPdf.kt, android/RenderizadorPdf.kt | — |
| K-42 | Lector HTML (tokenizador propio) | core/documento/lectores/Html* | K-03 |
| K-43 | Lector RTF | core/documento/lectores/Rtf* | K-03 |
| K-45 | DOCX a PDF con PdfDocument + aviso de fidelidad | android/GeneradorPdf.kt | K-03 |
| K-44 | Integración: abrir según tipo, vista de bloques, menú Convertir, guardar con SAF | MainActivity.kt, VisorViewModel.kt, ui/VistaBloques.kt | K-03, K-13, K-41, K-14 |
| K-40 | Documentos (nota K-05b, espresso, este archivo) | docs/ | — (la hace el coordinador) |

## Regla de evidencia para toda tarjeta
- Rama propia y PR a main con CI verde.
- Pruebas con el ID de la tarjeta.
- Informe del implementador con el conteo de pruebas.
- Veredicto del revisor por criterio.
- Verificación del coordinador: ejecuta las pruebas y lee el diff.
- Parte humana con captura si toca la UI.
- Sin todo esto, la tarjeta no se marca como hecha.

## Plan 03-12 → 08-12 (APROBADO 02-12; D1 se adelanta al 02-12)
Ver la respuesta del coordinador del 02-12 para el detalle y las cifras. Resumen:
- **D1, 03-12:** K-03 + K-16r. Parte humana: medir PSS y probar la búsqueda.
- **D2, 04-12:** K-41, K-14 y K-13 (3 agentes en paralelo).
- **D3, 05-12:** K-42 y K-45. Correcciones de D2.
- **D4, 06-12:** K-44 (un solo agente; MainActivity). K-43 si va en tiempo.
- **D5, 07-12:** correcciones y parte humana con el corpus de 9 formatos en el emulador y en el Redmi.
- **D6, 08-12:** congelar: informe, capturas, K-09c y trazabilidad.
- **Orden de recorte si hay retraso:** RF-05 (ya recortado) → K-43 RTF → K-42 HTML → ODT dentro de K-14.

## Entorno
- Camilo: Windows, PowerShell, GitHub Desktop (git fuera del PATH) y emulador Medium Phone API 37. El corpus está fuera del repo.
- Kevin: Redmi Note 15 Pro+ (API 36).
- Agentes: `.claude/agents/implementador.md` (Sonnet) y `.claude/agents/revisor.md` (Sonnet; Opus para K-03 y K-44). Aprobados el 02-12.
