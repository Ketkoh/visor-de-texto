# Inventario de licencias y dependencias de terceros (K-09 / K-09b / K-09c)

> **Aviso importante:** Este documento **no constituye asesoría legal**. Es un inventario técnico de **reducción de riesgo** para verificar la trazabilidad y compatibilidad de los componentes de terceros utilizados en **Visor de Texto** respecto a la licencia del proyecto (**GNU Affero General Public License v3.0 — `AGPL-3.0`**).

Estado verificado en K-09c sobre `main` en el commit `5987e77` (20-12-2026). Las versiones salen de `.\gradlew.bat :app:dependencies --configuration <conf> --no-daemon`.

---

## Tabla de artefactos y licencias

- **Artefactos distintos resueltos por Gradle:** **131** = `104` en `releaseRuntimeClasspath` (alcance `app`, es lo que se distribuye) + `9` adicionales en `debugUnitTestRuntimeClasspath` (alcance `pruebas`; incluye `7` de depuración que ya están en `debugRuntimeClasspath` y no van en `release`) + `18` adicionales en `debugAndroidTestRuntimeClasspath` (alcance `pruebas`). Comprobación: 104 + 9 + 18 = 131.
- **Plugins de construcción declarados en Gradle (`libs.versions.toml` / `settings.gradle.kts`):** **3** (alcance `construcción`).
- **Total de filas en esta tabla:** **134** = 131 artefactos + 3 plugins. Los recursos no-código de la sección (b) **no** se cuentan como filas de esta tabla.
- **Filas condicionales:** **0**.
- **Por confianza:** `alta` 12, `media` 122, `baja` 0 (12 + 122 = 134). **Por alcance:** `app` 104, `pruebas` 27, `construcción` 3 (104 + 27 + 3 = 134).
- Nota: en AGP 9 no existe la configuración `testRuntimeClasspath`; el equivalente de pruebas unitarias es `debugUnitTestRuntimeClasspath` (y `releaseUnitTestRuntimeClasspath`, no consultada).

