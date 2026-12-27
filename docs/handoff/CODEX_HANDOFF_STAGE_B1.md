# Codex Handoff Stage B1

## Resumen Ejecutivo

Objetivo: completar solo la Etapa B1, renombrar la marca visible a `Ancla` y agregar el fundamento Room versionado sin avanzar a repositorios funcionales, ViewModels, UI de producto, importacion/exportacion, timer, notificaciones, estadisticas, IA, sync, backend, cuentas o integraciones.

Completado: nombre visible `Ancla`, modulo `:core:database`, Room schema version `1`, base `ancla.db`, entidades Room separadas del dominio, DAO fundamentales, mappers explicitos, esquema exportado, pruebas instrumentadas en Samsung <PRIMARY_ANDROID_DEVICE>, APK debug instalado y abierto.

No completado por alcance: repositorios de dominio, casos de uso, migraciones posteriores, pantalla funcional, historial, formularios, temporizador, importacion historica, exportacion, restore, estadisticas, IA, red, cuentas y sincronizacion.

Resultado: Stage B1 queda validada tecnicamente con Room `2.7.1`, KSP `2.0.21-1.0.28`, schema v1 exportado y pruebas obligatorias pasando.

## Git Inicial

- Ruta: `<WORKSPACE_ROOT>`
- Rama: `main`
- HEAD inicial: `82d867b560deb5d6bd27d2660252eb2a30339f44`
- Working tree inicial: limpio
- Tag base: `stage-a-contract-validated`, conservado sin mover
- Tag base ref: `fd9707dac7e1bc8a684ae4af07bacce238036413`

## Git Final

- Rama: `main`
- HEAD de codigo y pruebas antes del commit documental: `6d9990a test: validate Room schema and persistence`
- Working tree final: limpio tras el commit documental, tag y verificacion final.
- Commits de Stage B1:
  - `6bcf892 chore: rename app display name to Ancla`
  - `667dc0e feat: add Room persistence foundation`
  - `6d9990a test: validate Room schema and persistence`
  - `docs: document stage B1 Room foundation`
- Tag final autorizado: `stage-b1-room-foundation-validated`
- Nota Git verificable: este archivo pertenece al commit documental; por propiedad de Git, incrustar dentro del archivo el SHA completo del commit que lo contiene cambia ese mismo SHA. El SHA final exacto se verifica con `git rev-parse HEAD` y queda apuntado por el tag anotado de cierre.

## Marca

- Nombre visible: `Ancla`
- Subtitulo tecnico en pantalla: `Arquitectura base v1`
- Identidad tecnica conservada:
  - Proyecto: `MindfulnessLocal`
  - Ruta: `<WORKSPACE_ROOT>`
  - `applicationId`: `bo.com.fdx.mindfulnesslocal`
  - Namespace app: `bo.com.fdx.mindfulnesslocal`
  - Paquetes Kotlin: `bo.com.fdx.mindfulnesslocal...`
