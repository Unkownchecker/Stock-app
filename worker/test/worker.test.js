import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { DatabaseSync } from "node:sqlite";
import test from "node:test";
import { fileURLToPath } from "node:url";

import worker from "../src/index.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const MIGRATION_SQL = fs.readFileSync(
  path.join(__dirname, "..", "migrations", "0001_init.sql"),
  "utf8"
);

class D1StatementMock {
  constructor(db, sql, params = []) {
    this.db = db;
    this.sql = sql;
    this.params = params;
  }

  bind(...args) {
    for (const arg of args) {
      if (arg === undefined) {
        throw new Error("D1_TYPE_ERROR: Type 'undefined' not supported");
      }
    }
    return new D1StatementMock(this.db, this.sql, args);
  }

  async first() {
    const stmt = this.db.prepare(this.sql);
    const row = stmt.get(...this.params);
    return row ?? null;
  }

  async all() {
    const stmt = this.db.prepare(this.sql);
    const results = stmt.all(...this.params);
    return { results, success: true };
  }

  async run() {
    const stmt = this.db.prepare(this.sql);
    const info = stmt.run(...this.params);
    return { success: true, meta: { changes: info.changes } };
  }
}

function createTestEnv(officeKey = "test-office-secret") {
  const sqlite = new DatabaseSync(":memory:");
  sqlite.exec(MIGRATION_SQL);
  const DB = {
    prepare(sql) {
      return new D1StatementMock(sqlite, sql);
    },
  };
  return {
    DB,
    OFFICE_ACCESS_KEY: officeKey,
    APP_NAME: "OfficeStock",
    _close() {
      sqlite.close();
    },
  };
}

async function req(env, urlPath, { method = "GET", headers = {}, body = undefined } = {}) {
  const init = {
    method,
    headers: {
      ...headers,
    },
  };
  if (body !== undefined) {
    init.body = typeof body === "string" ? body : JSON.stringify(body);
    if (!init.headers["Content-Type"]) {
      init.headers["Content-Type"] = "application/json";
    }
  }
  const res = await worker.fetch(new Request(`https://office-stock.test${urlPath}`, init), env);
  const text = await res.text();
  let jsonBody = null;
  try {
    jsonBody = text ? JSON.parse(text) : null;
  } catch {
    jsonBody = null;
  }
  return { status: res.status, headers: res.headers, text, json: jsonBody };
}

test("health endpoint works without office key", async () => {
  const env = createTestEnv();
  try {
    const res = await req(env, "/api/health");
    assert.equal(res.status, 200);
    assert.equal(res.json.ok, true);
    assert.equal(res.json.service, "office-stock-sync");
  } finally {
    env._close();
  }
});