| Artefacto (grupo:nombre) | Versión | Alcance | Licencia (identificador SPDX) | Compatibilidad con AGPL-3.0 | Confianza | Fuente |
| --- | --- | --- | --- | --- | --- | --- |
| `androidx.activity:activity` | `1.8.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.activity:activity-compose` | `1.8.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.activity:activity-ktx` | `1.8.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.annotation:annotation` | `1.9.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.annotation:annotation-experimental` | `1.4.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.annotation:annotation-jvm` | `1.9.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.arch.core:core-common` | `2.2.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.arch.core:core-runtime` | `2.2.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.autofill:autofill` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.collection:collection` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.collection:collection-jvm` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.collection:collection-ktx` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose:compose-bom` | `2026.02.01` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.animation:animation` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.animation:animation-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.animation:animation-core` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.animation:animation-core-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.foundation:foundation` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.foundation:foundation-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.foundation:foundation-layout` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.foundation:foundation-layout-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.material:material-ripple` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.material:material-ripple-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.material3:material3` | `1.4.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.material3:material3-android` | `1.4.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-annotation` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-annotation-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-retain` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-retain-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-saveable` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.runtime:runtime-saveable-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-geometry` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-geometry-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-graphics` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-graphics-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-text` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-text-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling-preview` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling-preview-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-unit` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-unit-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-util` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-util-android` | `1.10.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.concurrent:concurrent-futures` | `1.1.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.core:core` | `1.16.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.core:core-ktx` | `1.16.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.core:core-viewtree` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.customview:customview-poolingcontainer` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.documentfile:documentfile` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.dynamicanimation:dynamicanimation` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.emoji2:emoji2` | `1.4.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.graphics:graphics-path` | `1.0.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.interpolator:interpolator` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.legacy:legacy-support-core-utils` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-common` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-common-java8` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-common-jvm` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-livedata` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-livedata-core` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-livedata-core-ktx` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-process` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime-android` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime-compose-android` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-runtime-ktx-android` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-viewmodel` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-viewmodel-android` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-viewmodel-ktx` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-android` | `2.9.4` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.loader:loader` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.localbroadcastmanager:localbroadcastmanager` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.print:print` | `1.0.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.profileinstaller:profileinstaller` | `1.4.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.savedstate:savedstate` | `1.3.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.savedstate:savedstate-android` | `1.3.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.savedstate:savedstate-compose` | `1.3.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.savedstate:savedstate-compose-android` | `1.3.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.savedstate:savedstate-ktx` | `1.3.2` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.startup:startup-runtime` | `1.1.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.tracing:tracing` | `1.2.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.transition:transition` | `1.6.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.versionedparcelable:versionedparcelable` | `1.1.1` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.window:window` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.window:window-core` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `androidx.window:window-core-android` | `1.5.0` | app | `Apache-2.0` | compatible | media | Familia AndroidX (sin leer POM individual) |
| `com.google.guava:listenablefuture` | `1.0` | app | `Apache-2.0` | compatible | alta | POM de com.google.guava:listenablefuture:1.0 (Maven Central) |
| `org.commonmark:commonmark` | `0.33.0` | app | `BSD-2-Clause` | compatible | alta | POM de org.commonmark:commonmark:0.33.0 leído en el caché de Gradle (`<license><name>BSD-2-Clause</name>`; igual en `commonmark-parent-0.33.0.pom`) |
| `org.jetbrains:annotations` | `23.0.0` | app | `Apache-2.0` | compatible | alta | POM de org.jetbrains:annotations:23.0.0 (Maven Central) |
| `org.jetbrains.kotlin:kotlin-stdlib` | `2.2.10` | app | `Apache-2.0` | compatible | alta | POM de org.jetbrains.kotlin:kotlin-stdlib:2.2.10 (Maven Central) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.9.0` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-bom` | `1.9.0` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | `1.9.0` | app | `Apache-2.0` | compatible | alta | POM de org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0 (Maven Central) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm` | `1.9.0` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-serialization-bom` | `1.7.3` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-serialization-core` | `1.7.3` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm` | `1.7.3` | app | `Apache-2.0` | compatible | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jspecify:jspecify` | `1.0.0` | app | `Apache-2.0` | compatible | alta | POM de org.jspecify:jspecify:1.0.0 (Maven Central) |
| `androidx.compose.material:material` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.material:material-android` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-test` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-test-android` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-test-junit4` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-test-junit4-android` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-test-manifest` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling-android` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling-data` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.compose.ui:ui-tooling-data-android` | `1.10.4` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.concurrent:concurrent-futures-ktx` | `1.2.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test:core` | `1.7.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test:monitor` | `1.8.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test:runner` | `1.7.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test.espresso:espresso-core` | `3.7.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test.espresso:espresso-idling-resource` | `3.7.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test.ext:junit` | `1.1.5` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `androidx.test.services:storage` | `1.6.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia AndroidX (sin leer POM individual) |
| `com.google.code.findbugs:jsr305` | `3.0.2` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | alta | Metadatos Maven Central de com.google.code.findbugs:jsr305:3.0.2 (POM indica Apache 2.0) |
| `com.google.errorprone:error_prone_annotations` | `2.30.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | alta | POM de com.google.errorprone:error_prone_annotations:2.30.0 (Maven Central) |
| `javax.inject:javax.inject` | `1` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | alta | POM de javax.inject:javax.inject:1 (Maven Central) |
| `junit:junit` | `4.13.2` | pruebas | `EPL-1.0` | no se distribuye (solo pruebas/construcción) | alta | POM de junit:junit:4.13.2 (Maven Central) |
| `org.hamcrest:hamcrest-core` | `1.3` | pruebas | `BSD-3-Clause` | no se distribuye (solo pruebas/construcción) | alta | POM de org.hamcrest:hamcrest-core:1.3 (Maven Central / hamcrest-parent:1.3) |
| `org.hamcrest:hamcrest-library` | `1.3` | pruebas | `BSD-3-Clause` | no se distribuye (solo pruebas/construcción) | alta | POM de org.hamcrest:hamcrest-library:1.3 (Maven Central / hamcrest-parent:1.3) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.9.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test-jvm` | `1.9.0` | pruebas | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia JetBrains Kotlinx (sin leer POM individual) |
| `com.android.application` | `9.5.1` | construcción | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia Android Gradle Plugin (`gradle/libs.versions.toml`) |
| `org.gradle.toolchains.foojay-resolver-convention` | `1.0.0` | construcción | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia Gradle / Foojay (`settings.gradle.kts`) |
| `org.jetbrains.kotlin.plugin.compose` | `2.2.10` | construcción | `Apache-2.0` | no se distribuye (solo pruebas/construcción) | media | Familia JetBrains Kotlin (`gradle/libs.versions.toml`) |

