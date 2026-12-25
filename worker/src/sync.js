import { getOfficeSettings, requireAuth, serializeStaff } from "./auth.js";
import { decodeBase64ToBytes } from "./crypto.js";
import { cleanInt, cleanText, errorJson, isValidId, json, readJsonBody } from "./http.js";

const VALID_LEVELS = new Set(["ZONE", "RACK", "BIN"]);
const VALID_MOVEMENT_TYPES = new Set(["IN", "OUT", "MOVE", "ADJUST"]);
const ALLOWED_IMAGE_MIME = new Set(["image/jpeg", "image/png", "image/webp"]);
const MAX_PHOTO_BYTES = 300_000;

function serializeLocation(row) {
  return {
    id: row.id,
    parentId: row.parent_id ?? null,
    level: row.level,
    name: row.name,
    code: row.code || "",
    qrCode: row.qr_code,
    notes: row.notes || "",
    photoId: row.photo_id ?? null,
    createdAt: Number(row.created_at),
    updatedAt: Number(row.updated_at),
    deletedAt: row.deleted_at != null ? Number(row.deleted_at) : null,
  };
}

function serializeProduct(row) {
  return {
    id: row.id,
    name: row.name,
    sku: row.sku || "",
    barcode: row.barcode || "",
    category: row.category || "General",
    unit: row.unit || "pcs",
    minQuantity: Number(row.min_quantity || 0),
    notes: row.notes || "",
    photoId: row.photo_id ?? null,
    createdAt: Number(row.created_at),
    updatedAt: Number(row.updated_at),
    deletedAt: row.deleted_at != null ? Number(row.deleted_at) : null,
  };
}

function serializeBalance(row) {
  return {
    id: row.id,
    productId: row.product_id,
    locationId: row.location_id,
    quantity: Number(row.quantity || 0),
    updatedAt: Number(row.updated_at),
  };
}

function serializeMovement(row) {
  return {
    id: row.id,
    productId: row.product_id,
    productName: row.product_name,
    type: row.type,
    quantityDelta: Number(row.quantity_delta),
    fromLocationId: row.from_location_id ?? null,
    fromLocationLabel: row.from_location_label || "",
    toLocationId: row.to_location_id ?? null,
    toLocationLabel: row.to_location_label || "",
    reason: row.reason || "",
    staffId: row.staff_id,
    staffName: row.staff_name,
    createdAt: Number(row.created_at),
  };
}

async function upsertLocation(db, raw, now) {
  if (!raw || !isValidId(raw.id)) {
    return { status: "rejected", id: raw?.id ?? "", reason: "Invalid location id" };
  }
  const name = cleanText(raw.name, 100);
  const level = VALID_LEVELS.has(raw.level) ? raw.level : "ZONE";
  if (!name && raw.deletedAt == null) {
    return { status: "rejected", id: raw.id, reason: "Location name is required" };
  }
  const updatedAt = Math.max(0, cleanInt(raw.updatedAt, now));
  const existing = await db.prepare("SELECT * FROM locations WHERE id = ?").bind(raw.id).first();
  if (existing && Number(existing.updated_at) > updatedAt) {
    return { status: "stale", id: raw.id };
  }

  const parentId = raw.parentId && isValidId(raw.parentId) && raw.parentId !== raw.id ? raw.parentId : null;
  const code = cleanText(raw.code, 40);
  const qrCode = cleanText(raw.qrCode, 120) || `OFFICESTOCK:LOC:${raw.id}`;
  const notes = cleanText(raw.notes, 400);
  const photoId = raw.photoId && isValidId(raw.photoId) ? raw.photoId : null;
  const createdAt = existing ? Number(existing.created_at) : Math.max(0, cleanInt(raw.createdAt, updatedAt));
  const deletedAt = raw.deletedAt != null ? Math.max(0, cleanInt(raw.deletedAt, updatedAt)) : null;

  await db
    .prepare(
      `INSERT INTO locations (id, parent_id, level, name, code, qr_code, notes, photo_id, created_at, updated_at, deleted_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         parent_id = excluded.parent_id,
         level = excluded.level,
         name = excluded.name,
         code = excluded.code,
         qr_code = excluded.qr_code,
         notes = excluded.notes,
         photo_id = excluded.photo_id,
         updated_at = excluded.updated_at,
         deleted_at = excluded.deleted_at`
    )
    .bind(
      raw.id,
      parentId,
      level,
      name || existing?.name || "Unnamed",
      code,
      qrCode,
      notes,
      photoId,
      createdAt,
      updatedAt,
      deletedAt
    )
    .run();

  return { status: "applied", id: raw.id };
}