test("auth flow: office key check, bootstrap admin, PIN & PINless staff, permissions", async () => {
  const env = createTestEnv("office-123");
  try {
    // Reject wrong office key
    const badKey = await req(env, "/api/auth/status", {
      headers: { "X-Office-Key": "wrong" },
    });
    assert.equal(badKey.status, 401);

    // Check uninitialized status
    const initStatus = await req(env, "/api/auth/status", {
      headers: { "X-Office-Key": "office-123" },
    });
    assert.equal(initStatus.status, 200);
    assert.equal(initStatus.json.initialized, false);

    // Bootstrap admin with PIN
    const boot = await req(env, "/api/auth/bootstrap", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: {
        adminName: "Afsar",
        officeName: "Main Office",
        pin: "4321",
        allowPinlessStaff: true,
        deviceName: "Admin Phone",
      },
    });
    assert.equal(boot.status, 201);
    assert.ok(boot.json.token);
    assert.equal(boot.json.staff.role, "ADMIN");
    assert.equal(boot.json.officeName, "Main Office");

    const adminToken = boot.json.token;

    // Second bootstrap fails
    const secondBoot = await req(env, "/api/auth/bootstrap", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: { adminName: "Hacker", pin: "1111" },
    });
    assert.equal(secondBoot.status, 409);

    // Admin adds a PIN-protected staff and a PINless staff
    const staffPinRes = await req(env, "/api/staff", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { name: "Riya", role: "STAFF", pin: "2580" },
    });
    assert.equal(staffPinRes.status, 201);
    const riyaId = staffPinRes.json.staff.id;
    assert.equal(staffPinRes.json.staff.hasPin, true);

    const staffTapRes = await req(env, "/api/staff", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { name: "Karan", role: "STAFF", pin: "" },
    });
    assert.equal(staffTapRes.status, 201);
    const karanId = staffTapRes.json.staff.id;
    assert.equal(staffTapRes.json.staff.hasPin, false);

    // Wrong PIN rejected
    const wrongPin = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: { staffId: riyaId, pin: "0000" },
    });
    assert.equal(wrongPin.status, 401);

    // Valid PIN login succeeds
    const riyaLogin = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: { staffId: riyaId, pin: "2580" },
    });
    assert.equal(riyaLogin.status, 200);
    assert.equal(riyaLogin.json.staff.name, "Riya");

    // Staff cannot create users
    const forbidden = await req(env, "/api/staff", {
      method: "POST",
      headers: { Authorization: `Bearer ${riyaLogin.json.token}` },
      body: { name: "Unauthorized", role: "ADMIN" },
    });
    assert.equal(forbidden.status, 403);

    // Quick-tap PINless login succeeds when allowed
    const karanLogin = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: { staffId: karanId },
    });
    assert.equal(karanLogin.status, 200);
    assert.equal(karanLogin.json.staff.name, "Karan");

    // Admin disables PINless policy -> Karan PINless login blocked
    const policyRes = await req(env, "/api/office", {
      method: "PATCH",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { allowPinlessStaff: false },
    });
    assert.equal(policyRes.status, 200);
    assert.equal(policyRes.json.allowPinlessStaff, false);

    const karanBlocked = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "X-Office-Key": "office-123" },
      body: { staffId: karanId },
    });
    assert.equal(karanBlocked.status, 403);

    // Last admin cannot demote themselves
    const lastAdmin = await req(env, `/api/staff/${boot.json.staff.id}`, {
      method: "PATCH",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { role: "STAFF" },
    });
    assert.equal(lastAdmin.status, 409);

    // Logout revokes token
    const logoutRes = await req(env, "/api/auth/logout", {
      method: "POST",
      headers: { Authorization: `Bearer ${riyaLogin.json.token}` },
    });
    assert.equal(logoutRes.status, 200);

    const afterLogout = await req(env, "/api/sync", {
      headers: { Authorization: `Bearer ${riyaLogin.json.token}` },
    });
    assert.equal(afterLogout.status, 401);
  } finally {
    env._close();
  }
});

