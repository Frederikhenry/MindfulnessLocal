# Backup Y Restauración D7

Ancla ofrece `Copias de seguridad` desde Inicio. `Crear copia` genera un ZIP portátil completo, propone un nombre y abre `ActivityResultContracts.CreateDocument` con MIME `application/zip`. El ZIP se valida antes y después de copiarlo al destino.

`Seleccionar copia` usa el selector de documentos, copia el archivo a caché privada, verifica límites y checksums, construye staging Room y muestra un preview seguro con metadatos y conteos, sin notas ni contenido personal.

Restaurar requiere dos confirmaciones. Primero se solicita un destino SAF distinto para una copia previa verificada de los datos actuales. Solo después se reemplaza el contenido dentro de una transacción Room. Un fallo conserva la base anterior por rollback.

Advertencia visible: `Las copias D7 no están cifradas. Guárdalas en un lugar seguro.` No se implementan cifrado, nube, merge, importación XLSX, selección parcial, sincronización ni backups programados.
