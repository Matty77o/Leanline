# Integrations: research and status

Researched December 2026. Nothing below is claimed to work until it's been tested on a device. Status reflects that.

## Food data

| Source | Access | Licence | Use in Leanline | Status |
|---|---|---|---|---|
| **Open Food Facts** | Public API, no key; custom User-Agent required. Limits ~15 product reads/min and 10 searches/min per user. `cgi/search.pl` is the legacy (still working) keyword search. | ODbL (data), images CC-BY-SA | Barcode lookup + UK search (`countries_tags = en:united-kingdom`, `uk.openfoodfacts.org`). Manufacturer-supplied data (producer/GS1 sources) is labelled separately from community data. Searches are spaced ≥6 s apart. | Built. Parser unit-tested. Live calls to be confirmed on device. |
| **CoFID** (McCance & Widdowson) | gov.uk Excel download (OGL); FN-NBRI CoFID API v2.2 (2026) at api.cofid.quadram.ac.uk | Excel: Open Government Licence. API / labelling dataset: CC BY-NC-SA 4.0 | Generic UK foods (fruit, veg, meat, home-cooked) | Planned (Stage 2): bundle the OGL dataset offline. |
| **UK supermarkets** (Tesco, ASDA, Sainsbury's, Morrisons, Aldi, Lidl, Waitrose, Iceland, Co-op, M&S, Ocado) | **No public product or price API.** Tesco's old developer API is gone. Only third-party scrapers exist, which break retailers' terms. | n/a | Retailer names come from Open Food Facts `stores` where present. Prices aren't shown, because Leanline won't invent or scrape them. | Not available legitimately. Price comparison only if a legitimate feed appears. |

## Devices and health data

| Integration | Finding | Plan |
|---|---|---|
| **Health Connect** | Android's official store. Steps, distance, exercise, active/total energy, weight, body fat, sleep, hydration, heart rate. Samsung Health syncs into it. | Stage 2: read with per-type permissions, de-duplicate by source + time, connection screen showing permissions, last sync and origin. |
| **VeSync / Etekcity scales** | No public VeSync developer API. The VeSync app syncs to Samsung Health, Google Fit, Fitbit, Apple Health and MyFitnessPal. | Path: scale → VeSync → Samsung Health → Health Connect → Leanline. No direct VeSync or Bluetooth integration (undocumented). Tell me your scale model if you want me to check its body-composition fields. |
| **Nightscout** | Documented REST API (`/api/v1/entries.json`, token or API-secret auth). | Stage 3: optional, credentials in encrypted storage, glucose shown alongside meals only. **No dosing or treatment advice.** |
| **Samsung Health screenshots (OCR)** | ML Kit on-device text recognition can read them. | Stage 3: extract figures, compare with logged session, user approves any change. |

## Measurements Leanline can't make

Fat oxidation, CO₂ exhaled, glycogen and body water can't be measured by a phone or a home scale. Leanline models them and labels them as estimates. Measuring them directly needs indirect calorimetry (CO₂/O₂ gas analysis), DEXA or isotope methods.

## Features needing extra devices, accounts or permissions

- Barcode scanner: Google Play services (code scanner module downloads on first use). No camera permission needed.
- Health Connect (Stage 2): the Health Connect app (built into Android 14+) and permissions you grant per data type.
- Smart-scale data: a VeSync account syncing to Samsung Health.
- Nightscout (Stage 3): your Nightscout URL and a read token.
- In-app updates: "Install unknown apps" permission for Leanline (asked once).
