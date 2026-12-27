# Flujo UX D7

Inicio → `Copias de seguridad` → crear o validar/restaurar.

Estados relevantes: inactivo, selector de destino, creando/verificando, selector de fuente, copiando, validando, staging, preview, confirmación destructiva, selector de copia previa, creación/verificación de copia previa, confirmación final, restaurando, éxito y error.

El preview muestra solo fecha de creación, versión, conteos de sesiones, evaluaciones, observaciones, catálogos y tags, además de la comparación entre datos actuales y copia. Back cancela el preview y limpia únicamente el staging identificado. Durante operaciones se deshabilitan las acciones repetibles.

Tras éxito se muestra `Restauración completada`, se limpia el staging y se vuelve a Inicio para que los Flows reflejen los datos restaurados.