- **Texto de la licencia en el repositorio:** `docs/licencias/OFL-AtkinsonHyperlegible.txt` (4 444 bytes; aviso `Copyright 2020 Braille Institute of America, Inc.` y texto completo de la OFL 1.1).
- **Tabla `name` de los `.ttf` (leída byte a byte, plataforma 3 / Windows, UTF-16BE; los dos archivos dan lo mismo):**
    - ID 0 (aviso de copyright): `Copyright 2020 Braille Institute of America, Inc.`
    - ID 13 (descripción de la licencia): `This Font Software is licensed under the SIL Open Font License, Version 1.1. This license is available with a FAQ at: https://scripts.sil.org/OFL`
    - ID 14 (URL de la licencia): `https://scripts.sil.org/OFL`
    - Resultado: **ambos archivos llevan el aviso de copyright y la licencia (nombre y URL, no el texto completo) en su propia tabla `name`.** La cadena `SIL Open Font License` aparece en UTF-16BE en los dos archivos.
- **Texto completo dentro del APK (agregado por el coordinador en K-09c):** `app/src/main/assets/licencias/OFL-AtkinsonHyperlegible.txt` (copia idéntica del archivo de `docs/licencias/`) y `app/src/main/assets/licencias/AGPL-3.0.txt` (copia idéntica de `LICENSE`). Así cada copia del APK lleva la licencia completa de la fuente y la del proyecto, además del aviso y la URL que ya traen los `.ttf`. Desde K-51 la pantalla "Acerca de" los muestra (ver el punto siguiente). Esto es reducción de riesgo, no una conclusión legal.
- **Assets nuevos de K-51 (textos completos de terceros, pantalla "Acerca de"):** `app/src/main/assets/licencias/commonmark-BSD-2-Clause.txt` (1 300 bytes; copia exacta de `META-INF/LICENSE.txt` dentro de `commonmark-0.33.0.jar` del caché local de Gradle, con el aviso `Copyright (c) 2015, Atlassian Pty Ltd`) y `app/src/main/assets/licencias/Apache-2.0.txt` (11 358 bytes; copia de `plugins/Kotlin/kotlinc/license/LICENSE.txt` de la instalación local de Android Studio, texto estándar de Apache License 2.0). La licencia Apache-2.0 cubre AndroidX, Jetpack Compose y Kotlin. La pantalla "Acerca de" (`ui/AcercaDe.kt`, accesible desde la pantalla de inicio) muestra los 4 textos de `assets/licencias/` (AGPL-3.0, OFL de Atkinson, BSD-2-Clause de commonmark-java y Apache-2.0), cada uno con su botón "Ver licencia". Esto es reducción de riesgo, no una conclusión legal.
- Los `.ttf` son los archivos tal como aparecen en `main`; no se comparó su hash con la distribución oficial.

### Íconos y logo de la aplicación (inspeccionados en K-09c; reemplazados en K-53)

