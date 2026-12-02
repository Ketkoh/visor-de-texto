# COORDINACION.md: estado del proyecto (corte 01-12-2026)

Fuente: informes por tarjeta entregados por Camilo y Kevin. NADA de esto está re-verificado en el repo todavía: la primera tarea del coordinador es contrastarlo con git y con ./gradlew test.

## Estado por tarjeta
| Tarjeta | Estado según informes | Evidencia / reservas |
|---|---|---|
| K-01, K-02, K-04a, K-04c, K-08, K-33, K-34 | Completadas | Informes N1. K-04a sin revisión N2. |
| K-04b (lectura por ventanas, UI) | Integrada (PR #4) | Faltan: medición de memoria (PSS 1 MB vs 1 GB, criterio +30 MB), diff de gradle/libs.versions.toml del PR #4, qué archivo corrigió el salto a la línea 10.000.000. Recuento real de pruebas tras fusionar todo. |
| K-05 (detector tipo/codificación) | Integrada (PR #2) | Defecto: cola UTF-8 truncada daba UTF8 ALTA para "Café" en cp1252. |
| K-05b (corrección, parámetro muestraTruncada) | Kevin reporta terminada (21 casos, CI verde) | Verificar que esté fusionada y que no falte la nota en el informe de K-05. |
| K-09 (inventario de licencias) | Integrada (PR #3) | 109 de 116 filas con confianza media; faltan deps androidTest. Redacción "confirma compatibilidad" debe suavizarse. |
| K-09b (actualizar inventario) | Encargada a Kevin, sin confirmar | Depende de K-04b fusionada. |
| K-15 (panel Información) | Integrada (PR #8) | Regresión pendiente: archivo de 4 bytes 43 61 66 E9 debe dar WINDOWS_1252 MEDIA. Revisar que VisorViewModel pase muestraTruncada = (bytes leídos < tamaño) y que K-05b esté en main. Sin CI/stat del PR #8 en el informe. |
| K-18 (ajustes de lectura) | Integrada | 62 pruebas. Verificar que no se tocó core/ existente ni se agregaron dependencias de test (AjustesRepositorioTest). |
| K-17a (búsqueda en núcleo) | Fusionada (palabra de Camilo) | Sin informe revisado. |
| K-17b (controlador y barra de búsqueda) | Kevin/Camilo: lista; sin documentación | N0. Falta integrarla a la UI. |
| K-35 (identidad visual: tema café, logo, claro/oscuro) | Encargo emitido a la IA de Camilo con parche de integración de búsqueda | No hay informe. Estado desconocido. |
| K-03 contratos del núcleo | Pendiente | Riesgo alto; el coordinador especifica los contratos. |
| K-06, K-07 | Pendientes | K-07 (RF-05) sin descripción: definir antes de asignar. |

## Núcleo (7 RF)
Con funcionalidad en la app y evidencia: RF-13, RF-04, RF-09, RF-20. RF-16 integrado con regresión por cerrar. RF-07 con núcleo hecho e interfaz sin verificar. RF-05 sin empezar.

## Decisiones vigentes
Solo Android, Kotlin + Compose. Visor de TEXTO: no habrá PDF ni Office (K-13, K-14 fuera). Reglas del proyecto = CONTEXTO.md + arquitectura v2. RF-23 candidata (tarjeta nueva si se agrega); RF-10 posponer. Umbral: "abrir" 1 GB = primeras líneas visibles ≤ 2 × el de 1 MB; PSS(1 GB) ≤ PSS(1 MB) + 30 MB; tiempo total del índice se informa aparte (~7 s en emulador). Notion: no se actualizan tarjetas por ahora (trazabilidad al final).

## Entorno
Camilo: Windows, PowerShell, GitHub Desktop, emulador Medium Phone API 37; corpus fuera del repo (VISOR_CORPUS, VISOR_CORPUS_GRANDE). Kevin: Redmi Note 15 Pro+ (API 36). Pruebas: .\gradlew.bat clean testDebugUnitTest --no-daemon --rerun-tasks --no-build-cache.

## Plan sugerido hasta el 08-12 (recortar sin piedad)
1. Auditoría (hoy): git log/branches/PR abiertos; confirmar qué está en main; correr pruebas; cerrar los pendientes de K-04b, K-15 y K-05b.
2. Integrar y verificar K-17b + K-35 (rama aparte; no fusionar si falla regresión).
3. K-07 mínimo viable para RF-05 (definir primero qué es "básico"; reducción de riesgo, no garantía).
4. K-09b y limpieza del inventario.
5. Congelar: informe final, capturas, trazabilidad en Notion. K-03 y K-06 solo si sobra tiempo.
Meta: 6 de 7 Núcleo verificados en la app, con evidencia.