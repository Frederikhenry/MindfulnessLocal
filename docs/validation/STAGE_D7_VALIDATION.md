# Validacion Stage D7

Estado: validada y cerrada en dispositivo y en la matriz JVM/Room/Compose.

## Base y alcance

- Rama base: `main`.
- HEAD autorizado antes de D7: `66b4eb2377e0095ed7772c25c5d5815707e178cd`.
- `stage-d6-rich-session-reflection-validated^{}`: `66b4eb2377e0095ed7772c25c5d5815707e178cd`.
- Schema Room v1 antes y despues: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
- Commits D7: `cb456e2`, `b9ed026`, `3e6ac1b`, `fabb633` y el commit final de documentación en `HEAD`.
- Tag anotado: `stage-d7-portable-backup-validated`.
- Fixtures: sinteticos; incluyen sesiones activas y en papelera, `DATE_ONLY`/`DATE_TIME`, assessments `BEFORE`/`AFTER`, null, cero, catalogos, observaciones, tags, Unicode, nota multilinea y formula CSV.
- No se usa `ancla.db` en integracion destructiva.

## Comandos ejecutados

Todos terminaron con exit code `0` en la ejecucion final:

```text
.\gradlew.bat clean
.\gradlew.bat test :core:model:test :core:domain:test :core:testing:test :core:backup:test :core:data:test :app:testDebugUnitTest assembleDebug
.\gradlew.bat :core:database:connectedDebugAndroidTest
.\gradlew.bat :core:data:connectedDebugAndroidTest
.\gradlew.bat :app:connectedDebugAndroidTest
.\gradlew.bat installDebug
```

Resultados instrumentados:

- `:core:database:connectedDebugAndroidTest`: `8/8`.
- `:core:data:connectedDebugAndroidTest`: `11/11`.
- `:app:connectedDebugAndroidTest`: `44/44`, incluyendo los 2 casos D7.
- `:core:backup:test`: incluido en la matriz JVM final y verde.
- `:app:testDebugUnitTest`: incluido en la matriz final y verde.
- `assembleDebug`: verde; permanece el warning conocido de AGP al no poder strippear `libandroidx.graphics.path.so`, sin fallo de build.

Durante la correccion se atendieron dos fallos de runner: el test Room D7 se declaro explicitamente `Unit` para JUnit, y las pruebas Compose D7 usan tags y scroll para acciones fuera del viewport. La matriz final quedo verde despues de ambas correcciones.

## Validacion en dispositivo

- Dispositivo: `<PRIMARY_DEVICE_SERIAL>`, `<PRIMARY_ANDROID_DEVICE>`, Android 14.
- Paquete validado: `bo.com.fdx.mindfulnesslocal`.
- Almacenamiento observado en `/data`: `1.5G` disponible.
- Se instalo el debug, se detuvo y se abrio unicamente `bo.com.fdx.mindfulnesslocal`.
- `pidof` posterior al arranque: proceso presente.
- Logcat del PID de Ancla: sin `FATAL EXCEPTION`, `SQLiteException`, `Room`, `IllegalStateException`, `ClassNotFoundException`, `NoSuchMethodError`, `SecurityException`, `FileNotFoundException` ni `ZipException`.
- No se ejecuto una restauracion destructiva sobre la base real del dispositivo; la restauracion se valida con bases sinteticas y staging dedicado.

## Integridad y aislamiento

- El snapshot Room de las seis entidades se lee dentro de una transaccion y el ZIP se genera despues de cerrarla.
- El writer genera estructura exacta, orden determinista, JSONL canonico, CSV derivado con BOM UTF-8/CRLF/formula protection, schemas, diccionario, README, manifest y SHA-256.
- El reader valida rutas, entradas, checksums, tamanos, ratios, registros, UUID, enums, referencias, fechas, zonas, nulabilidad, estados y resumen.
- La restauracion usa `ancla-restore-staging-<uuid>.db`, cierre/reapertura, preview sin contenido personal, backup SAF previo verificado y reemplazo logico transaccional. No reemplaza archivos SQLite y no usa `REPLACE`.
- Los limites defensivos son 64 entradas, 512 MiB de ZIP, 1 GiB expandido, 512 MiB por archivo, 250000 registros por entidad y 1 MiB por linea JSONL.
- El manifest Android fusionado no muestra permisos nuevos ni providers/services/receivers propios de D7. Los componentes observados son la actividad existente y componentes AndroidX ya documentados.
- No se instalo software global, no se cambio PATH/SDK/registro/emulador/cache compartida y no se accedio a datos privados de otras aplicaciones.

## Riesgos conocidos

- El ZIP no esta cifrado. SHA-256 detecta corrupcion o cambios accidentales, pero no autentica un paquete cuando alguien puede modificar simultaneamente los datos y sus hashes.
- No hay merge, importacion XLSX, backup automatico, nube, red, cuentas ni migraciones; permanecen fuera de D7.
- El siguiente paso autorizado es D8, sujeto a aprobacion arquitectonica independiente.