- Archivos modificados:
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/java/bo/com/fdx/mindfulnesslocal/MainActivity.kt`
  - documentacion de README, arquitectura, decisiones, roadmap, validacion y handoff

## Room

- Modulo: `:core:database`
- Namespace: `bo.com.fdx.mindfulnesslocal.database`
- Room: `androidx.room:room-runtime:2.7.1`
- Room compiler: `androidx.room:room-compiler:2.7.1`
- KSP: `com.google.devtools.ksp:2.0.21-1.0.28`
- Room Gradle plugin: `androidx.room:2.7.1`
- Nombre de base: `ancla.db`
- Schema version: `1`
- `exportSchema`: `true`
- No se usa `fallbackToDestructiveMigration()`.
- Entidades:
  - `MeditationSessionEntity`
  - `SessionAssessmentEntity`
  - `CatalogItemEntity`
  - `SessionObservationEntity`
  - `TagEntity`
  - `SessionTagEntity`
- DAO:
  - `MeditationSessionDao`
  - `SessionAssessmentDao`
  - `CatalogItemDao`
  - `SessionObservationDao`
  - `TagDao`
  - `SessionTagDao`
  - `SessionGraphDao`
- Mappers:
  - `EntityMappers.kt`
  - `PersistentEnumMappers.kt`
  - `PersistenceMappingException`
- Indices principales:
  - `meditation_sessions`: `localDate`, `startedAt`, `status`, `techniqueId`, `deletedAt`, `(localDate, startedAt)`, `(source, sourceReference)`
  - `session_assessments`: `sessionId`, unique `(sessionId, moment)`
  - `catalog_items`: `category`, unique `(category, canonicalKey)`
  - `session_observations`: `sessionId`, `category`, `catalogItemId`
  - `tags`: unique `normalizedName`
  - `session_tags`: primary key `(sessionId, tagId)`, index `tagId`
- Foreign keys:
  - `meditation_sessions.techniqueId -> catalog_items.id ON DELETE SET NULL`
  - `session_assessments.sessionId -> meditation_sessions.id ON DELETE CASCADE`
  - `session_observations.sessionId -> meditation_sessions.id ON DELETE CASCADE`
  - `session_observations.catalogItemId -> catalog_items.id ON DELETE SET NULL`
  - `session_tags.sessionId -> meditation_sessions.id ON DELETE CASCADE`
  - `session_tags.tagId -> tags.id ON DELETE CASCADE`
- Transaccion B1:
  - `SessionGraphDao.insertSessionGraph(session, assessments, observations, tagLinks)`

## Esquema

- Ruta: `core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json`
- Version: `1`
- Identity hash: `934eb9da6ab2853319b1326cb4835751`
- Tablas: `meditation_sessions`, `session_assessments`, `catalog_items`, `session_observations`, `tags`, `session_tags`, `room_master_table`
- Validacion: el archivo exportado se copio a assets de androidTest y se verifico su presencia desde una prueba instrumentada.

## Dependencias

- Nuevas dependencias directas:
  - `androidx.room:room-runtime:2.7.1` en `:core:database`
  - `androidx.room:room-compiler:2.7.1` via KSP en `:core:database`
  - `androidx.test:core:1.6.1` en androidTest de `:core:database`
  - `androidx.test.ext:junit:1.2.1` en androidTest de `:core:database`
  - `androidx.test:runner:1.6.2` en androidTest de `:core:database`
- Alcance: Room queda encapsulado en `:core:database`; `:core:model` no tiene Room ni Android; `:app` no depende de `:core:database`.
- Impacto manifest: Room y KSP no agregaron componentes al manifest principal de la app.
- Impacto nativo: no se agregaron librerias nativas por Room. La advertencia existente de `libandroidx.graphics.path.so` permanece asociada al stack AndroidX/Compose.

## Pruebas

- `.\gradlew.bat clean`: paso, exit code `0`
- `.\gradlew.bat test`: paso, exit code `0`
- `.\gradlew.bat :core:model:test`: paso, exit code `0`
- `.\gradlew.bat :core:testing:test`: paso, exit code `0`
- `.\gradlew.bat :core:database:connectedDebugAndroidTest`: paso, exit code `0`, `8` tests en `<PRIMARY_ANDROID_DEVICE> - 14`
- `.\gradlew.bat assembleDebug`: paso, exit code `0`
- `.\gradlew.bat installDebug`: paso, exit code `0`
- Fallos corregidos durante implementacion:
  - Room `2.8.3` fallo en KSP schema processing con `AbstractMethodError` por mismatch de `kotlinx.serialization`; se bajo a Room estable `2.7.1` sin cambiar Kotlin/AGP.
  - `androidx.test:rules:1.6.2` no resolvia y no era necesario; se removio.
  - `room-testing` no se uso porque B1 no contiene migraciones; schema v1 se valida con archivo exportado en assets.
  - Una prueba de unique de catalogo se corrigio para insertar el duplicado dentro de la asercion esperada.
- Advertencia:
  - `assembleDebug`: `libandroidx.graphics.path.so` no pudo strippearse y se empaqueto tal cual.

## Dispositivo

- Dispositivo: Samsung `<PRIMARY_ANDROID_DEVICE>`
- Android: `14`
- SDK: `34`
- ADB serial: `<PRIMARY_DEVICE_SERIAL>`
- APK:
  - Package: `bo.com.fdx.mindfulnesslocal`
  - versionCode: `1`
  - versionName: `0.1.0`
  - application label: `Ancla`
  - launchable activity: `bo.com.fdx.mindfulnesslocal.MainActivity`
- Instalacion: exitosa en un dispositivo
- Apertura: `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity`
- Foreground activity: `bo.com.fdx.mindfulnesslocal/.MainActivity`
- Proceso observado: `20529:bo.com.fdx.mindfulnesslocal`
- Logcat: sin `FATAL EXCEPTION`, `AndroidRuntime`, `INSTALL_FAILED`, authority conflict, `ClassNotFoundException` ni `SQLiteException`.

## Aislamiento

- Laptop: no se instalo ni actualizo software global; no se cambio Java, Android SDK, PATH, Registro, emuladores, Docker, WSL ni caches compartidas.
- Repositorios vecinos: no se modificaron.
- Sandbox Android: base `ancla.db` queda dentro del sandbox privado de `bo.com.fdx.mindfulnesslocal`.
- CronoVoz: no se abrio, detuvo, borro, reinstalo ni modifico.
- Captura Factura: no se abrio, detuvo, borro, reinstalo ni modifico.
- Captura Factura test: no se abrio, detuvo, borro, reinstalo ni modifico.
- Inventario de paquetes antes y despues mantuvo:
  - `package:bo.com.fdx.mindfulnesslocal`
  - `package:com.example.companion_a.test`
  - `package:com.example.companion_b`
  - `package:com.example.companion_a`

## Divergencias

- Room `2.8.3` fue evaluado por ser estable y actual, pero no quedo seleccionado por fallo real de KSP/schema serialization en este entorno. Se uso Room estable `2.7.1` para evitar actualizar Kotlin, AGP o `kotlinx.serialization`.
- `room-testing` no quedo como dependencia porque no hay migracion B1 que abrir desde schema; la validacion del schema v1 se hizo con exportacion versionada y prueba instrumentada sobre asset.
- El SHA exacto del commit documental no se incrusta dentro de este archivo por la propiedad autorreferencial de los hashes Git; el tag final y `git rev-parse HEAD` son la fuente verificable.

## Riesgos

- CRITICO: ninguno identificado.
- ALTO: ninguno identificado.
- MEDIO: Room queda creado pero aun sin repositorio ni integracion funcional con UI; B2 debe decidir la frontera de acceso a datos antes de usarlo.
- BAJO: Room `2.7.1` no es la version estable mas reciente, elegida por compatibilidad demostrada con el stack actual.
- BAJO: no existe migracion `1 -> 2`; correcto para schema inicial, pero la proxima etapa que cambie schema debe agregar migracion explicita.

## Decisiones Pendientes

- Definir en arquitectura B2 la frontera `:core:data` o equivalente para repositorios sin acoplar UI a Room.
- Definir si existira catalogo semilla y como se versionara.
- Definir la politica futura para migraciones Room desde schema `1`.
- Definir cuando una sesion `status = DELETED` debe acompanar siempre a `deletedAt` en operaciones de repositorio.

## Siguiente Paso

Siguiente incremento recomendado: Etapa B2 pequena y reversible para crear la frontera de repositorio de sesiones sobre `:core:database`, con pruebas JVM/instrumentadas, sin UI funcional todavia.

## CONTEXTO PARA DEVOLVER AL CHAT DE ARQUITECTURA

Ruta: `<WORKSPACE_ROOT>`

Rama: `main`

HEAD inicial: `82d867b560deb5d6bd27d2660252eb2a30339f44`

HEAD final: tag final `stage-b1-room-foundation-validated` apunta al commit documental de cierre; SHA exacto verificable con `git rev-parse stage-b1-room-foundation-validated^{}` y reportado en la entrega final de Codex.

Commits:

- `6bcf892 chore: rename app display name to Ancla`
- `667dc0e feat: add Room persistence foundation`
- `6d9990a test: validate Room schema and persistence`
- `docs: document stage B1 Room foundation`

Tag base: `stage-a-contract-validated`

Tag final: `stage-b1-room-foundation-validated`

Working tree: limpio tras commit documental y tag final.

Nombre visible: `Ancla`

Identidad tecnica conservada:

- Proyecto: `MindfulnessLocal`
- `applicationId`: `bo.com.fdx.mindfulnesslocal`
- Namespace app: `bo.com.fdx.mindfulnesslocal`
- Paquetes Kotlin: `bo.com.fdx.mindfulnesslocal...`

Modulos:

- `:app`
- `:core:model`
- `:core:testing`
- `:core:database`

Versiones:

- Gradle Wrapper: `8.13`
- Android Gradle Plugin: `8.12.3`
- Kotlin: `2.0.21`
- kotlinx.serialization JSON: `1.6.3`
- Compose BOM: `2024.10.00`
- Activity Compose: `1.10.1`
- compileSdk: `36`
- targetSdk: `36`
- minSdk: `26`
- appVersion: `0.1.0`
- dataContractVersion: `1.0.0`

Room:

- Runtime: `androidx.room:room-runtime:2.7.1`
- Compiler: `androidx.room:room-compiler:2.7.1`
- Gradle plugin: `androidx.room:2.7.1`

KSP: `com.google.devtools.ksp:2.0.21-1.0.28`

Nombre de base: `ancla.db`

Schema version: `1`

Tablas:

- `meditation_sessions`
- `session_assessments`
- `catalog_items`
- `session_observations`
- `tags`
- `session_tags`

DAO:

- `MeditationSessionDao`
- `SessionAssessmentDao`
- `CatalogItemDao`
- `SessionObservationDao`
- `TagDao`
- `SessionTagDao`
- `SessionGraphDao`

Mappers:

- Dominio a entidad Room y entidad Room a dominio en `EntityMappers.kt`
- Enumeraciones persistidas como texto estable en `PersistentEnumMappers.kt`
- Valores persistidos desconocidos fallan con `PersistenceMappingException`

Indices:

- `meditation_sessions`: `localDate`, `startedAt`, `status`, `techniqueId`, `deletedAt`, `(localDate, startedAt)`, `(source, sourceReference)`
- `session_assessments`: `sessionId`, unique `(sessionId, moment)`
- `catalog_items`: `category`, unique `(category, canonicalKey)`
- `session_observations`: `sessionId`, `category`, `catalogItemId`
- `tags`: unique `normalizedName`
- `session_tags`: primary key `(sessionId, tagId)`, index `tagId`

Foreign keys:

- `meditation_sessions.techniqueId -> catalog_items.id ON DELETE SET NULL`
- `session_assessments.sessionId -> meditation_sessions.id ON DELETE CASCADE`
- `session_observations.sessionId -> meditation_sessions.id ON DELETE CASCADE`
- `session_observations.catalogItemId -> catalog_items.id ON DELETE SET NULL`
- `session_tags.sessionId -> meditation_sessions.id ON DELETE CASCADE`
- `session_tags.tagId -> tags.id ON DELETE CASCADE`

Esquema exportado: `core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json`

Identity hash: `934eb9da6ab2853319b1326cb4835751`

Pruebas:

- `.\gradlew.bat clean`: paso, exit code `0`
- `.\gradlew.bat test`: paso, exit code `0`
- `.\gradlew.bat :core:model:test`: paso, exit code `0`
- `.\gradlew.bat :core:testing:test`: paso, exit code `0`
- `.\gradlew.bat :core:database:connectedDebugAndroidTest`: paso, exit code `0`, `8` tests
- `.\gradlew.bat assembleDebug`: paso, exit code `0`
- `.\gradlew.bat installDebug`: paso, exit code `0`

Dispositivo:

- Samsung `<PRIMARY_ANDROID_DEVICE>`
- Android `14`
- SDK `34`
- ADB serial `<PRIMARY_DEVICE_SERIAL>`
- APK label `Ancla`
- Package `bo.com.fdx.mindfulnesslocal`
- Apertura exitosa de `bo.com.fdx.mindfulnesslocal/.MainActivity`
- Proceso observado `20529:bo.com.fdx.mindfulnesslocal`
- Logcat sin `FATAL EXCEPTION`, `AndroidRuntime`, `INSTALL_FAILED`, duplicated authority conflict, `ClassNotFoundException` ni `SQLiteException`

Manifest:

- Sin `android.permission.INTERNET`
- Sin `sharedUserId`
- Sin providers genericos
- Sin authorities genericas
- Sin authorities duplicadas
- Room/KSP no agregaron componentes al manifest principal
- `androidx.startup.InitializationProvider` mantiene authority derivada del paquete: `bo.com.fdx.mindfulnesslocal.androidx-startup`

Aislamiento:

- No se instalo ni modifico software global
- No se modificaron repositorios vecinos
- No se modifico Java, Android SDK, PATH, Registro, emuladores, Docker, WSL ni caches compartidas
- Ninguna otra aplicacion fue reemplazada, borrada, detenida o modificada
- CronoVoz no fue abierto, detenido, borrado ni modificado
- Captura Factura no fue abierta, detenida, borrada ni modificada
- Captura Factura test no fue abierta, detenida, borrada ni modificada
- La base `ancla.db` queda en el sandbox privado de `bo.com.fdx.mindfulnesslocal`

Advertencias:

- `assembleDebug` reporto que `libandroidx.graphics.path.so` no pudo strippearse y fue empaquetada tal cual.

Divergencias:

- Room `2.8.3` fallo con `AbstractMethodError` durante KSP schema processing por mismatch con `kotlinx.serialization`; se selecciono Room estable `2.7.1`.
- `room-testing` no se mantuvo porque B1 no tiene migraciones; el schema v1 se valida por exportacion y prueba instrumentada de asset.
- El SHA del commit documental no se incrusta dentro del propio archivo por la propiedad autorreferencial de Git; el tag final y la entrega final contienen el SHA exacto verificable.

Riesgos:

- CRITICO: ninguno.
- ALTO: ninguno.
- MEDIO: falta definir la frontera de repositorio antes de que UI o casos de uso consuman Room.
- BAJO: Room `2.7.1` queda fijado por compatibilidad demostrada.
- BAJO: proximos cambios de schema deben agregar migraciones explicitas.

Decisiones pendientes:

- Frontera B2 de repositorio/datos.
- Catalogo semilla y versionado.
- Politica de migraciones futuras.
- Semantica operacional entre `status = DELETED` y `deletedAt`.

Siguiente paso: Etapa B2 para crear un repositorio pequeno y reversible de sesiones sobre `:core:database`, sin UI funcional todavia.
