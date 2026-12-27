# Seguridad De Backup D7

El ZIP D7 no está cifrado. Contiene datos personales sin cifrar y debe guardarse en un lugar seguro. SHA-256 comprueba corrupción accidental o una modificación no coordinada, pero no ofrece autenticidad criptográfica.

El lector acepta únicamente la estructura versionada exacta, rechaza path traversal, ZIP slip, entradas duplicadas, archivos inesperados, límites excedidos, ratios de descompresión sospechosos, JSONL gigante, IDs duplicados y foreign keys rotas. No extrae archivos a rutas derivadas del nombre ZIP ni ejecuta contenido.

La restauración usa staging dentro del sandbox de Ancla, cierre/reapertura y validación antes del preview. El reemplazo de `ancla.db` es lógico y transaccional; no se copia ni renombra SQLite, WAL o SHM. Un error de inserción hace rollback completo. Antes de restaurar se exige una copia SAF previa verificada.

D7 añade cero permisos, no declara `INTERNET`, no añade providers, services, receivers, authorities, cuentas, red, analytics o telemetría. Los temporales se limitan a nombres/prefijos exclusivos de Ancla.
