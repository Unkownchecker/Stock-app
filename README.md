# OfficeStock — Office Inventory & Location Tracker

OfficeStock is a multi-user Android app (Kotlin + Jetpack Compose) backed by a free-tier Cloudflare Workers + D1 SQLite sync server so office staff can track **how much stock is available** and **the exact Room › Rack/Cabinet › Shelf/Bin where each item is kept**.

## Repository Layout

- [`android/`](android/) — Offline-first Android mobile app (Kotlin, Jetpack Compose, Room SQLite, CameraX + ML Kit barcode/QR scanner, ZXing QR label generator, Coil photos, OkHttp sync)
- [`worker/`](worker/) — Cloudflare Worker + D1 SQLite sync backend (`src/`, `migrations/0001_init.sql`, `test/worker.test.js`)

## Key Features

- **Structured Storage Locations**: Organize your office by **Room / Zone → Rack / Cabinet → Shelf / Bin** with photos and printable QR labels (`OFFICESTOCK:LOC:<id>`).
- **Exact Location Tracking**: See every shelf holding a product, move units between shelves, and scan any shelf QR code to see everything stored there.
- **Offline-First + Multi-Phone Cloud Sync**: Works even in storerooms with weak signal via local Room storage and automatically syncs idempotent stock movements (`IN`, `OUT`, `MOVE`, `ADJUST`) across phones via Cloudflare D1.
- **Camera Barcode & QR Scanner**: Scan product barcodes to check stock or take/add units, scan shelf QR labels to open locations, or scan an **Office Pairing QR** to set up another phone in seconds.
- **Product & Shelf Photos**: Compressed automatically on-device and synced through Cloudflare D1.
- **Staff Roles & Flexible Login**: Supports Admin and Staff roles, 4–8 digit PIN login, or 1-tap quick-tap staff selection (configurable by Admin).
- **Low-Stock Alerts & Exports**: Highlight low/out-of-stock items, inspect full movement audit history, and export Excel-ready CSV reports or JSON backups.

## Quick Start

### 1. Cloudflare Backend (`worker/`)
See [`worker/DEPLOY.md`](worker/DEPLOY.md) for full deployment steps (`wrangler login`, `wrangler d1 create office-stock-db`, `wrangler secret put OFFICE_ACCESS_KEY`, `wrangler deploy`).

Run backend tests locally:
```powershell
cd worker
node --test test/*.test.js
```

### 2. Android App (`android/`)
Run unit tests and build APKs:
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
```