async function upsertProduct(db, raw, now) {
  if (!raw || !isValidId(raw.id)) {
    return { status: "rejected", id: raw?.id ?? "", reason: "Invalid product id" };
  }
  const name = cleanText(raw.name, 140);
  if (!name && raw.deletedAt == null) {
    return { status: "rejected", id: raw.id, reason: "Product name is required" };
  }
  const updatedAt = Math.max(0, cleanInt(raw.updatedAt, now));
  const existing = await db.prepare("SELECT * FROM products WHERE id = ?").bind(raw.id).first();
  if (existing && Number(existing.updated_at) > updatedAt) {
    return { status: "stale", id: raw.id };
  }

  const sku = cleanText(raw.sku, 60);
  const barcode = cleanText(raw.barcode, 120);
  const category = cleanText(raw.category, 60) || "General";
  const unit = cleanText(raw.unit, 24) || "pcs";
  const minQuantity = Math.max(0, cleanInt(raw.minQuantity, 0));
  const notes = cleanText(raw.notes, 500);
  const photoId = raw.photoId && isValidId(raw.photoId) ? raw.photoId : null;
  const createdAt = existing ? Number(existing.created_at) : Math.max(0, cleanInt(raw.createdAt, updatedAt));
  const deletedAt = raw.deletedAt != null ? Math.max(0, cleanInt(raw.deletedAt, updatedAt)) : null;

  await db
    .prepare(
      `INSERT INTO products (id, name, sku, barcode, category, unit, min_quantity, notes, photo_id, created_at, updated_at, deleted_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         name = excluded.name,
         sku = excluded.sku,
         barcode = excluded.barcode,
         category = excluded.category,
         unit = excluded.unit,
         min_quantity = excluded.min_quantity,
         notes = excluded.notes,
         photo_id = excluded.photo_id,
         updated_at = excluded.updated_at,
         deleted_at = excluded.deleted_at`
    )
    .bind(
      raw.id,
      name || existing?.name || "Unnamed",
      sku,
      barcode,
      category,
      unit,
      minQuantity,
      notes,
      photoId,
      createdAt,
      updatedAt,
      deletedAt
    )
    .run();

  return { status: "applied", id: raw.id };
}

async function getBalanceQty(db, productId, locationId) {
  const row = await db
    .prepare("SELECT quantity FROM stock_balances WHERE product_id = ? AND location_id = ?")
    .bind(productId, locationId)
    .first();
  return row ? Number(row.quantity) : 0;
}

async function setBalanceQty(db, productId, locationId, quantity, now) {
  const balanceId = `${productId}::${locationId}`;
  const safeQty = Math.max(0, Math.trunc(quantity));
  await db
    .prepare(
      `INSERT INTO stock_balances (id, product_id, location_id, quantity, updated_at)
       VALUES (?, ?, ?, ?, ?)
       ON CONFLICT(product_id, location_id) DO UPDATE SET
         quantity = excluded.quantity,
         updated_at = excluded.updated_at`
    )
    .bind(balanceId, productId, locationId, safeQty, now)
    .run();
  return safeQty;
}

