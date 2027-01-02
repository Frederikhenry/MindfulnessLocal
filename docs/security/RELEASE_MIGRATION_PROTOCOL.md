# Protocolo Seguro de Transición: Debug (`82c974cf`) → Release (`ancla-release`)

Este documento protege `ancla.db` en dispositivos físicos reales al pasar del canal `debug` (usado durante el desarrollo rápido) a builds `release` firmados con keystore propio.

## Regla de Oro Android

Android **impide** actualizar (`adb install -r`) un paquete `bo.com.fdx.mindfulnesslocal` si cambia el certificado de firma entre el APK instalado (`debug`) y el nuevo (`release`). Intentar forzar la instalación desinstalando el paquete borra la sandbox privada (`filesDir` y `ancla.db` local) si no se resguardó antes.

## Opción A — Migración Segura en el Mismo Canal (`bo.com.fdx.mindfulnesslocal`)

1. **Verificar Sync Supabase al Día (Teléfono origen):**
   - Abre `Ajustes -> Transición segura Debug -> Release` y confirma `Sync Supabase al día (Outbox: 0 pendientes)`.
   - Si falta sincronizar, conéctate a Wi-Fi y pulsa **Sincronizar ahora**.
2. **Exportar Respaldo Portátil ZIP (D7) Verificado:**
   - En la misma tarjeta pulsa **Preparar respaldo ZIP D7** -> **Exportar copia (ZIP)**.
   - Guarda `Ancla-backup.zip` en una carpeta externa segura (Descargas / Drive privado).
3. **Cambio Limpio al APK `release`:**
   - Desinstala únicamente la versión `debug` una vez confirmados los pasos 1 y 2.
   - Instala `app-release.apk` firmado con `private/ancla-release.jks` (`versionCode >= 2`).
4. **Recuperar Estado en Segundo Teléfono o Tras Cambio:**
   - Al abrir `Ancla` (`ContinuityRecoveryGate`): pulsa **Recuperar datos** -> selecciona `Ancla-backup.zip`, **o** pulsa **Conectar cuenta Supabase** e inicia sesión con tu correo para bajar todas tus sesiones, técnicas, observaciones, evaluaciones D5 y preferencias portátiles (`weekly_goal_days`, `show_gratitude_capsule`).

## Opción B — Canal Paralelo Sin Colisión de Firma (`dev` = `bo.com.fdx.mindfulnesslocal.dev`)

- Si deseas conservar la app `release` estable con tus datos reales y probar compilaciones locales de desarrollo en paralelo en el mismo teléfono:
  - Compila e instala la variante **`dev`**: `.\gradlew.bat assembleDev` (`Ancla Dev`, ID `bo.com.fdx.mindfulnesslocal.dev`).
  - Al tener `applicationIdSuffix = ".dev"` y `${applicationId}.fileprovider`, convive con `bo.com.fdx.mindfulnesslocal` sin compartir ni sobrescribir su firma ni su base `ancla.db`.