- **Origen (K-53):** ilustraciones generadas con IA (ChatGPT y Gemini) por el equipo, a pedido de Camilo. Los originales están en `arte/fuentes/` (7 PNG: `gafas_crema`, `silueta`, `fondo_cafe` y `logo_cafe|claro|oscuro|negro`) y no van dentro del APK. Licencia: la del proyecto, `AGPL-3.0`. Confianza `media`: los términos de cada servicio no reclaman la propiedad del resultado, pero la protección por derechos de autor de imágenes generadas por IA no está resuelta en todas las jurisdicciones. No contienen marcas ni obras de terceros reconocibles.
- **Recursos derivados (generados con `arte/generar_iconos.ps1`, solo System.Drawing de Windows):** capas del ícono adaptativo en `res/drawable-nodpi/ic_launcher_{background,foreground,monochrome}.png` (432×432), íconos para Android 7.0/7.1 en `res/mipmap-{m,h,xh,xxh,xxx}hdpi/ic_launcher{,_round}.png` (48 a 192 px) y logos por tema en `res/drawable-nodpi/logo_gafas_{cafe,claro,oscuro,negro}.png` (512 px de ancho).
- **Definiciones adaptativas:** `res/mipmap-anydpi-v26/ic_launcher.xml` e `ic_launcher_round.xml` (fondo, primer plano y capa monocromática apuntando a las tres capas PNG). Propias del proyecto.
- **Retirados:** los vectores de K-35 y K-52 (`res/drawable/ic_launcher_*.xml`, `res/mipmap-anydpi/`) y los 10 `.webp` de la plantilla de Android Studio (retirados en K-52).
- **Otros recursos de `res/`:** `values/colors.xml`, `values/strings.xml`, `values/themes.xml`, `xml/backup_rules.xml` y `xml/data_extraction_rules.xml` son configuración/texto del proyecto (sin terceros). Fuera de `res/`, `app/src/main` solo contiene `AndroidManifest.xml`, `keepRules/rules.keep` y código `.kt`.
- **Imágenes y multimedia de terceros:** ninguna encontrada en `app/src/main/res`. No hay Material Icons como archivos ni dependencia `material-icons-*` (no aparece en `releaseRuntimeClasspath`).

---

## (c) Filas con confianza media, baja o REVISAR

