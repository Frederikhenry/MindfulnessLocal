"""Deterministic PNG chart generation via Pillow (privacy-clean, non-causal, America/La_Paz)."""

from __future__ import annotations

import math
from pathlib import Path
from typing import Any

from PIL import Image, ImageDraw, ImageFont


def _load_font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    candidates = (
        [
            r"C:\Windows\Fonts\segoeuib.ttf",
            r"C:\Windows\Fonts\arialbd.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        ]
        if bold
        else [
            r"C:\Windows\Fonts\segoeui.ttf",
            r"C:\Windows\Fonts\arial.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        ]
    )
    for path in candidates:
        if Path(path).is_file():
            try:
                return ImageFont.truetype(path, size=size)
            except OSError:
                continue
    return ImageFont.load_default()


def _text_size(draw: ImageDraw.ImageDraw, text: str, font: Any) -> tuple[int, int]:
    bbox = draw.textbbox((0, 0), text, font=font)
    return bbox[2] - bbox[0], bbox[3] - bbox[1]


def _draw_footer(
    draw: ImageDraw.ImageDraw,
    width: int,
    height: int,
    footer_text: str,
    font_small: Any,
) -> None:
    draw.line([(60, height - 48), (width - 60, height - 48)], fill="#D7DEE6", width=1)
    draw.text((60, height - 38), footer_text, fill="#51606F", font=font_small)


def _draw_header(
    draw: ImageDraw.ImageDraw,
    width: int,
    title: str,
    subtitle: str,
    badge_text: str,
    font_title: Any,
    font_sub: Any,
    font_badge: Any,
) -> None:
    draw.text((60, 32), title, fill="#16222E", font=font_title)
    draw.text((60, 74), subtitle, fill="#4E6073", font=font_sub)

    bw, bh = _text_size(draw, badge_text, font_badge)
    bx2 = width - 60
    bx1 = bx2 - bw - 26
    by1 = 36
    by2 = by1 + bh + 16
    draw.rounded_rectangle([(bx1, by1), (bx2, by2)], radius=10, fill="#EBF3FA", outline="#A8C7E2", width=1)
    draw.text((bx1 + 13, by1 + 7), badge_text, fill="#1E4B75", font=font_badge)


def _draw_vertical_bar_chart(
    out_path: Path,
    title: str,
    subtitle: str,
    badge_text: str,
    footer_text: str,
    labels: list[str],
    values: list[float | int],
    y_label: str,
    bar_color: str = "#2C6E91",
    highlight_max: bool = True,
    value_fmt: str = "{:.0f}",
) -> str:
    width, height = 1400, 820
    img = Image.new("RGB", (width, height), "#FFFFFF")
    draw = ImageDraw.Draw(img)

    font_title = _load_font(28, bold=True)
    font_sub = _load_font(17, bold=False)
    font_badge = _load_font(16, bold=True)
    font_axis = _load_font(15, bold=False)
    font_val = _load_font(15, bold=True)
    font_small = _load_font(14, bold=False)

    _draw_header(draw, width, title, subtitle, badge_text, font_title, font_sub, font_badge)

    left, top, right, bottom = 110, 145, width - 70, height - 125
    draw.rectangle([(left, top), (right, bottom)], fill="#FAFBFD", outline="#E2E8F0", width=1)

    max_val = max(values) if values else 0
    # Zero-grounded scale (never truncated / misleading)
    y_max = max(1.0, float(max_val) * 1.18)
    # Choose tidy tick step
    n_ticks = 5
    raw_step = y_max / n_ticks
    mag = 10 ** math.floor(math.log10(raw_step)) if raw_step > 0 else 1
    nice = math.ceil(raw_step / mag) * mag
    if nice < 1 and max_val <= 10:
        nice = max(1, math.ceil(max_val / n_ticks))
    y_ceiling = max(nice * n_ticks, float(max_val) * 1.08, 1.0)

    draw.text((left, top - 24), y_label, fill="#4E6073", font=font_small)

    for i in range(n_ticks + 1):
        tick_v = (y_ceiling / n_ticks) * i
        py = int(bottom - (tick_v / y_ceiling) * (bottom - top))
        draw.line([(left, py), (right, py)], fill="#E6ECF2" if i > 0 else "#94A3B8", width=1)
        lbl = f"{tick_v:.0f}" if tick_v.is_integer() or y_ceiling >= 10 else f"{tick_v:.1f}"
        lw, lh = _text_size(draw, lbl, font_axis)
        draw.text((left - lw - 12, py - lh // 2), lbl, fill="#475569", font=font_axis)

    n = len(labels)
    if n > 0:
        slot_w = (right - left) / n
        bar_w = max(8, min(68, int(slot_w * 0.62)))
        peak = max(values) if values else 0
        for idx, (lbl, val) in enumerate(zip(labels, values)):
            cx = left + slot_w * (idx + 0.5)
            bx1 = int(cx - bar_w / 2)
            bx2 = int(cx + bar_w / 2)
            bh = int((float(val) / y_ceiling) * (bottom - top)) if y_ceiling > 0 else 0
            by1 = max(top + 2, bottom - bh)
            color = "#1F4E78" if (highlight_max and val == peak and peak > 0) else bar_color
            if val > 0:
                draw.rounded_rectangle([(bx1, by1), (bx2, bottom)], radius=4, fill=color)
                v_str = value_fmt.format(val)
                bbox = draw.textbbox((0, 0), v_str, font=font_val)
                vw, v_bottom = bbox[2] - bbox[0], bbox[3]
                draw.text((int(cx - vw / 2), max(top + 2, by1 - v_bottom - 6)), v_str, fill="#16222E", font=font_val)
            else:
                draw.text((int(cx - 4), bottom - 20), "0", fill="#94A3B8", font=font_small)

            # X label (staggered slightly if many bars)
            lw, lh = _text_size(draw, lbl, font_axis)
            y_lbl_offset = 10 if (n <= 12 or idx % 2 == 0) else 28
            draw.text((int(cx - lw / 2), bottom + y_lbl_offset), lbl, fill="#334155", font=font_axis)

    _draw_footer(draw, width, height, footer_text, font_small)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_path, format="PNG")
    return out_path.name


def _draw_horizontal_bar_chart(
    out_path: Path,
    title: str,
    subtitle: str,
    badge_text: str,
    footer_text: str,
    labels: list[str],
    values: list[float],
    value_suffix: str = "",
    max_scale: float | None = None,
    bar_color: str = "#2A7B6F",
) -> str:
    n = max(1, len(labels))
    width = 1400
    height = max(560, 240 + n * 58)
    img = Image.new("RGB", (width, height), "#FFFFFF")
    draw = ImageDraw.Draw(img)

    font_title = _load_font(28, bold=True)
    font_sub = _load_font(17, bold=False)
    font_badge = _load_font(16, bold=True)
    font_lbl = _load_font(17, bold=False)
    font_val = _load_font(16, bold=True)
    font_small = _load_font(14, bold=False)

    _draw_header(draw, width, title, subtitle, badge_text, font_title, font_sub, font_badge)

    left = 360
    right = width - 150
    top = 145
    bottom = height - 90
    draw.rectangle([(left, top), (right, bottom)], fill="#FAFBFD", outline="#E2E8F0", width=1)

    peak = max(values) if values else 1.0
    x_ceil = max_scale if max_scale is not None else max(1.0, peak * 1.15)

    for g in range(5):
        gv = (x_ceil / 4) * g
        px = int(left + (gv / x_ceil) * (right - left))
        draw.line([(px, top), (px, bottom)], fill="#E6ECF2" if g > 0 else "#94A3B8", width=1)
        t_lbl = f"{gv:.0f}{value_suffix}" if float(gv).is_integer() or x_ceil >= 20 else f"{gv:.1f}{value_suffix}"
        tw, _ = _text_size(draw, t_lbl, font_small)
        draw.text((px - tw // 2, bottom + 6), t_lbl, fill="#64748B", font=font_small)

    row_h = (bottom - top) / n
    bar_h = max(18, min(36, int(row_h * 0.58)))
    for i, (lbl, val) in enumerate(zip(labels, values)):
        cy = top + row_h * (i + 0.5)
        lw, lh = _text_size(draw, lbl, font_lbl)
        draw.text((left - lw - 14, int(cy - lh / 2)), lbl, fill="#1E293B", font=font_lbl)

        bw = int((float(val) / x_ceil) * (right - left)) if x_ceil > 0 else 0
        by1 = int(cy - bar_h / 2)
        by2 = int(cy + bar_h / 2)
        if val > 0:
            draw.rounded_rectangle([(left, by1), (left + max(4, bw), by2)], radius=4, fill=bar_color)
        v_txt = f"{val:.1f}{value_suffix}" if not float(val).is_integer() else f"{int(val)}{value_suffix}"
        draw.text((left + bw + 10, int(cy - 10)), v_txt, fill="#16222E", font=font_val)

    _draw_footer(draw, width, height, footer_text, font_small)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_path, format="PNG")
    return out_path.name


def _draw_diverging_delta_chart(
    out_path: Path,
    title: str,
    subtitle: str,
    badge_text: str,
    footer_text: str,
    dims: list[dict[str, Any]],
) -> str:
    n = max(1, len(dims))
    width, height = 1400, 680
    img = Image.new("RGB", (width, height), "#FFFFFF")
    draw = ImageDraw.Draw(img)

    font_title = _load_font(28, bold=True)
    font_sub = _load_font(17, bold=False)
    font_badge = _load_font(16, bold=True)
    font_lbl = _load_font(17, bold=False)
    font_val = _load_font(16, bold=True)
    font_small = _load_font(14, bold=False)

    _draw_header(draw, width, title, subtitle, badge_text, font_title, font_sub, font_badge)

    n_p = dims[0].get("countBoth", 0) if dims else 0
    tier_p = dims[0].get("sampleTier", "Datos insuficientes (0-4)") if dims else "Datos insuficientes (0-4)"
    warn_txt = f"MUESTRA DISPONIBLE: N={n_p} sesión(es) pareada(s) ({tier_p}). Resultado estrictamente descriptivo, NO generalizable ni causal."
    draw.rounded_rectangle([(60, 120), (width - 60, 158)], radius=8, fill="#FFF6E5", outline="#E6A23C", width=1)
    draw.text((78, 129), warn_txt, fill="#8A5200", font=font_val)

    left, top, right, bottom = 310, 180, width - 110, height - 105
    draw.rectangle([(left, top), (right, bottom)], fill="#FAFBFD", outline="#E2E8F0", width=1)
    zero_x = (left + right) // 2
    max_abs = 5.0
    for d in dims:
        md = d.get("medianDelta")
        if md is not None:
            max_abs = max(max_abs, abs(float(md)) + 1.0)

    for tick in (-4, -2, 0, 2, 4):
        if abs(tick) <= max_abs:
            px = int(zero_x + (tick / max_abs) * ((right - left) / 2))
            draw.line([(px, top), (px, bottom)], fill="#475569" if tick == 0 else "#E2E8F0", width=2 if tick == 0 else 1)
            tl = f"{tick:+d}" if tick != 0 else "0"
            tw, _ = _text_size(draw, tl, font_small)
            draw.text((px - tw // 2, bottom + 6), tl, fill="#475569", font=font_small)

    row_h = (bottom - top) / n
    bar_h = 34
    for i, d in enumerate(dims):
        cy = top + row_h * (i + 0.5)
        dir_arrow = "↑ favorable" if d["direction"] == "HIGHER_BETTER" else "↓ favorable"
        lbl = f"{d['label']} ({dir_arrow})"
        lw, lh = _text_size(draw, lbl, font_lbl)
        draw.text((left - lw - 14, int(cy - lh / 2)), lbl, fill="#1E293B", font=font_lbl)

        md = d.get("medianDelta")
        if md is None:
            draw.text((zero_x + 12, int(cy - 10)), "Sin datos pareados", fill="#64748B", font=font_small)
            continue
        md_f = float(md)
        is_favorable = (
            (d["direction"] == "HIGHER_BETTER" and md_f > 0)
            or (d["direction"] == "LOWER_BETTER" and md_f < 0)
        )
        color = "#2E7D32" if is_favorable else ("#64748B" if md_f == 0 else "#C65D21")
        px = int(zero_x + (md_f / max_abs) * ((right - left) / 2))
        by1, by2 = int(cy - bar_h / 2), int(cy + bar_h / 2)
        if md_f == 0:
            draw.ellipse([(zero_x - 6, int(cy - 6)), (zero_x + 6, int(cy + 6))], fill=color)
        else:
            x1, x2 = min(zero_x, px), max(zero_x, px)
            draw.rounded_rectangle([(x1, by1), (x2, by2)], radius=4, fill=color)
        val_txt = f"Delta {md_f:+.1f} (antes {d['medianBefore']} -> después {d['medianAfter']}, N={d['countBoth']})"
        tx = px + 10 if md_f >= 0 else max(left + 8, px - _text_size(draw, val_txt, font_small)[0] - 10)
        if md_f < 0 and tx <= left + 8:
            tx = zero_x + 10
        draw.text((tx, int(cy - 9)), val_txt, fill="#16222E", font=font_small)

    _draw_footer(draw, width, height, footer_text, font_small)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_path, format="PNG")
    return out_path.name


def generate_private_charts(metrics: dict[str, Any], charts_dir: Path) -> list[str]:
    """FASE 17: Generate all 11 sanitized-label PNG visualizations inside charts_dir."""
    charts_dir.mkdir(parents=True, exist_ok=True)
    n_active = metrics["sessions"]["active"]
    zone = metrics["analysisZoneId"]
    tier = metrics["sessions"]["sampleTier"]
    ref_d = metrics.get("referenceDate") or "N/D"
    base_footer = (
        f"Fuente: Base aislada restaurada (Schema v2, Contract 1.0.0) · Zona horaria: {zone} · "
        f"N={n_active} ({tier}) · Corte: {ref_d} · Sin inferencia causal ni contenido textual privado"
    )

    created: list[str] = []

    # 1. Sesiones por semana
    wk_series = metrics["frequency"]["weeklySeries"]
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "01_sesiones_por_semana.png",
            "Sesiones por semana calendario",
            f"Incluye semanas con 0 sesiones dentro del rango ({metrics['sessions']['firstDate'] or 'N/D'} a {metrics['sessions']['lastDate'] or 'N/D'})",
            f"N = {n_active} sesiones",
            base_footer,
            [w["week"][-3:] for w in wk_series],
            [w["sessions"] for w in wk_series],
            "Sesiones",
            bar_color="#2B6CB0",
        )
    )

    # 2. Sesiones por mes
    mo_series = metrics["frequency"]["monthlySeries"]
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "02_sesiones_por_mes.png",
            "Sesiones por mes",
            "Conteo mensual de sesiones activas en la base aislada restaurada",
            f"N = {n_active} sesiones",
            base_footer,
            [m["month"] for m in mo_series],
            [m["sessions"] for m in mo_series],
            "Sesiones",
            bar_color="#2C7A7B",
        )
    )

    # 3. Duración por semana
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "03_duracion_por_semana.png",
            "Duración acumulada por semana (minutos)",
            "Suma semanal de actualDurationSeconds convertida a minutos",
            f"Total = {metrics['duration']['totalMinutes']:.0f} min",
            base_footer,
            [w["week"].replace("2026-", "") for w in wk_series],
            [w["minutes"] for w in wk_series],
            "Minutos",
            bar_color="#3182CE",
        )
    )

    # 4. Distribución de duración
    dur_dist = metrics["duration"]["distribution"]
    med_m = metrics["duration"]["statsMinutes"]["median"] or 0.0
    p25_m = metrics["duration"]["statsMinutes"]["p25"] or 0.0
    p75_m = metrics["duration"]["statsMinutes"]["p75"] or 0.0
    min_m = metrics["duration"]["statsMinutes"]["min"] or 0.0
    max_m = metrics["duration"]["statsMinutes"]["max"] or 0.0
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "04_distribucion_duracion.png",
            "Distribución de duración por sesión",
            f"Rango observado: {min_m:.1f} a {max_m:.1f} min (mediana {med_m:.1f} min, p25={p25_m:.1f}, p75={p75_m:.1f})",
            f"N = {metrics['duration']['statsSeconds']['count']} sesiones",
            base_footer,
            [d["bucket"] for d in dur_dist],
            [d["count"] for d in dur_dist],
            "Sesiones",
            bar_color="#3B7A57",
        )
    )

    # 5. Horarios (solo DATE_TIME)
    hr_dist = metrics["schedules"]["hourlyDistribution"]
    dt_n = metrics["schedules"]["dateTimeCount"]
    do_n = metrics["schedules"]["dateOnlyExcludedCount"]
    mf_hr = metrics["schedules"]["mostFrequentHour"]
    peak_hr_lbl = f"{mf_hr:02d}:00" if mf_hr is not None else "N/D"
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "05_horarios_por_hora.png",
            f"Distribución horaria ({zone})",
            f"Solo sesiones DATE_TIME (N={dt_n}; excluidas DATE_ONLY={do_n}). Hora pico: {peak_hr_lbl}",
            f"N = {dt_n} DATE_TIME",
            base_footer,
            [f"{h['hour']:02d}" for h in hr_dist],
            [h["count"] for h in hr_dist],
            "Sesiones",
            bar_color="#4A5568",
        )
    )

    # 6. Días de semana
    wd_dist = metrics["schedules"]["weekdayDistributionAllActiveDates"]
    wd_lv_pct = round(sum(d["pct"] for d in wd_dist[:5]), 2) if wd_dist else 0.0
    created.append(
        _draw_vertical_bar_chart(
            charts_dir / "06_dias_de_semana.png",
            "Distribución por día de la semana",
            f"Basada en localDate ({zone}). Días hábiles L–V = {wd_lv_pct}% del total activo",
            f"N = {n_active} sesiones",
            base_footer,
            [d["weekday"] for d in wd_dist],
            [d["count"] for d in wd_dist],
            "Sesiones",
            bar_color="#2B6CB0",
        )
    )

    # 7. Técnicas sanitizadas (sin nombres privados)
    tech_san = metrics["techniques"]["sanitizedBreakdown"]
    created.append(
        _draw_horizontal_bar_chart(
            charts_dir / "07_tecnicas_sanitizadas.png",
            "Uso de técnicas (alias sanitizados)",
            "Nombres reales omitidos por política de privacidad; sin técnica registrada en null",
            f"N = {n_active} sesiones",
            base_footer,
            [f"{t['techniqueAlias']} ({t['pct']}%)" for t in tech_san],
            [float(t["sessions"]) for t in tech_san],
            " ses.",
            bar_color="#4C51BF",
        )
    )

    # 8. Cobertura de evaluaciones D5 y componentes relacionados
    assm = metrics["assessments"]
    created.append(
        _draw_horizontal_bar_chart(
            charts_dir / "08_cobertura_evaluaciones.png",
            "Cobertura de evaluaciones D5 frente al total de sesiones",
            f"Solo {assm['sessionsWithBoth']}/{n_active} sesiones completaron BEFORE + AFTER (muestra insuficiente 0-4)",
            f"N = {n_active} sesiones",
            base_footer,
            [
                "Evaluación BEFORE presente",
                "Evaluación AFTER presente",
                "Ambas (BEFORE + AFTER)",
                "Sesiones sin evaluación D5",
            ],
            [
                assm["coverageBeforePct"],
                assm["coverageAfterPct"],
                assm["coverageBothPct"],
                round(100.0 - assm["coverageBothPct"], 2),
            ],
            "%",
            max_scale=100.0,
            bar_color="#D97706",
        )
    )

    # 9. Deltas antes y después (con advertencia explícita de muestra pareada)
    assm_tier = assm["dimensions"][0]["sampleTier"] if assm["dimensions"] else "Datos insuficientes (0-4)"
    created.append(
        _draw_diverging_delta_chart(
            charts_dir / "09_deltas_antes_despues.png",
            "Deltas observados antes/después por dimensión (D5)",
            f"Verde = variación en dirección favorable · Naranja = dirección opuesta · N={assm['sessionsWithBoth']} ({assm_tier})",
            f"N = {assm['sessionsWithBoth']} sesión ({assm_tier.split('(')[-1].rstrip(')')})",
            base_footer,
            assm["dimensions"],
        )
    )

    # 10. Categorías conceptuales D6
    con_cats = [c for c in metrics["observations"]["conceptualCategories"] if c["count"] > 0 or c["category"] != "CUSTOM"]
    con_cats_sorted = sorted(con_cats, key=lambda x: (-x["count"], x["category"]))
    created.append(
        _draw_horizontal_bar_chart(
            charts_dir / "10_categorias_d6.png",
            "Distribución de observaciones por categoría conceptual D6",
            f"{metrics['observations']['totalObservations']} observaciones en {metrics['observations']['sessionsWithObservations']}/{n_active} sesiones (CATALOG={metrics['observations']['modes']['CATALOG']}, MIXED={metrics['observations']['modes']['MIXED']})",
            f"N = {metrics['observations']['totalObservations']} obs.",
            base_footer,
            [f"{c['category']} ({c['pct']}%)" for c in con_cats_sorted],
            [float(c["count"]) for c in con_cats_sorted],
            " ítems",
            bar_color="#2A7B6F",
        )
    )

    # 11. Completitud por campo
    comp = metrics["quality"]["completeness"]
    comp_rows = [
        ("Agradecimiento (gratitudeText)", comp["withGratitudePct"]),
        ("Observaciones D6", comp["withObservationsPct"]),
        ("Hora exacta (DATE_TIME)", comp["exactTimeDateTimePct"]),
        ("Técnica asignada", comp["withTechniquePct"]),
        ("Nota breve (shortNote)", comp["withShortNotePct"]),
        ("Obs. MIXED (rawText por chip)", metrics["observations"]["mixedStats"]["sessionsWithMixedPct"]),
        ("Evaluaciones D5 (BEFORE+AFTER)", comp["assessmentBothPct"]),
        ("Duración planeada", comp["withPlannedDurationPct"]),
        ("Etiquetas (tags)", comp["withTagsPct"]),
        ("Editadas después (updatedAt)", comp["editedAfterCreationPct"]),
    ]
    created.append(
        _draw_horizontal_bar_chart(
            charts_dir / "11_completitud_campos.png",
            "Completitud real de campos del contrato (Data Contract 1.0.0)",
            "Porcentaje de sesiones activas con dato presente en base aislada restaurada",
            f"N = {n_active} sesiones",
            base_footer,
            [r[0] for r in comp_rows],
            [float(r[1]) for r in comp_rows],
            "%",
            max_scale=100.0,
            bar_color="#1E6091",
        )
    )

    return created