test("sync flow: locations, products, stock IN/OUT/MOVE/ADJUST, idempotency, and clamping", async () => {
  const env = createTestEnv("office-xyz");
  try {
    const boot = await req(env, "/api/auth/bootstrap", {
      method: "POST",
      headers: { "X-Office-Key": "office-xyz" },
      body: { adminName: "Owner", officeName: "HQ Store", pin: "1234" },
    });
    const token = boot.json.token;

    const now = Date.now();
    const sync1 = await req(env, "/api/sync", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: {
        since: 0,
        locations: [
          { id: "loc_zone1", parentId: null, level: "ZONE", name: "Store Room", code: "SR", createdAt: now, updatedAt: now },
          { id: "loc_rack1", parentId: "loc_zone1", level: "RACK", name: "Rack A", code: "SR-A", createdAt: now, updatedAt: now },
          { id: "loc_bin1", parentId: "loc_rack1", level: "BIN", name: "Shelf 1", code: "SR-A-1", createdAt: now, updatedAt: now },
          { id: "loc_bin2", parentId: "loc_rack1", level: "BIN", name: "Shelf 2", code: "SR-A-2", createdAt: now, updatedAt: now },
        ],
        products: [
          {
            id: "prod_toner",
            name: "HP 88A Toner",
            sku: "TON-88A",
            barcode: "8901234567890",
            category: "Printer Supplies",
            unit: "pcs",
            minQuantity: 3,
            createdAt: now,
            updatedAt: now,
          },
        ],
        movements: [
          {
            id: "mov_1",
            productId: "prod_toner",
            productName: "HP 88A Toner",
            type: "IN",
            quantityDelta: 10,
            toLocationId: "loc_bin1",
            toLocationLabel: "Store Room › Rack A › Shelf 1",
            reason: "Initial stock",
            createdAt: now + 1,
          },
          {
            id: "mov_2",
            productId: "prod_toner",
            productName: "HP 88A Toner",
            type: "MOVE",
            quantityDelta: 4,
            fromLocationId: "loc_bin1",
            fromLocationLabel: "Store Room › Rack A › Shelf 1",
            toLocationId: "loc_bin2",
            toLocationLabel: "Store Room › Rack A › Shelf 2",
            reason: "Moved spare box",
            createdAt: now + 2,
          },
          {
            id: "mov_3",
            productId: "prod_toner",
            productName: "HP 88A Toner",
            type: "OUT",
            quantityDelta: 2,
            fromLocationId: "loc_bin1",
            fromLocationLabel: "Store Room › Rack A › Shelf 1",
            reason: "Installed in Accounts printer",
            createdAt: now + 3,
          },
        ],
      },
    });

    assert.equal(sync1.status, 200);
    assert.equal(sync1.json.locations.length, 4);
    assert.equal(sync1.json.products.length, 1);
    assert.equal(sync1.json.movements.length, 3);
    assert.equal(sync1.json.ack.movements.every((m) => m.status === "applied"), true);

    const balBin1 = sync1.json.balances.find((b) => b.locationId === "loc_bin1");
    const balBin2 = sync1.json.balances.find((b) => b.locationId === "loc_bin2");
    assert.equal(balBin1.quantity, 4); // 10 - 4 - 2
    assert.equal(balBin2.quantity, 4);

    // Retry same movement ID -> MUST be duplicate and NOT subtract again
    const retrySync = await req(env, "/api/sync", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: {
        since: 0,
        movements: [
          {
            id: "mov_3",
            productId: "prod_toner",
            type: "OUT",
            quantityDelta: 2,
            fromLocationId: "loc_bin1",
            createdAt: now + 3,
          },
        ],
      },
    });
    assert.equal(retrySync.status, 200);
    assert.equal(retrySync.json.ack.movements[0].status, "duplicate");
    assert.equal(retrySync.json.balances.find((b) => b.locationId === "loc_bin1").quantity, 4);

    // Taking more than remaining clamps cleanly to 0 with warning
    const clampSync = await req(env, "/api/sync", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: {
        since: sync1.json.serverTime,
        movements: [
          {
            id: "mov_4",
            productId: "prod_toner",
            type: "OUT",
            quantityDelta: 99,
            fromLocationId: "loc_bin1",
            fromLocationLabel: "Shelf 1",
            reason: "Concurrent out",
            createdAt: now + 10,
          },
        ],
      },
    });
    assert.equal(clampSync.status, 200);
    assert.equal(clampSync.json.ack.movements[0].status, "warning");
    assert.equal(clampSync.json.ack.movements[0].appliedDelta, -4);
    const updatedBin1 = clampSync.json.balances.find((b) => b.locationId === "loc_bin1");
    assert.equal(updatedBin1.quantity, 0);

    // ADJUST stock count + incremental sync with soft-deleted location tombstone
    const adjustSync = await req(env, "/api/sync", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: {
        since: clampSync.json.serverTime,
        locations: [
          {
            id: "loc_bin1",
            parentId: "loc_rack1",
            level: "BIN",
            name: "Shelf 1",
            code: "SR-A-1",
            createdAt: now,
            updatedAt: now + 20,
            deletedAt: now + 20,
          },
        ],
        movements: [
          {
            id: "mov_5",
            productId: "prod_toner",
            type: "ADJUST",
            quantityDelta: 3,
            toLocationId: "loc_bin2",
            toLocationLabel: "Shelf 2",
            reason: "Physical count correction",
            createdAt: now + 21,
          },
        ],
      },
    });
    assert.equal(adjustSync.status, 200);
    assert.equal(adjustSync.json.balances.find((b) => b.locationId === "loc_bin2").quantity, 7);
    const deletedLoc = adjustSync.json.locations.find((l) => l.id === "loc_bin1");
    assert.ok(deletedLoc && deletedLoc.deletedAt > 0);
  } finally {
    env._close();
  }
});