- **Filas con `REVISAR`:** Ninguna (0). Ninguna dependencia de `releaseRuntimeClasspath` tiene licencia incompatible o desconocida.
- **Filas con confianza `baja`:** Ninguna (0).
- **Filas con confianza `media` (122 filas — licencia conocida de la familia AndroidX / JetBrains / Gradle sin leer el archivo POM individual de cada artefacto):**
    1. `androidx.activity:activity` (`1.8.2`) — `Apache-2.0`
    2. `androidx.activity:activity-compose` (`1.8.2`) — `Apache-2.0`
    3. `androidx.activity:activity-ktx` (`1.8.2`) — `Apache-2.0`
    4. `androidx.annotation:annotation` (`1.9.1`) — `Apache-2.0`
    5. `androidx.annotation:annotation-experimental` (`1.4.1`) — `Apache-2.0`
    6. `androidx.annotation:annotation-jvm` (`1.9.1`) — `Apache-2.0`
    7. `androidx.arch.core:core-common` (`2.2.0`) — `Apache-2.0`
    8. `androidx.arch.core:core-runtime` (`2.2.0`) — `Apache-2.0`
    9. `androidx.autofill:autofill` (`1.0.0`) — `Apache-2.0`
    10. `androidx.collection:collection` (`1.5.0`) — `Apache-2.0`
    11. `androidx.collection:collection-jvm` (`1.5.0`) — `Apache-2.0`
    12. `androidx.collection:collection-ktx` (`1.5.0`) — `Apache-2.0`
    13. `androidx.compose:compose-bom` (`2026.02.01`) — `Apache-2.0`
    14. `androidx.compose.animation:animation` (`1.10.4`) — `Apache-2.0`
    15. `androidx.compose.animation:animation-android` (`1.10.4`) — `Apache-2.0`
    16. `androidx.compose.animation:animation-core` (`1.10.4`) — `Apache-2.0`
    17. `androidx.compose.animation:animation-core-android` (`1.10.4`) — `Apache-2.0`
    18. `androidx.compose.foundation:foundation` (`1.10.4`) — `Apache-2.0`
    19. `androidx.compose.foundation:foundation-android` (`1.10.4`) — `Apache-2.0`
    20. `androidx.compose.foundation:foundation-layout` (`1.10.4`) — `Apache-2.0`
    21. `androidx.compose.foundation:foundation-layout-android` (`1.10.4`) — `Apache-2.0`
    22. `androidx.compose.material:material-ripple` (`1.10.4`) — `Apache-2.0`
    23. `androidx.compose.material:material-ripple-android` (`1.10.4`) — `Apache-2.0`
    24. `androidx.compose.material3:material3` (`1.4.0`) — `Apache-2.0`
    25. `androidx.compose.material3:material3-android` (`1.4.0`) — `Apache-2.0`
    26. `androidx.compose.runtime:runtime` (`1.10.4`) — `Apache-2.0`
    27. `androidx.compose.runtime:runtime-android` (`1.10.4`) — `Apache-2.0`
    28. `androidx.compose.runtime:runtime-annotation` (`1.10.4`) — `Apache-2.0`
    29. `androidx.compose.runtime:runtime-annotation-android` (`1.10.4`) — `Apache-2.0`
    30. `androidx.compose.runtime:runtime-retain` (`1.10.4`) — `Apache-2.0`
    31. `androidx.compose.runtime:runtime-retain-android` (`1.10.4`) — `Apache-2.0`
    32. `androidx.compose.runtime:runtime-saveable` (`1.10.4`) — `Apache-2.0`
    33. `androidx.compose.runtime:runtime-saveable-android` (`1.10.4`) — `Apache-2.0`
    34. `androidx.compose.ui:ui` (`1.10.4`) — `Apache-2.0`
    35. `androidx.compose.ui:ui-android` (`1.10.4`) — `Apache-2.0`
    36. `androidx.compose.ui:ui-geometry` (`1.10.4`) — `Apache-2.0`
    37. `androidx.compose.ui:ui-geometry-android` (`1.10.4`) — `Apache-2.0`
    38. `androidx.compose.ui:ui-graphics` (`1.10.4`) — `Apache-2.0`
    39. `androidx.compose.ui:ui-graphics-android` (`1.10.4`) — `Apache-2.0`
    40. `androidx.compose.ui:ui-text` (`1.10.4`) — `Apache-2.0`
    41. `androidx.compose.ui:ui-text-android` (`1.10.4`) — `Apache-2.0`
    42. `androidx.compose.ui:ui-tooling-preview` (`1.10.4`) — `Apache-2.0`
    43. `androidx.compose.ui:ui-tooling-preview-android` (`1.10.4`) — `Apache-2.0`
    44. `androidx.compose.ui:ui-unit` (`1.10.4`) — `Apache-2.0`
    45. `androidx.compose.ui:ui-unit-android` (`1.10.4`) — `Apache-2.0`
    46. `androidx.compose.ui:ui-util` (`1.10.4`) — `Apache-2.0`
    47. `androidx.compose.ui:ui-util-android` (`1.10.4`) — `Apache-2.0`
    48. `androidx.concurrent:concurrent-futures` (`1.1.0`) — `Apache-2.0`
    49. `androidx.core:core` (`1.16.0`) — `Apache-2.0`
    50. `androidx.core:core-ktx` (`1.16.0`) — `Apache-2.0`
    51. `androidx.core:core-viewtree` (`1.0.0`) — `Apache-2.0`
    52. `androidx.customview:customview-poolingcontainer` (`1.0.0`) — `Apache-2.0`
    53. `androidx.documentfile:documentfile` (`1.0.0`) — `Apache-2.0`
    54. `androidx.dynamicanimation:dynamicanimation` (`1.0.0`) — `Apache-2.0`
    55. `androidx.emoji2:emoji2` (`1.4.0`) — `Apache-2.0`
    56. `androidx.graphics:graphics-path` (`1.0.1`) — `Apache-2.0`
    57. `androidx.interpolator:interpolator` (`1.0.0`) — `Apache-2.0`
    58. `androidx.legacy:legacy-support-core-utils` (`1.0.0`) — `Apache-2.0`
    59. `androidx.lifecycle:lifecycle-common` (`2.9.4`) — `Apache-2.0`
    60. `androidx.lifecycle:lifecycle-common-java8` (`2.9.4`) — `Apache-2.0`
    61. `androidx.lifecycle:lifecycle-common-jvm` (`2.9.4`) — `Apache-2.0`
    62. `androidx.lifecycle:lifecycle-livedata` (`2.9.4`) — `Apache-2.0`
    63. `androidx.lifecycle:lifecycle-livedata-core` (`2.9.4`) — `Apache-2.0`
    64. `androidx.lifecycle:lifecycle-livedata-core-ktx` (`2.9.4`) — `Apache-2.0`
    65. `androidx.lifecycle:lifecycle-process` (`2.9.4`) — `Apache-2.0`
    66. `androidx.lifecycle:lifecycle-runtime` (`2.9.4`) — `Apache-2.0`
    67. `androidx.lifecycle:lifecycle-runtime-android` (`2.9.4`) — `Apache-2.0`
    68. `androidx.lifecycle:lifecycle-runtime-compose` (`2.9.4`) — `Apache-2.0`
    69. `androidx.lifecycle:lifecycle-runtime-compose-android` (`2.9.4`) — `Apache-2.0`
    70. `androidx.lifecycle:lifecycle-runtime-ktx` (`2.9.4`) — `Apache-2.0`
    71. `androidx.lifecycle:lifecycle-runtime-ktx-android` (`2.9.4`) — `Apache-2.0`
    72. `androidx.lifecycle:lifecycle-viewmodel` (`2.9.4`) — `Apache-2.0`
    73. `androidx.lifecycle:lifecycle-viewmodel-android` (`2.9.4`) — `Apache-2.0`
    74. `androidx.lifecycle:lifecycle-viewmodel-ktx` (`2.9.4`) — `Apache-2.0`
    75. `androidx.lifecycle:lifecycle-viewmodel-savedstate` (`2.9.4`) — `Apache-2.0`
    76. `androidx.lifecycle:lifecycle-viewmodel-savedstate-android` (`2.9.4`) — `Apache-2.0`
    77. `androidx.loader:loader` (`1.0.0`) — `Apache-2.0`
    78. `androidx.localbroadcastmanager:localbroadcastmanager` (`1.0.0`) — `Apache-2.0`
    79. `androidx.print:print` (`1.0.0`) — `Apache-2.0`
    80. `androidx.profileinstaller:profileinstaller` (`1.4.0`) — `Apache-2.0`
    81. `androidx.savedstate:savedstate` (`1.3.2`) — `Apache-2.0`
    82. `androidx.savedstate:savedstate-android` (`1.3.2`) — `Apache-2.0`
    83. `androidx.savedstate:savedstate-compose` (`1.3.2`) — `Apache-2.0`
    84. `androidx.savedstate:savedstate-compose-android` (`1.3.2`) — `Apache-2.0`
    85. `androidx.savedstate:savedstate-ktx` (`1.3.2`) — `Apache-2.0`
    86. `androidx.startup:startup-runtime` (`1.1.1`) — `Apache-2.0`
    87. `androidx.tracing:tracing` (`1.2.0`) — `Apache-2.0`
    88. `androidx.transition:transition` (`1.6.0`) — `Apache-2.0`
    89. `androidx.versionedparcelable:versionedparcelable` (`1.1.1`) — `Apache-2.0`
    90. `androidx.window:window` (`1.5.0`) — `Apache-2.0`
    91. `androidx.window:window-core` (`1.5.0`) — `Apache-2.0`
    92. `androidx.window:window-core-android` (`1.5.0`) — `Apache-2.0`
    93. `org.jetbrains.kotlinx:kotlinx-coroutines-android` (`1.9.0`) — `Apache-2.0`
    94. `org.jetbrains.kotlinx:kotlinx-coroutines-bom` (`1.9.0`) — `Apache-2.0`
    95. `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm` (`1.9.0`) — `Apache-2.0`
    96. `org.jetbrains.kotlinx:kotlinx-serialization-bom` (`1.7.3`) — `Apache-2.0`
    97. `org.jetbrains.kotlinx:kotlinx-serialization-core` (`1.7.3`) — `Apache-2.0`
    98. `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm` (`1.7.3`) — `Apache-2.0`
    99. `androidx.compose.material:material` (`1.10.4`) — `Apache-2.0`
    100. `androidx.compose.material:material-android` (`1.10.4`) — `Apache-2.0`
    101. `androidx.compose.ui:ui-test` (`1.10.4`) — `Apache-2.0`
    102. `androidx.compose.ui:ui-test-android` (`1.10.4`) — `Apache-2.0`
    103. `androidx.compose.ui:ui-test-junit4` (`1.10.4`) — `Apache-2.0`
    104. `androidx.compose.ui:ui-test-junit4-android` (`1.10.4`) — `Apache-2.0`
    105. `androidx.compose.ui:ui-test-manifest` (`1.10.4`) — `Apache-2.0`
    106. `androidx.compose.ui:ui-tooling` (`1.10.4`) — `Apache-2.0`
    107. `androidx.compose.ui:ui-tooling-android` (`1.10.4`) — `Apache-2.0`
    108. `androidx.compose.ui:ui-tooling-data` (`1.10.4`) — `Apache-2.0`
    109. `androidx.compose.ui:ui-tooling-data-android` (`1.10.4`) — `Apache-2.0`
    110. `androidx.concurrent:concurrent-futures-ktx` (`1.2.0`) — `Apache-2.0`
    111. `androidx.test:core` (`1.7.0`) — `Apache-2.0`
    112. `androidx.test:monitor` (`1.8.0`) — `Apache-2.0`
    113. `androidx.test:runner` (`1.7.0`) — `Apache-2.0`
    114. `androidx.test.espresso:espresso-core` (`3.7.0`) — `Apache-2.0`
    115. `androidx.test.espresso:espresso-idling-resource` (`3.7.0`) — `Apache-2.0`
    116. `androidx.test.ext:junit` (`1.1.5`) — `Apache-2.0`
    117. `androidx.test.services:storage` (`1.6.0`) — `Apache-2.0`
    118. `org.jetbrains.kotlinx:kotlinx-coroutines-test` (`1.9.0`) — `Apache-2.0`
    119. `org.jetbrains.kotlinx:kotlinx-coroutines-test-jvm` (`1.9.0`) — `Apache-2.0`
    120. `com.android.application` (`9.5.1`) — `Apache-2.0`
    121. `org.gradle.toolchains.foojay-resolver-convention` (`1.0.0`) — `Apache-2.0`
    122. `org.jetbrains.kotlin.plugin.compose` (`2.2.10`) — `Apache-2.0`

