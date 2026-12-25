# OfficeStock — Cloudflare Workers + D1 Deployment Guide

This backend runs on Cloudflare's free tier (**Workers + D1 SQLite**) and handles:
- Office Access Key protection (`OFFICE_ACCESS_KEY` stored as a Cloudflare Worker secret)
- Staff profiles with `ADMIN` and `STAFF` roles, optional PBKDF2-HMAC-SHA256 4–8 digit PINs (or 1-tap quick-tap staff login when allowed by Admin)
- Revocable bearer sessions in D1
- Multi-device offline-first sync (`POST /api/sync`, `GET /api/sync`) with idempotent stock movements (`IN`, `OUT`, `MOVE`, `ADJUST`)
- Product & storage location compressed photo storage (`POST /api/photos`, `GET /api/photos/:id`)

## Local Development & Tests

From `d:\AI\stock app\worker`:

1. Run automated unit & API tests:
   ```powershell
   D:\AI\Languages\Nodejs\node.exe --test test/*.test.js
   ```

2. Copy `.dev.vars.example` to `.dev.vars` and test locally with Wrangler:
   ```powershell
   D:\AI\Languages\Nodejs\npm.cmd install --cache "D:\AI\Cache\npm-cache"
   D:\AI\Languages\Nodejs\npm.cmd run db:migrate:local
   D:\AI\Languages\Nodejs\npm.cmd run dev
   ```

## Deploy to Cloudflare (Free Tier)

1. Ensure Wrangler is authenticated (`npx wrangler login` if needed).
2. Create the D1 database:
   ```powershell
   D:\AI\Languages\Nodejs\npx.cmd wrangler d1 create office-stock-db
   ```
3. Paste the printed `database_id` into `wrangler.toml`.
4. Apply the schema migration remotely:
   ```powershell
   D:\AI\Languages\Nodejs\npm.cmd run db:migrate:remote
   ```
5. Set the Office Access Key secret (used when pairing phones to your office):
   ```powershell
   D:\AI\Languages\Nodejs\npx.cmd wrangler secret put OFFICE_ACCESS_KEY
   ```
6. Deploy the Worker:
   ```powershell
   D:\AI\Languages\Nodejs\npm.cmd run deploy
   ```
7. Copy your `https://office-stock-sync.<your-subdomain>.workers.dev` URL and enter it (plus your `OFFICE_ACCESS_KEY`) in the OfficeStock Android app, then use **Pair Another Phone** QR code for other staff phones!