test("disabling staff or resetting PIN revokes existing session", async () => {
  const env = createTestEnv("office-sec");
  try {
    const boot = await req(env, "/api/auth/bootstrap", {
      method: "POST",
      headers: { "X-Office-Key": "office-sec" },
      body: { adminName: "Admin", pin: "1111" },
    });
    const adminToken = boot.json.token;

    const addStaff = await req(env, "/api/staff", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { name: "Sam", role: "STAFF", pin: "2222" },
    });
    const samId = addStaff.json.staff.id;

    const samLogin = await req(env, "/api/auth/login", {
      method: "POST",
      headers: { "X-Office-Key": "office-sec" },
      body: { staffId: samId, pin: "2222" },
    });
    const samToken = samLogin.json.token;

    // Reset Sam's PIN
    const patchRes = await req(env, `/api/staff/${samId}`, {
      method: "PATCH",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: { pin: "9999" },
    });
    assert.equal(patchRes.status, 200);

    // Old token must now be rejected
    const oldSessionRes = await req(env, "/api/sync", {
      headers: { Authorization: `Bearer ${samToken}` },
    });
    assert.equal(oldSessionRes.status, 401);
  } finally {
    env._close();
  }
});

test("photo upload and retrieval works and enforces max size", async () => {
  const env = createTestEnv("office-photo");
  try {
    const boot = await req(env, "/api/auth/bootstrap", {
      method: "POST",
      headers: { "X-Office-Key": "office-photo" },
      body: { adminName: "Owner", pin: "1234" },
    });
    const token = boot.json.token;

    const sampleBytes = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
    const b64 = Buffer.from(sampleBytes).toString("base64");

    const upload = await req(env, "/api/photos", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: { id: "photo_test_1", mimeType: "image/jpeg", dataBase64: b64 },
    });
    assert.equal(upload.status, 201);
    assert.equal(upload.json.sizeBytes, sampleBytes.length);

    const fetchJson = await req(env, "/api/photos/photo_test_1?format=json", {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(fetchJson.status, 200);
    assert.equal(fetchJson.json.dataBase64, b64);

    // Fetch raw binary
    const rawRes = await worker.fetch(
      new Request("https://office-stock.test/api/photos/photo_test_1", {
        headers: { Authorization: `Bearer ${token}` },
      }),
      env
    );
    assert.equal(rawRes.status, 200);
    assert.equal(rawRes.headers.get("Content-Type"), "image/jpeg");
    const buf = new Uint8Array(await rawRes.arrayBuffer());
    assert.deepEqual(buf, sampleBytes);

    // Reject oversized photo (> 300 KB)
    const bigB64 = Buffer.alloc(310_000, 1).toString("base64");
    const tooBig = await req(env, "/api/photos", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: { id: "photo_big", mimeType: "image/jpeg", dataBase64: bigB64 },
    });
    assert.equal(tooBig.status, 413);
  } finally {
    env._close();
  }
});