---

## (d) Cambios respecto de K-09b

| Concepto | Filas de tabla |
| --- | --- |
| Filas en K-09b | 133 |
| Agregadas | 1 (`org.commonmark:commonmark` `0.33.0`, alcance `app`) |
| Quitadas | 0 |
| Con versión cambiada | 0 (las 130 versiones previas y las 3 de plugins coinciden con lo que Gradle resuelve hoy) |
| Con alcance cambiado | 0 |
| Filas en K-09c | 134 |

Aritmética: 133 + 1 − 0 = 134. Por otro lado, 131 artefactos distintos + 3 plugins = 134. Recursos no-código: 2 fuentes + íconos registrados en la sección (b), fuera de la tabla.

---

## (e) Compatibilidad con AGPL-3.0 y dependencias de la app distribuida

- Alcance `app` (104 filas): 103 `Apache-2.0` (compatible con GPLv3/AGPLv3) + 1 `BSD-2-Clause` (`org.commonmark:commonmark`, permisiva, compatible). Ninguna fila `REVISAR`.
- Alcance `pruebas`: `junit:junit` es `EPL-1.0` y `hamcrest-*` es `BSD-3-Clause`; solo se usan en pruebas y no se distribuyen en el APK `release`.
- Fuente Atkinson Hyperlegible: `OFL-1.1`, se distribuye con el APK si va acompañada de su licencia (ver sección (b)).

