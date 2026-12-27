# `tools/analysis` — Herramienta Reutilizable de Análisis Local Read-Only para Ancla

Herramienta CLI en Python diseñada para analizar de forma **estrictamente de solo lectura**, determinista y aislada copias restauradas de `ancla.db` (Room Schema v2) o copias portátiles D7 (Data Contract `1.0.0`), generando reportes privados, reportes sanitizados sin contenido personal y gráficos estadísticos fuera de Git.

## Reglas de Aislamiento y Seguridad

1. **Nunca accede al teléfono ni usa ADB**: acepta únicamente una base SQLite aislada (`--db`) o un archivo ZIP portátil D7 (`--backup-zip`).
2. **Solo lectura estricta**:
   - SQLite se abre exclusivamente mediante URI `?mode=ro`.
   - Los archivos ZIP de backup y paquetes históricos se abren exclusivamente en modo lectura y conservan su SHA-256 intacto.
3. **Fallo ante esquema o contrato inesperado**: exige `user_version == 2` y columnas exactas de Room Schema v2 (`a9d61f387ee5edcab05f9017d1a650a9`), `PRAGMA integrity_check == ok`, `0` violaciones de clave foránea o manifiesto D7 v1 (`1.0.0`).
4. **Privacidad verificable**: el reporte sanitizado (`CURRENT_USAGE_ANALYSIS_SANITIZED.md`), el JSON sanitizado y las salidas de gráficos excluyen notas breves, gratitud, `rawText`, nombres privados de técnicas, rutas del sistema operativo, seriales de dispositivos y referencias de respaldo locales.

## Ejecución

```powershell
$env:PYTHONPATH = "tools/analysis/src"
python -m ancla_analysis.cli `
  --db <ruta-local-aislada-restaurada.db> `
  --backup-zip <ruta-local-respaldo-d7.zip> `
  --legacy-zip <ruta-local-paquete-historico.zip> `
  --out-private .local/current-ancla-usage-analysis/reports/CURRENT_USAGE_ANALYSIS_PRIVATE.md `
  --out-sanitized docs/analysis/CURRENT_USAGE_ANALYSIS_SANITIZED.md `
  --out-metrics-dir .local/current-ancla-usage-analysis/metrics `
  --charts-dir .local/current-ancla-usage-analysis/reports/charts `
  --reference-date 2026-11-10
```

## Pruebas

```powershell
pytest tools/analysis/tests -v
```
