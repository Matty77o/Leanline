# Integrations: research and status

Researched December 2026. Nothing below is claimed to work until it's been tested on a device. Status reflects that.

## Food data

| Source | Access | Licence | Use in Leanline | Status |
|---|---|---|---|---|
| **Open Food Facts** | Public API, no key; custom User-Agent required. Limits ~15 product reads/min and 10 searches/min per user. `cgi/search.pl` is the legacy (still working) keyword search. | ODbL (data), images CC-BY-SA | Barcode lookup + UK search (`countries_tags = en:united-kingdom`, `uk.openfoodfacts.org`). Manufacturer-supplied data (producer/GS1 sources) is labelled separately from community data. Searches are spaced ≥6 s apart. | Built. Parser unit-tested. |\n| **Open Prices** | Public read API; some write endpoints require an Open Food Facts account/token. | ODbL (database; attribution required) | Read-only UK price observations matched by product barcode; retailer/location, observation date, discount and evidence type are displayed where supplied. | Integrated; observations are community-submitted and dated, not live offers or stock. |
| **CoFID** (McCance & Widdowson) | gov.uk Excel download (OGL); FN-NBRI CoFID API v2.2 (2026) at api.cofid.quadram.ac.uk | Excel: Open Government Licence. API / labelling dataset: CC BY-NC-SA 4.0 | Generic UK foods (fruit, veg, meat, home-cooked) | Implemented: official 2021 workbook is packaged into the APK during CI; generic foods are available offline with OGL attribution. |
| **UK supermarkets** (Tesco, ASDA, Sainsbury's, Morrisons, Aldi, Lidl, Waitrose, Iceland, Co-op, M&S, Ocado) | No general official public product/price API was found. Some independent aggregators offer commercial APIs, but their upstream sourcing, retailer permissions, coverage and ongoing costs need separate review. | Provider-specific | Leanline does not scrape retailer sites or treat third-party scraped data as authorised. Open Prices observations and user-entered shelf prices are used instead. | Live retailer prices/stock remain unavailable pending a source with clear rights and reliable coverage. |

## Devices and health data

| Integration | Finding | Plan |
|---|---|---|
| **Health Connect** | Android's official store. Steps, distance, exercise, active/total energy, weight, body fat, sleep, hydration, heart rate. Samsung Health syncs into it. | Implemented: per-type permissions, source and last-sync display, de-duplication, and optional write-back of Leanline-entered weight and hydration. Real-device verification remains necessary. |
| **VeSync / Etekcity scales** | No public VeSync developer API. The VeSync app syncs to Samsung Health, Google Fit, Fitbit, Apple Health and MyFitnessPal. | Path: scale → VeSync → Samsung Health → Health Connect → Leanline. No direct VeSync or Bluetooth integration (undocumented). Tell me your scale model if you want me to check its body-composition fields. |
| **Nightscout** | Documented REST API (`/api/v1/entries.json`, token or API-secret auth). | Implemented as an optional read-only connection; credentials are encrypted with Android Keystore and glucose is shown alongside meals. **No dosing or treatment advice.** Verify against the user's own Nightscout instance. |
| **Samsung Health screenshots (OCR)** | ML Kit on-device text recognition can read them. | Implemented: on-device extraction, comparison with a logged session, and user approval before any change. |

## Measurements Leanline can't make

Fat oxidation, CO₂ exhaled, glycogen and body water can't be measured by a phone or a home scale. Leanline models them and labels them as estimates. Measuring them directly needs indirect calorimetry (CO₂/O₂ gas analysis), DEXA or isotope methods.

## Features needing extra devices, accounts or permissions

- Barcode scanner: Google Play services (code scanner module downloads on first use). No camera permission needed.
- Health Connect (Stage 2): the Health Connect app (built into Android 14+) and permissions you grant per data type.
- Smart-scale data: a VeSync account syncing to Samsung Health.
- Nightscout (Stage 3): your Nightscout URL and a read token.
- In-app updates: "Install unknown apps" permission for Leanline (asked once).


## Current limitations

- Automatic backups are encrypted and stored inside Leanline's private app storage. A user-selected folder/cloud provider and encrypted off-device copy are implemented through Android's Storage Access Framework; provider compatibility and restore need real-device verification. Optional passphrase-based portable encryption is implemented for off-device copies; without it, copies remain tied to the current Android Keystore installation.
- The assistant uses local deterministic analysis of saved records, including cross-factor context; it does not send personal data to an external AI service.
- Product comparison uses UK-confirmed Open Food Facts records. It does not show live supermarket prices or stock because a reliable, permitted feed is not available.
- Health Connect and Nightscout integrations still require real-device testing with the user's own apps, devices and permissions.