---

## (f) Supuestos

1. Las entradas marcadas con `(c)` en la salida de Gradle son restricciones de versión (*dependency constraints*) declaradas por BOMs, no artefactos resueltos adicionales.
2. Se asigna confianza `alta` a los **12** artefactos cuyos POMs fueron leídos: `listenablefuture`, `annotations`, `kotlin-stdlib`, `kotlinx-coroutines-core`, `jspecify`, `junit`, `hamcrest-core`, `hamcrest-library`, `error_prone_annotations`, `javax.inject`, `jsr305` (verificados en K-09b contra Maven Central) y `org.commonmark:commonmark` (leído en K-09c del caché local de Gradle). `com.google.code.findbugs:jsr305:3.0.2` declara `Apache 2.0` y solo está en `debugAndroidTestRuntimeClasspath`, por lo que no se distribuye.
3. Se asigna confianza `media` a los **122** artefactos restantes de familias AndroidX, JetBrains Kotlinx y plugins de Gradle bajo su licencia estándar de familia (`Apache-2.0`), sin haber leído el POM individual de cada módulo.
4. `Apache-2.0` y `BSD-2-Clause` son compatibles con la distribución del proyecto bajo `AGPL-3.0`.
5. Los artefactos con alcance `pruebas` o `construcción` no se empaquetan dentro del APK distribuido (`release`).
6. Este inventario refleja un instante; cualquier cambio en `libs.versions.toml` obliga a regenerarlo.
