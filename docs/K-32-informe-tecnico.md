# K-32: Informe técnico final de Visor de Texto

- **Corte:** 20-12-2026, sobre main `5987e77` (PR #50). Entrega: 21-12-2026.
- **Equipo:** Camilo y Kevin, con asistencia de IA (coordinador, implementadores y revisores; ver la sección 7).
- **Licencia del proyecto:** GNU AGPL-3.0. Inventario de terceros en `docs/INVENTARIO_LICENCIAS.md` (K-09c: 104 artefactos en la app distribuida, 103 Apache-2.0 y 1 BSD-2-Clause; ninguno incompatible). El APK lleva los textos completos de la AGPL-3.0 y de la OFL-1.1 de la fuente en `assets/licencias/`.
- **Fuente de las cifras:** corridas de Gradle y `git` hechas por el coordinador; el detalle por ola estaba en `docs/COORDINACION.md`, retirado en la limpieza final y conservado en el historial de git (por ejemplo, en la marca `v1.0-sin-login`). Los cambios posteriores al corte están en la sección 10. Cada afirmación indica su nivel de evidencia: N0 = prueba manual informada por el equipo; N1 = pruebas automáticas con resultado en texto; N2 = revisión por otra IA con veredicto por criterio.

## 1. Qué es

Visor de Texto es un lector y convertidor de documentos comunes para Android. Es gratuito, sin anuncios y de código abierto. Funciona **sin permiso de Internet ni de almacenamiento**: el usuario elige cada archivo con el selector del sistema (SAF) y la aplicación solo accede a ese archivo. **El original nunca se modifica**: toda transformación se guarda como copia en el destino que el usuario elige.

## 2. Funciones entregadas

### 2.1 Formatos que se abren
| Grupo | Formatos | Cómo se muestra |
|---|---|---|
| Texto | TXT, MD, CSV, JSON, XML, código fuente | Texto con detección de codificación; MD con formato (commonmark); CSV como tabla; JSON con sangría; código con números de línea |
| Documentos | DOCX, ODT, RTF | Modelo de bloques propio (títulos, párrafos, listas, tablas, enlaces) |
| Web | HTML | Vista "Texto" (bloques) o vista "Página" (WebView aislado, sección 4) |
| Hojas y presentaciones | XLSX, ODS, PPTX, ODP | Texto y tablas extraídos; sin gráficos ni imágenes |
| PDF | PDF | Páginas renderizadas con `PdfRenderer` del sistema |
| Comprimidos | ZIP | Explorador de carpetas; se abre un archivo interno a la vez |

### 2.2 Herramientas
- **Convertir:** DOCX, ODT, RTF, HTML, CSV, JSON y MD a TXT o MD; DOCX y ODT a PDF con formato básico (la interfaz avisa que no hay fidelidad visual).
- **Análisis de riesgo:** texto camuflado (caracteres invisibles y mezcla de alfabetos), enlaces engañosos (texto que muestra un dominio y apunta a otro), scripts y macros, y señales del archivo. Sin hallazgos dice "No se encontraron señales de riesgo conocidas", nunca "seguro".
- **Metadatos:** ver autor, fechas, título y demás campos; guardar una copia sin metadatos (DOCX, ODT, XLSX, PPTX y equivalentes). En RTF y PDF solo se pueden ver.
- **Reparar caracteres:** corrige texto con codificación rota ("CafÃ©" → "Café") en una copia o en la vista, con deshacer.
- **Leer en voz alta:** narrador con el motor TTS del sistema.
- **Editar y guardar una copia:** edición mínima de texto plano con revisión ortográfica del corrector instalado en el sistema.
- **Buscar e ir a línea**, **Información del archivo** (tamaño, codificación, saltos de línea), **Información detallada** (ayuda por herramienta).
- **ZIP:** explorador con migas de pan, búsqueda en la carpeta, observaciones por archivo (por ejemplo, cifrado), abrir un archivo interno y **Guardar copia del archivo**.
- **Interfaz:** inicio con recientes, barras que se ocultan con un toque, temas Café, Claro, Oscuro, Negro y Sistema; fuentes, incluida Atkinson Hyperlegible (OFL-1.1); tamaño de letra e interlineado; lectura biónica.

### 2.3 Requerimientos funcionales y evidencia
El nombre de cada RF se resume a partir del código y de la bitácora de coordinación (en el historial de git); la tabla original de requerimientos no está en el repositorio.

| RF | Función | Grupo | Evidencia |
|---|---|---|---|
| RF-13 | Abrir desde otras aplicaciones | Núcleo | N1 + N0 (06-12, abrir desde Archivos) |
| RF-04 | Lectura eficiente de archivos grandes | Núcleo | N1 + N0 (K-04b: archivo de 1 GB) |
| RF-09 | Ajustes de lectura | Núcleo | N1 + N0 |
| RF-20 | Información del archivo | Núcleo | N1 + N0 |
| RF-16 | Detección de tipo y codificación | Núcleo | N1 (incluye regresión `43 61 66 E9`) |
| RF-07 | Búsqueda | Núcleo | N1 + N0 (07-12) |
| RF-05 | Análisis de riesgo (reducido) | Núcleo | N1 + N2 + N0 (07-12) |
| RF-10, RF-12, RF-21 | Texto camuflado, enlaces, scripts y macros | Ampliación | N1 + N2; conteos confirmados en N0 (07-12) |
| RF-11 | Reparar caracteres | Ampliación | N1 + N2 + N0 (09-12) |
| RF-01 | Narrador | Ampliación | N1 + N2 + N0 (09-12, voz del emulador) |
| RF-02 | Metadatos | Ampliación | N1 + N2 + N0 (09-12) |
| RF-08 | ZIP | Ampliación | N1 + N2; N0 de la lista en ola 1; explorador en prueba manual (20-12) |
| RF-14 | Hojas y presentaciones | Ampliación | N1 + N2 + N0 (06-12) |
| RF-19 | Edición mínima | Ampliación | N1 + N2 + N0 (emulador) |
| RF-18 | Ortografía | Ampliación | N1 + N2; **falta el teléfono**: el teclado del emulador no trae diccionarios |

**Núcleo: 7 de 7 con evidencia.** Ampliación: 10 RF en la app; RF-18 sin prueba manual en un teléfono real.

## 3. Arquitectura

- **Stack:** Kotlin 2.2.10, Jetpack Compose (BOM 2026.02.01) con Material 3, AGP 9.5.1. `minSdk` 24 (Android 7.0), `targetSdk` 37.
- **Única dependencia de terceros en la app:** `org.commonmark:commonmark` 0.33.0 (BSD-2-Clause), para Markdown. El resto es AndroidX y la biblioteca estándar de Kotlin y Java. DOCX, ODT, XLSX, RTF, HTML, CSV y JSON se leen con parsers propios sobre `java.util.zip` y SAX.
- **Capas:**
  | Paquete | Archivos | Líneas | Contenido |
  |---|---|---|---|
  | `core/` | 66 | 12 953 | Lógica pura sin `android.*`: lectores, modelo de bloques, escritores, análisis, metadatos, reparación, edición, ortografía, ZIP, preparación de HTML |
  | `android/` | 14 | 1 927 | Puentes con el sistema: SAF, PdfRenderer, PdfDocument, TTS, corrector, WebView, caché del ZIP |
  | `ui/` | 26 | 4 413 | Pantallas y componentes Compose |
  | raíz | 10 | 4 630 | `MainActivity` y ViewModels |
  | **Total** | **116** | **23 923** | |
- **Modelo intermedio de bloques** (K-03): todos los lectores de documentos producen la misma lista de bloques. Una sola vista y unos mismos escritores (TXT, MD, PDF) sirven para todos los formatos.
- **Escrituras:** todas pasan por `DestinoSaf.abrirSalidaSegura`. Esa función compara el archivo físico de destino con el de origen (`st_dev`/`st_ino`) antes de escribir, para no sobrescribir el original aunque el usuario lo elija como destino.

## 4. Reducción de riesgo
La aplicación reduce riesgos; no garantiza seguridad absoluta.

| Riesgo | Medida |
|---|---|
| Fuga de datos | Sin permiso `INTERNET` ni de almacenamiento; `allowBackup="false"`. Recientes y nombres de archivo excluidos de las copias del sistema |
| XXE en XML, DOCX y ODT | Parser SAX con DOCTYPE rechazado |
| Bombas ZIP | Topes de tamaño y de razón de compresión; extracción por el offset del directorio central, verificando nombre, método, CRC y tamaño |
| Salida de carpeta en ZIP (`../`) | Los archivos se extraen con nombre aleatorio (UUID) en `cacheDir`; solo extensiones permitidas; tope de 20 MiB por archivo y 100 MiB de caché; un solo nivel de anidación |
| HTML activo | WebView sin JavaScript, sin acceso a archivos ni a `content://`, cargas de red bloqueadas, CSP antepuesta, `<meta http-equiv>` y `<base>` neutralizados. Los enlaces solo salen con un toque del usuario y tras un diálogo |
| Otra app pide mostrar archivos privados | Se rechaza todo `file://` externo y todo `content://` de la propia app (corregido en la ola 6, ver la sección 6) |
| Entradas hostiles | Topes de tamaño y de cantidad de elementos en los lectores; análisis sin expresiones regulares cuadráticas; probado con entradas de hasta 8 MiB |

## 5. Pruebas

| Tipo | Resultado | Cómo se obtuvo |
|---|---|---|
| Unitarias (JVM) | **948 en total: 937 ejecutadas, 0 fallos, 11 saltadas** | Corrida limpia del coordinador (`clean testDebugUnitTest --rerun-tasks`) sobre el contenido idéntico a main. Las 11 saltadas necesitan un corpus externo (`VISOR_CORPUS`) |
| Instrumentadas (emulador API 37) | **120, 0 fallos** | Implementador y revisor, por separado, sobre la rama final de la ola 6 |
| CI de GitHub | Verde en cada PR | Compila y corre las pruebas unitarias |
| Manuales | Ver la sección 2.3 | Camilo en el emulador; teléfono pendiente para RF-18 |

- **Código de pruebas:** 63 archivos y 11 384 líneas de pruebas unitarias; 18 archivos instrumentados. Cada prueba lleva el ID de su tarjeta (`K49_...`, `KOla6_...`).
- **Crecimiento:** 170 pruebas el 02-12, 396 el 06-12, 519 en la ola 1, 645 en la ola 2, 720 en la ola 3, 805 en la ola 4, 876 en la ola 5 y 948 en la ola 6.

## 6. Proceso y hallazgos de las revisiones

- **Trabajo por tarjetas** (K-xx), cada una en su rama, con PR a main y CI verde (PR #1 a #50).
- **Revisión por otra IA** (N2) en modo atacante, con sondas compiladas contra el código. Hallazgos reales corregidos antes de fusionar, entre otros:
  - **Ola 6:** otra aplicación podía hacer que el visor mostrara archivos privados de la propia app con un `VIEW file://`. El fallo existía en main desde antes; se corrigió y se rechazaron 11 variantes del ataque.
  - **ZIP (K-49):** el índice mostraba "a.txt" y se podía abrir otro contenido. Se corrigió extrayendo por el offset verificado.
  - **HTML (K-50):** la CSP se podía anular con un `<head>` escrito dentro de un comentario, y había un cierre en API 24-25.
  - **Análisis (K-22):** una expresión regular tardaba 49 s con 40 000 caracteres. Con el reemplazo sin regex, 8 MiB hostiles se analizan en 127 ms.
  - **Reparar (K-16):** dañaba texto alemán y francés correcto. Se corrigió con una lista blanca de alfabetos.
- **Incidentes de proceso y reglas que dejaron:**
  - Conflictos falsos por bases de unión cruzadas: las ramas de cada ola se entregan en cadena.
  - Choques de nombres entre ramas paralelas del mismo paquete: el encargo fija los nombres compartidos.

## 7. Uso de IA
- **Coordinador:** planifica, escribe encargos con criterios verificables, ejecuta las pruebas y lee los diffs.
- **Implementadores:** uno por tarjeta.
- **Revisores:** nunca revisan su propio código.

Las decisiones de alcance, las aprobaciones de dependencias y la aceptación final fueron del equipo humano. Ninguna tarjeta se dio por hecha sin evidencia (sección 5).

## 8. Límites conocidos
- **Formatos:**
  - PDF solo se ve (no se extrae texto; requeriría una librería no aprobada).
  - DOCX y ODT a PDF no conservan la fidelidad visual.
  - Sin estilos de DOCX (las imágenes se agregaron en K-54, sección 10), sin colores de sintaxis; "Extraer todo" del ZIP queda recortado.
  - No se admiten 7z ni RAR.
- **Vista de página HTML:**
  - no aplica el tema oscuro ni las fuentes de la app;
  - en horizontal ocupa el 49 % de la pantalla.
- **Lectura:**
  - frenar el desplazamiento con un toque no funciona en la vista PDF;
  - la búsqueda del explorador ZIP filtra solo la carpeta actual.
- **Análisis:**
  - no mira CSS ni colores de fondo;
  - el dominio registrable se calcula sin la lista de sufijos públicos;
  - no descomprime los flujos internos de un PDF.
- **Metadatos:** no se quitan comentarios, cambios con autor ni datos de imágenes (solo se avisa).
- **Edición:**
  - la copia se guarda siempre en UTF-8;
  - un TXT de 1 MiB tarda unos 2 s en cargarse en el editor.
- **Calidad:** lint tiene 2 errores previos (`MainActivity.kt:339`, `XmlSeguro.kt:110`) y la CI no corre lint.
- **Pruebas pendientes:**
  - ortografía real (RF-18) y narrador con voz en español en un teléfono;
  - ODT abierto a mano en la app (el explorador del emulador no lo mostró; el lector pasa en el emulador).

## 9. Cómo reproducir
```powershell
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat clean testDebugUnitTest assembleDebug --no-daemon --rerun-tasks
.\gradlew.bat connectedDebugAndroidTest --no-daemon   # con un emulador encendido
```
- **Resultados de las unitarias:** `app\build\test-results\testDebugUnitTest\*.xml`.
- **APK de depuración:** `app\build\outputs\apk\debug\app-debug.apk`.

## 10. Cambios después del corte (20-12-2026, K-51 a K-56)
Las secciones 1 a 9 describen main en `5987e77`. Después se fusionaron estas tarjetas, cada una con revisión N2 de otra IA y correcciones aplicadas antes del PR:

| Tarjeta | PR | Cambio |
|---|---|---|
| K-51, K-52 | #53, #54 | Pantalla "Acerca de" y pulido visual (ayuda compacta, glifos, animaciones) |
| K-53 | #55 | Ícono y logo hechos con las ilustraciones del equipo; el logo cambia con el tema |
| K-54 | #56 | Imágenes incrustadas de DOCX visibles (PNG, JPEG, GIF, BMP, WebP), con topes de tamaño; las imágenes externas nunca se cargan |
| K-55 | #57 | Lectura de EPUB 2 y 3 sin DRM, con imágenes internas; conversión a TXT y MD |
| K-56 | #58 | Bloqueo local opcional y apagado por defecto: PIN propio (hash PBKDF2 con sal), huella en Android 9 o superior, base SQLite del sistema con registro de accesos |

- **Versiones:** la marca `v1.0-sin-login` apunta a main con K-55 (sin bloqueo). main incluye K-56.
- **Permisos:** K-56 agrega `USE_BIOMETRIC` (permiso normal, sin diálogo, solo para la huella). La app sigue sin `INTERNET` y sin permisos de almacenamiento.
- **Pruebas sobre K-56 (N1, corridas del coordinador):** unitarias 1119 en total = 1108 ejecutadas + 11 saltadas, 0 fallos; instrumentadas 169 en el emulador, 0 fallos.
- **Prueba manual (N0, 20-12):** imágenes de DOCX y EPUB vistas en el emulador, incluidos informes propios del equipo con imágenes.
- **Límites nuevos:** el bloqueo no cifra los archivos; con root, un PIN de 4 a 8 dígitos puede adivinarse por fuerza bruta; olvidar el PIN obliga a borrar los datos de la app. DOCX a PDF, ODT y PPTX siguen sin imágenes; EPUB sin paginación, índice navegable ni estilos.
