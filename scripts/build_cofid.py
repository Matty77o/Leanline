#!/usr/bin/env python3
"""Build a compact, attributed Leanline CoFID asset from the official 2021 workbook."""
import gzip
import json
from collections import defaultdict, deque
import re
import sys
from pathlib import Path
from openpyxl import load_workbook

SOURCE = "Public Health England (2021), McCance and Widdowson's Composition of Foods Integrated Dataset (CoFID) 2021"
LICENCE = "Open Government Licence v3.0: https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/"
GUIDE = "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid"

def norm(value):
    return re.sub(r"[^A-Z0-9]+", " ", str(value or "").upper()).strip()

def header_map(ws):
    rows = list(ws.iter_rows(min_row=1, max_row=3, values_only=True))
    if not rows:
        raise RuntimeError(f"No header rows in {ws.title}")
    width = max(len(r) for r in rows)
    joined = []
    for col in range(width):
        joined.append(" ".join(norm(r[col] if col < len(r) else "") for r in rows))
    return joined

def find_col(headers, *codes):
    for i, header in enumerate(headers):
        tokens = set(header.split())
        if any(code in tokens for code in codes):
            return i
    return None

def parse_value(value):
    if isinstance(value, (int, float)):
        return float(value), None
    if value is None:
        return None, "not reported"
    s = str(value).strip()
    if s.lower() == "tr":
        return 0.0, "trace"
    if s.upper() == "N":
        return None, "present but amount not reliably known"
    try:
        return float(s.replace(",", "")), None
    except ValueError:
        return None, "not numeric"

def read_sheet(ws, required):
    headers = header_map(ws)
    cols = {key: find_col(headers, *codes) for key, codes in required.items()}
    if cols.get("code") is None:
        # In CoFID 2021 the Inorganics worksheet has an intentionally blank
        # first header cell; its first data column is still the food number.
        # Only use this documented layout fallback when that first header is blank.
        if headers and not headers[0].strip():
            cols["code"] = 0
        else:
            raise RuntimeError(f"Could not find food code column in {ws.title}: {headers}")
    out = {}
    for row in ws.iter_rows(min_row=4, values_only=True):
        code = row[cols["code"]] if cols["code"] < len(row) else None
        if code is None:
            continue
        raw_code = str(code).strip()
        if raw_code.endswith(".0") and raw_code[:-2].isdigit():
            raw_code = raw_code[:-2]
        code = re.sub(r"[^0-9]", "", raw_code)
        item = {}
        for key, col in cols.items():
            if key == "code" or col is None:
                continue
            value = row[col] if col < len(row) else None
            if key == "name":
                item[key] = str(value).strip() if value is not None else None
                status = None
            else:
                item[key], status = parse_value(value)
            if status:
                item[key + "_status"] = status
        out[code] = item
    return out

def read_inorganics_aligned(ws):
    """CoFID 2021 Inorganics has no food-code column; rows follow Proximates order."""
    headers = header_map(ws)
    name_col = find_col(headers, "NAME")
    sodium_col = find_col(headers, "NA")
    if name_col is None or sodium_col is None:
        raise RuntimeError(f"Could not identify food name and sodium columns in {ws.title}: {headers}")
    rows = []
    for row in ws.iter_rows(min_row=4, values_only=True):
        name = row[name_col] if name_col < len(row) else None
        if name is None:
            continue
        sodium, status = parse_value(row[sodium_col] if sodium_col < len(row) else None)
        rows.append({"name": str(name).strip(), "sodium": sodium, "sodium_status": status})
    return rows

