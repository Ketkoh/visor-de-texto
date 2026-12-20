# Visor de Texto

Visor de Texto es un lector y convertidor de documentos para Android. Es gratuito, sin anuncios y de código abierto.

- **Sin Internet:** la app no tiene permiso de Internet ni de almacenamiento.
- **Archivos:** tú eliges cada archivo con el selector del sistema y la app solo accede a ese archivo.
- **El original nunca se modifica:** toda conversión o edición se guarda como copia donde tú elijas.

## Qué abre

| Grupo | Formatos |
|---|---|
| Texto | TXT, Markdown, CSV, JSON, XML y código fuente |
| Documentos | DOCX (con sus imágenes incrustadas), ODT, RTF y EPUB sin DRM |
| Web | HTML (vista de texto o vista de página aislada) |
| Hojas y presentaciones | XLSX, ODS, PPTX y ODP (texto y tablas) |
| PDF | PDF (páginas renderizadas por el sistema) |
| Comprimidos | ZIP (explorador de carpetas) |

## Herramientas

- **Convertir:** a TXT o Markdown, y de DOCX y ODT a PDF con formato básico.
- **Análisis de riesgo:**
  - texto camuflado;
  - enlaces engañosos;
  - scripts y macros.
- **Metadatos:** verlos y guardar una copia sin ellos.
- **Reparar caracteres** con codificación rota, por ejemplo "CafÃ©" → "Café".
- **Leer en voz alta** con la voz del sistema.
- **Editar** texto plano y guardarlo como copia, con corrector ortográfico.
- **Buscar** e **información del archivo**.
- **Ajustes de lectura:**
  - temas Café, Claro, Oscuro, Negro y Sistema;
  - fuentes, incluida Atkinson Hyperlegible;
  - tamaño de letra e interlineado.
- **Bloqueo opcional** con PIN propio de la app, o con huella en Android 9 o superior. Viene apagado.
  - El PIN se guarda como hash con sal en una base SQLite dentro del teléfono.
  - El bloqueo no cifra tus archivos.

La seguridad se describe como **reducción de riesgo**, nunca como garantía.

## Requisitos

- Android 7.0 (API 24) o superior.
- Para compilar: Android Studio con JDK 17 o superior.

## Compilar y probar

```powershell
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat clean testDebugUnitTest assembleDebug --no-daemon
.\gradlew.bat connectedDebugAndroidTest --no-daemon   # con un emulador o teléfono conectado
```

- **APK de depuración:** se genera en `app\build\outputs\apk\debug\app-debug.apk`.
- **CI de GitHub:** compila y corre las pruebas unitarias en cada PR.

## Versiones

- **`v1.0-sin-login`:** la versión sin bloqueo local.
- **`main`:** incluye el bloqueo local opcional.

## Documentación

- **Informe técnico:** [`docs/K-32-informe-tecnico.md`](docs/K-32-informe-tecnico.md).
- **Licencias de terceros:** [`docs/INVENTARIO_LICENCIAS.md`](docs/INVENTARIO_LICENCIAS.md).
- **Ícono y logo:** las imágenes originales están en `arte/`. Se regeneran con `arte/generar_iconos.ps1`, que solo funciona en Windows.

## Licencia

GNU AGPL-3.0. Ver [`LICENSE`](LICENSE). La fuente Atkinson Hyperlegible se distribuye bajo la SIL OFL-1.1 ([`docs/licencias/`](docs/licencias/)).

## Equipo

Camilo y Kevin, con asistencia de IA para la planificación, la implementación y la revisión del código.