async function applyMovement(db, raw, staff, now) {
  if (!raw || !isValidId(raw.id) || !isValidId(raw.productId)) {
    return { status: "rejected", id: raw?.id ?? "", reason: "Invalid movement or product id" };
  }
  if (!VALID_MOVEMENT_TYPES.has(raw.type)) {
    return { status: "rejected", id: raw.id, reason: "Invalid movement type" };
  }

  const existing = await db.prepare("SELECT id FROM stock_movements WHERE id = ?").bind(raw.id).first();
  if (existing) {
    return { status: "duplicate", id: raw.id };
  }

  const productRow = await db.prepare("SELECT name FROM products WHERE id = ?").bind(raw.productId).first();
  const productName = cleanText(raw.productName, 140) || productRow?.name || "Unknown Product";
  const createdAt = Math.max(0, cleanInt(raw.createdAt, now));
  const reason = cleanText(raw.reason, 250);
  const fromLocationId = raw.fromLocationId && isValidId(raw.fromLocationId) ? raw.fromLocationId : null;
  const toLocationId = raw.toLocationId && isValidId(raw.toLocationId) ? raw.toLocationId : null;
  const fromLocationLabel = cleanText(raw.fromLocationLabel, 140);
  const toLocationLabel = cleanText(raw.toLocationLabel, 140);
  const rawDelta = cleanInt(raw.quantityDelta, 0);

  let appliedDelta = 0;
  let warning = null;

  if (raw.type === "IN") {
    const qty = Math.abs(rawDelta);
    if (!toLocationId || qty <= 0) {
      return { status: "rejected", id: raw.id, reason: "Stock IN requires toLocationId and positive quantity" };
    }
    const current = await getBalanceQty(db, raw.productId, toLocationId);
    await setBalanceQty(db, raw.productId, toLocationId, current + qty, now);
    appliedDelta = qty;
  } else if (raw.type === "OUT") {
    const qty = Math.abs(rawDelta);
    if (!fromLocationId || qty <= 0) {
      return { status: "rejected", id: raw.id, reason: "Stock OUT requires fromLocationId and positive quantity" };
    }
    const current = await getBalanceQty(db, raw.productId, fromLocationId);
    const actualOut = Math.min(current, qty);
    await setBalanceQty(db, raw.productId, fromLocationId, current - actualOut, now);
    appliedDelta = -actualOut;
    if (actualOut < qty) {
      warning = `Requested ${qty} out from ${fromLocationLabel || fromLocationId}, but only ${current} remained.`;
    }
  } else if (raw.type === "MOVE") {
    const qty = Math.abs(rawDelta);
    if (!fromLocationId || !toLocationId || fromLocationId === toLocationId || qty <= 0) {
      return { status: "rejected", id: raw.id, reason: "MOVE requires distinct from/to locations and positive quantity" };
    }
    const sourceCurrent = await getBalanceQty(db, raw.productId, fromLocationId);
    const actualMoved = Math.min(sourceCurrent, qty);
    await setBalanceQty(db, raw.productId, fromLocationId, sourceCurrent - actualMoved, now);
    const targetCurrent = await getBalanceQty(db, raw.productId, toLocationId);
    await setBalanceQty(db, raw.productId, toLocationId, targetCurrent + actualMoved, now);
    appliedDelta = actualMoved;
    if (actualMoved < qty) {
      warning = `Requested moving ${qty}, but only ${sourceCurrent} remained at source.`;
    }
  } else if (raw.type === "ADJUST") {
    const targetLoc = toLocationId || fromLocationId;
    if (!targetLoc) {
      return { status: "rejected", id: raw.id, reason: "ADJUST requires a location" };
    }
    const current = await getBalanceQty(db, raw.productId, targetLoc);
    const nextQty = Math.max(0, current + rawDelta);
    appliedDelta = nextQty - current;
    await setBalanceQty(db, raw.productId, targetLoc, nextQty, now);
  }

  await db
    .prepare(
      `INSERT INTO stock_movements (
        id, product_id, product_name, type, quantity_delta,
        from_location_id, from_location_label, to_location_id, to_location_label,
        reason, staff_id, staff_name, created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .bind(
      raw.id,
      raw.productId,
      productName,
      raw.type,
      appliedDelta,
      fromLocationId,
      fromLocationLabel,
      toLocationId,
      toLocationLabel,
      reason,
      staff.id,
      staff.name,
      createdAt
    )
    .run();

  return warning ? { status: "warning", id: raw.id, warning, appliedDelta } : { status: "applied", id: raw.id, appliedDelta };
}

async function buildSnapshot(db, since) {
  const serverTime = Date.now();
  const isFull = !Number.isFinite(since) || since <= 0;

  const [locationsRes, productsRes, balancesRes, movementsRes, staffRes, officeSettings] = await Promise.all([
    isFull
      ? db.prepare("SELECT * FROM locations WHERE deleted_at IS NULL ORDER BY level, name").all()
      : db.prepare("SELECT * FROM locations WHERE updated_at >= ? ORDER BY updated_at ASC").bind(since).all(),
    isFull
      ? db.prepare("SELECT * FROM products WHERE deleted_at IS NULL ORDER BY name").all()
      : db.prepare("SELECT * FROM products WHERE updated_at >= ? ORDER BY updated_at ASC").bind(since).all(),
    isFull
      ? db.prepare("SELECT * FROM stock_balances WHERE quantity > 0").all()
      : db.prepare("SELECT * FROM stock_balances WHERE updated_at >= ?").bind(since).all(),
    isFull
      ? db.prepare("SELECT * FROM stock_movements ORDER BY created_at DESC LIMIT 1000").all()
      : db.prepare("SELECT * FROM stock_movements WHERE created_at >= ? ORDER BY created_at DESC LIMIT 1000").bind(since).all(),
    db.prepare("SELECT id, name, role, has_pin, active, created_at, updated_at FROM staff_users ORDER BY name ASC").all(),
    getOfficeSettings(db),
  ]);

  return {
    fullSync: isFull,
    serverTime,
    officeSettings,
    staff: (staffRes.results || []).map(serializeStaff),
    locations: (locationsRes.results || []).map(serializeLocation),
    products: (productsRes.results || []).map(serializeProduct),
    balances: (balancesRes.results || []).map(serializeBalance),
    movements: (movementsRes.results || []).map(serializeMovement),
  };
}

export async function handleSyncPull(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  const url = new URL(request.url);
  const since = cleanInt(url.searchParams.get("since"), 0);
  const snapshot = await buildSnapshot(env.DB, since);
  return json(snapshot);
}

export async function handleSyncPushAndPull(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  const body = await readJsonBody(request);
  const now = Date.now();
  const since = cleanInt(body.since, 0);

  const locationResults = [];
  if (Array.isArray(body.locations)) {
    for (const loc of body.locations) {
      locationResults.push(await upsertLocation(env.DB, loc, now));
    }
  }

  const productResults = [];
  if (Array.isArray(body.products)) {
    for (const prod of body.products) {
      productResults.push(await upsertProduct(env.DB, prod, now));
    }
  }

  const movementResults = [];
  if (Array.isArray(body.movements)) {
    const sorted = [...body.movements].sort(
      (a, b) => cleanInt(a?.createdAt, 0) - cleanInt(b?.createdAt, 0)
    );
    for (const mov of sorted) {
      movementResults.push(await applyMovement(env.DB, mov, auth.staff, now));
    }
  }

  const snapshot = await buildSnapshot(env.DB, since);
  return json({
    ...snapshot,
    ack: {
      locations: locationResults,
      products: productResults,
      movements: movementResults,
    },
  });
}

export async function handleUploadPhoto(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  const body = await readJsonBody(request, 600_000);
  const id = isValidId(body.id) ? body.id : crypto.randomUUID();
  const mimeType = ALLOWED_IMAGE_MIME.has(body.mimeType) ? body.mimeType : "image/jpeg";
  const rawB64 = typeof body.dataBase64 === "string" ? body.dataBase64.trim() : "";
  if (!rawB64) {
    return errorJson(400, "dataBase64 is required", "VALIDATION_ERROR");
  }

  let bytes;
  try {
    bytes = decodeBase64ToBytes(rawB64);
  } catch {
    return errorJson(400, "Invalid base64 image data", "INVALID_BASE64");
  }
  if (bytes.length === 0 || bytes.length > MAX_PHOTO_BYTES) {
    return errorJson(413, `Photo must be <= ${MAX_PHOTO_BYTES} bytes`, "PHOTO_TOO_LARGE");
  }

  const now = Date.now();
  await env.DB
    .prepare(
      `INSERT INTO photos (id, mime_type, data_base64, size_bytes, created_by_staff_id, created_at)
       VALUES (?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO NOTHING`
    )
    .bind(id, mimeType, rawB64, bytes.length, auth.staff.id, now)
    .run();

  return json({ id, mimeType, sizeBytes: bytes.length }, 201);
}

export async function handleGetPhoto(request, env, photoId) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  if (!isValidId(photoId)) {
    return errorJson(400, "Invalid photo id", "VALIDATION_ERROR");
  }

  const row = await env.DB
    .prepare("SELECT id, mime_type, data_base64, size_bytes, created_at FROM photos WHERE id = ?")
    .bind(photoId)
    .first();

  if (!row) {
    return errorJson(404, "Photo not found", "NOT_FOUND");
  }

  const url = new URL(request.url);
  if (url.searchParams.get("format") === "json") {
    return json({
      id: row.id,
      mimeType: row.mime_type,
      dataBase64: row.data_base64,
      sizeBytes: Number(row.size_bytes),
    });
  }

  const bytes = decodeBase64ToBytes(row.data_base64);
  return new Response(bytes, {
    status: 200,
    headers: {
      "Content-Type": row.mime_type || "image/jpeg",
      "Cache-Control": "private, max-age=31536000, immutable",
      "Access-Control-Allow-Origin": "*",
    },
  });
}