def main(src, dst):
    wb = load_workbook(src, read_only=True, data_only=True)
    # The official workbook prefixes worksheet titles with table numbers (e.g. "1.3 Proximates").
    # Match the descriptive suffix rather than relying on obsolete unnumbered sheet names.
    normalized = {s: norm(s) for s in wb.sheetnames}
    prox_name = next((s for s, n in normalized.items() if n.endswith("PROXIMATES")), None)
    inorganic_name = next((s for s, n in normalized.items() if n.endswith("INORGANICS")), None)
    if not prox_name or not inorganic_name:
        raise RuntimeError("Official workbook is missing one of the expected CoFID nutrient worksheets: " + ", ".join(wb.sheetnames))
    prox = read_sheet(wb[prox_name], {
        "code": ("NUMB", "CODE"), "name": ("NAME",), "protein": ("PROT",), "fat": ("FAT",),
        "carbs": ("CHO",), "kcal": ("KCALS",), "sugars": ("TOTSUG",), "fibre": ("AOACFIB",),
        "satFat": ("SATFOD",)
    })
    minerals = read_inorganics_aligned(wb[inorganic_name])
    # Inorganics contains one additional non-matching row in the published workbook.
    # Match by the exact food name, retaining order for repeated names; never assume row numbers align.
    mineral_queues = defaultdict(deque)
    for mineral in minerals:
        mineral_queues[norm(mineral.get("name"))].append(mineral)
    aligned_minerals = []
    missing_names = []
    for code, food in prox.items():
        key = norm(food.get("name"))
        if not mineral_queues[key]:
            missing_names.append((code, food.get("name")))
            aligned_minerals.append({"name": food.get("name"), "sodium": None, "sodium_status": "not found"})
        else:
            aligned_minerals.append(mineral_queues[key].popleft())
    if missing_names:
        raise RuntimeError(f"CoFID Inorganics has no matching food-name row for {len(missing_names)} Proximates entries; first examples: {missing_names[:8]}")
    print(f"CoFID rows: proximates={len(prox)}, inorganics={len(minerals)}; matched={len(aligned_minerals)} by exact normalised food name")
    if prox:
        first_code = next(iter(prox))
        print(f"CoFID sample: code={first_code!r}, fields={prox[first_code]}")
    missing = {"name": 0, "kcal": 0, "protein": 0, "fat": 0, "carbs": 0, "sugars": 0, "satFat": 0, "sodium": 0}
    for (_, p), m in zip(prox.items(), aligned_minerals):
        if not p.get("name"): missing["name"] += 1
        for key in ("kcal", "protein", "fat", "carbs", "sugars", "satFat"):
            if p.get(key) is None: missing[key] += 1
        if m.get("sodium") is None: missing["sodium"] += 1
    print(f"CoFID missing-value diagnostics: {missing}")
    print(f"CoFID sample inorganic row: {aligned_minerals[0] if aligned_minerals else None}")
    Path(dst).parent.mkdir(parents=True, exist_ok=True)
    count = 0
    with gzip.open(dst, "wt", encoding="utf-8", newline="\n") as out:
        for (code, p), m in zip(prox.items(), aligned_minerals):
            if not p.get("name"):
                continue
            fields = ("kcal", "protein", "fat", "carbs", "sugars", "satFat")
            if any(p.get(k) is None for k in fields) or m.get("sodium") is None:
                continue
            # CoFID sodium is mg/100 g; UK salt equivalent is sodium x 2.5 / 1000.
            salt = m["sodium"] * 2.5 / 1000.0
            trace = [k for k, v in p.items() if k.endswith("_status") and v == "trace"]
            if p.get("fibre") is None:
                trace.append("fibre not reported in CoFID for this food")
            if m.get("sodium_status") == "trace":
                trace.append("sodium")
            record = {
                "code": code, "name": str(p["name"]).strip(), "kcal": p["kcal"], "protein": p["protein"],
                "fat": p["fat"], "satFat": p["satFat"], "carbs": p["carbs"], "sugars": p["sugars"],
                "fibre": p.get("fibre"), "salt": salt, "source": SOURCE, "licence": LICENCE,
                "traceValues": trace
            }
            out.write(json.dumps(record, ensure_ascii=False, separators=(",", ":")) + "\n")
            count += 1
    if count < 100:
        raise RuntimeError(f"Only {count} complete foods were extracted from {len(prox)} proximates and {len(aligned_minerals)} matched inorganics; missing-value counts: {missing}; refusing to package an incomplete CoFID asset.")
    print(f"Packaged {count} CoFID 2021 foods from official workbook.")
    print(SOURCE + ". " + LICENCE + "Guide: " + GUIDE)

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: build_cofid.py input.xlsx output.jsonl.gz")
    main(sys.argv[1], sys.argv[2])
