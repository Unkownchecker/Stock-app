import {
  generateSessionToken,
  hashPin,
  sha256Hex,
  timingSafeEqualStr,
  verifyPin,
} from "./crypto.js";
import { cleanText, errorJson, isValidId, json, readJsonBody } from "./http.js";

const SESSION_TTL_MS = 90 * 24 * 60 * 60 * 1000;

export function requireOfficeKey(request, env) {
  const configuredKey = typeof env.OFFICE_ACCESS_KEY === "string" ? env.OFFICE_ACCESS_KEY.trim() : "";
  if (!configuredKey) {
    return errorJson(500, "Server missing OFFICE_ACCESS_KEY configuration", "SERVER_MISCONFIGURED");
  }
  const provided = request.headers.get("X-Office-Key")?.trim() || "";
  if (!provided || !timingSafeEqualStr(provided, configuredKey)) {
    return errorJson(401, "Invalid office access key", "INVALID_OFFICE_KEY");
  }
  return null;
}

export async function getOfficeSettings(db) {
  const rows = await db.prepare("SELECT key, value FROM office_settings").all();
  const map = new Map((rows.results || []).map((r) => [r.key, r.value]));
  return {
    officeName: map.get("office_name") || "My Office",
    allowPinlessStaff: map.get("allow_pinless_staff") !== "0",
  };
}

async function setOfficeSetting(db, key, value, now) {
  await db
    .prepare(
      `INSERT INTO office_settings (key, value, updated_at)
       VALUES (?, ?, ?)
       ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
    )
    .bind(key, String(value), now)
    .run();
}

export function serializeStaff(row) {
  return {
    id: row.id,
    name: row.name,
    role: row.role,
    hasPin: Number(row.has_pin) === 1,
    active: Number(row.active) === 1,
    createdAt: Number(row.created_at),
    updatedAt: Number(row.updated_at),
  };
}

function validatePinFormat(pin) {
  return typeof pin === "string" && /^\d{4,8}$/.test(pin);
}

async function createSession(db, staffId, deviceName, now) {
  const token = generateSessionToken();
  const tokenHash = await sha256Hex(token);
  const expiresAt = now + SESSION_TTL_MS;
  await db
    .prepare(
      `INSERT INTO sessions (token_hash, staff_id, device_name, created_at, expires_at, revoked)
       VALUES (?, ?, ?, ?, ?, 0)`
    )
    .bind(tokenHash, staffId, cleanText(deviceName, 80), now, expiresAt)
    .run();
  return { token, expiresAt };
}

export async function requireAuth(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return { error: errorJson(401, "Missing bearer token", "UNAUTHORIZED") };
  }
  const token = authHeader.slice(7).trim();
  if (!token) {
    return { error: errorJson(401, "Missing bearer token", "UNAUTHORIZED") };
  }
  const tokenHash = await sha256Hex(token);
  const now = Date.now();
  const row = await dbFindSessionWithStaff(env.DB, tokenHash);
  if (!row) {
    return { error: errorJson(401, "Session not found", "INVALID_SESSION") };
  }
  if (Number(row.revoked) === 1 || Number(row.expires_at) <= now) {
    return { error: errorJson(401, "Session expired or revoked", "SESSION_EXPIRED") };
  }
  if (Number(row.staff_active) !== 1) {
    return { error: errorJson(403, "Staff account is disabled", "STAFF_DISABLED") };
  }
  return {
    tokenHash,
    staff: {
      id: row.staff_id,
      name: row.staff_name,
      role: row.staff_role,
      hasPin: Number(row.staff_has_pin) === 1,
      active: true,
    },
  };
}

async function dbFindSessionWithStaff(db, tokenHash) {
  return db
    .prepare(
      `SELECT s.token_hash, s.staff_id, s.expires_at, s.revoked,
              u.name AS staff_name, u.role AS staff_role, u.has_pin AS staff_has_pin, u.active AS staff_active
       FROM sessions s
       JOIN staff_users u ON u.id = s.staff_id
       WHERE s.token_hash = ?`
    )
    .bind(tokenHash)
    .first();
}

export async function handleAuthStatus(request, env) {
  const keyError = requireOfficeKey(request, env);
  if (keyError) return keyError;

  const countRow = await env.DB.prepare("SELECT COUNT(*) AS cnt FROM staff_users").first();
  const staffCount = Number(countRow?.cnt || 0);
  const settings = await getOfficeSettings(env.DB);
  return json({
    initialized: staffCount > 0,
    staffCount,
    officeName: settings.officeName,
    allowPinlessStaff: settings.allowPinlessStaff,
  });
}

export async function handleAuthStaffList(request, env) {
  const keyError = requireOfficeKey(request, env);
  if (keyError) return keyError;

  const rows = await env.DB
    .prepare("SELECT id, name, role, has_pin, active, created_at, updated_at FROM staff_users WHERE active = 1 ORDER BY role ASC, name ASC")
    .all();
  const settings = await getOfficeSettings(env.DB);
  return json({
    officeName: settings.officeName,
    allowPinlessStaff: settings.allowPinlessStaff,
    staff: (rows.results || []).map(serializeStaff),
  });
}

export async function handleBootstrap(request, env) {
  const keyError = requireOfficeKey(request, env);
  if (keyError) return keyError;

  const body = await readJsonBody(request);
  const countRow = await env.DB.prepare("SELECT COUNT(*) AS cnt FROM staff_users").first();
  if (Number(countRow?.cnt || 0) > 0) {
    return errorJson(409, "Office workspace is already initialized", "ALREADY_INITIALIZED");
  }

  const adminName = cleanText(body.adminName, 60);
  const officeName = cleanText(body.officeName, 80) || "My Office";
  const pin = typeof body.pin === "string" ? body.pin.trim() : "";
  const allowPinlessStaff = body.allowPinlessStaff !== false;
  const deviceName = cleanText(body.deviceName, 80);

  if (!adminName) {
    return errorJson(400, "Admin name is required", "VALIDATION_ERROR");
  }
  if (pin && !validatePinFormat(pin)) {
    return errorJson(400, "PIN must be 4 to 8 digits", "INVALID_PIN_FORMAT");
  }

  const now = Date.now();
  const adminId = crypto.randomUUID();
  const pinHash = pin ? await hashPin(pin) : null;

  await env.DB
    .prepare(
      `INSERT INTO staff_users (id, name, role, has_pin, pin_hash, active, created_at, updated_at)
       VALUES (?, ?, 'ADMIN', ?, ?, 1, ?, ?)`
    )
    .bind(adminId, adminName, pin ? 1 : 0, pinHash, now, now)
    .run();

  await setOfficeSetting(env.DB, "office_name", officeName, now);
  await setOfficeSetting(env.DB, "allow_pinless_staff", allowPinlessStaff ? "1" : "0", now);

  const session = await createSession(env.DB, adminId, deviceName, now);
  return json(
    {
      token: session.token,
      expiresAt: session.expiresAt,
      officeName,
      allowPinlessStaff,
      staff: {
        id: adminId,
        name: adminName,
        role: "ADMIN",
        hasPin: Boolean(pin),
        active: true,
      },
    },
    201
  );
}

export async function handleLogin(request, env) {
  const keyError = requireOfficeKey(request, env);
  if (keyError) return keyError;

  const body = await readJsonBody(request);
  const staffId = cleanText(body.staffId, 80);
  const pin = typeof body.pin === "string" ? body.pin.trim() : "";
  const deviceName = cleanText(body.deviceName, 80);

  if (!staffId) {
    return errorJson(400, "staffId is required", "VALIDATION_ERROR");
  }

  const user = await env.DB
    .prepare("SELECT id, name, role, has_pin, pin_hash, active FROM staff_users WHERE id = ?")
    .bind(staffId)
    .first();

  if (!user || Number(user.active) !== 1) {
    return errorJson(404, "Active staff user not found", "STAFF_NOT_FOUND");
  }

  const settings = await getOfficeSettings(env.DB);
  if (Number(user.has_pin) === 1) {
    if (!pin) {
      return errorJson(401, "PIN is required for this staff member", "PIN_REQUIRED");
    }
    const valid = await verifyPin(pin, user.pin_hash);
    if (!valid) {
      return errorJson(401, "Incorrect PIN", "INVALID_PIN");
    }
  } else if (!settings.allowPinlessStaff) {
    return errorJson(403, "PINless quick sign-in is disabled by Admin", "PIN_POLICY_REQUIRED");
  }

  const now = Date.now();
  const session = await createSession(env.DB, user.id, deviceName, now);
  return json({
    token: session.token,
    expiresAt: session.expiresAt,
    officeName: settings.officeName,
    allowPinlessStaff: settings.allowPinlessStaff,
    staff: {
      id: user.id,
      name: user.name,
      role: user.role,
      hasPin: Number(user.has_pin) === 1,
      active: true,
    },
  });
}

export async function handleLogout(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  await env.DB
    .prepare("UPDATE sessions SET revoked = 1 WHERE token_hash = ?")
    .bind(auth.tokenHash)
    .run();
  return json({ ok: true });
}

export async function handleListStaff(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;

  const query =
    auth.staff.role === "ADMIN"
      ? "SELECT id, name, role, has_pin, active, created_at, updated_at FROM staff_users ORDER BY active DESC, role ASC, name ASC"
      : "SELECT id, name, role, has_pin, active, created_at, updated_at FROM staff_users WHERE active = 1 ORDER BY role ASC, name ASC";

  const rows = await env.DB.prepare(query).all();
  return json({ staff: (rows.results || []).map(serializeStaff) });
}

export async function handleCreateStaff(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;
  if (auth.staff.role !== "ADMIN") {
    return errorJson(403, "Only Admin can add staff members", "FORBIDDEN");
  }

  const body = await readJsonBody(request);
  const name = cleanText(body.name, 60);
  const role = body.role === "ADMIN" ? "ADMIN" : "STAFF";
  const pin = typeof body.pin === "string" ? body.pin.trim() : "";

  if (!name) {
    return errorJson(400, "Staff name is required", "VALIDATION_ERROR");
  }
  if (pin && !validatePinFormat(pin)) {
    return errorJson(400, "PIN must be 4 to 8 digits", "INVALID_PIN_FORMAT");
  }

  const now = Date.now();
  const id = isValidId(body.id) ? body.id : crypto.randomUUID();
  const pinHash = pin ? await hashPin(pin) : null;

  await env.DB
    .prepare(
      `INSERT INTO staff_users (id, name, role, has_pin, pin_hash, active, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, 1, ?, ?)`
    )
    .bind(id, name, role, pin ? 1 : 0, pinHash, now, now)
    .run();

  return json(
    {
      staff: {
        id,
        name,
        role,
        hasPin: Boolean(pin),
        active: true,
        createdAt: now,
        updatedAt: now,
      },
    },
    201
  );
}

export async function handleUpdateStaff(request, env, targetId) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;
  if (auth.staff.role !== "ADMIN") {
    return errorJson(403, "Only Admin can update staff members", "FORBIDDEN");
  }

  const existing = await env.DB.prepare("SELECT * FROM staff_users WHERE id = ?").bind(targetId).first();
  if (!existing) {
    return errorJson(404, "Staff user not found", "NOT_FOUND");
  }

  const body = await readJsonBody(request);
  const name = body.name !== undefined ? cleanText(body.name, 60) : existing.name;
  if (!name) {
    return errorJson(400, "Staff name cannot be empty", "VALIDATION_ERROR");
  }

  const role = body.role === "ADMIN" || body.role === "STAFF" ? body.role : existing.role;
  const active = body.active !== undefined ? (body.active ? 1 : 0) : Number(existing.active);

  if (existing.role === "ADMIN" && Number(existing.active) === 1 && (role !== "ADMIN" || active === 0)) {
    const otherAdmins = await env.DB
      .prepare("SELECT COUNT(*) AS cnt FROM staff_users WHERE role = 'ADMIN' AND active = 1 AND id != ?")
      .bind(targetId)
      .first();
    if (Number(otherAdmins?.cnt || 0) === 0) {
      return errorJson(409, "Cannot remove or deactivate the last active Admin", "LAST_ADMIN");
    }
  }

  let hasPin = Number(existing.has_pin);
  let pinHash = existing.pin_hash;
  let shouldRevokeSessions = active === 0;

  if (body.pin !== undefined) {
    const pin = typeof body.pin === "string" ? body.pin.trim() : "";
    if (pin === "") {
      hasPin = 0;
      pinHash = null;
      shouldRevokeSessions = true;
    } else {
      if (!validatePinFormat(pin)) {
        return errorJson(400, "PIN must be 4 to 8 digits", "INVALID_PIN_FORMAT");
      }
      hasPin = 1;
      pinHash = await hashPin(pin);
      shouldRevokeSessions = true;
    }
  }

  const now = Date.now();
  await env.DB
    .prepare(
      `UPDATE staff_users
       SET name = ?, role = ?, has_pin = ?, pin_hash = ?, active = ?, updated_at = ?
       WHERE id = ?`
    )
    .bind(name, role, hasPin, pinHash, active, now, targetId)
    .run();

  if (shouldRevokeSessions) {
    await env.DB.prepare("UPDATE sessions SET revoked = 1 WHERE staff_id = ?").bind(targetId).run();
  }

  return json({
    staff: {
      id: targetId,
      name,
      role,
      hasPin: hasPin === 1,
      active: active === 1,
      createdAt: Number(existing.created_at),
      updatedAt: now,
    },
  });
}

export async function handleGetOffice(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;
  const settings = await getOfficeSettings(env.DB);
  return json(settings);
}

export async function handleUpdateOffice(request, env) {
  const auth = await requireAuth(request, env);
  if (auth.error) return auth.error;
  if (auth.staff.role !== "ADMIN") {
    return errorJson(403, "Only Admin can update office settings", "FORBIDDEN");
  }

  const body = await readJsonBody(request);
  const now = Date.now();
  if (typeof body.officeName === "string") {
    const cleaned = cleanText(body.officeName, 80);
    if (!cleaned) return errorJson(400, "Office name cannot be empty", "VALIDATION_ERROR");
    await setOfficeSetting(env.DB, "office_name", cleaned, now);
  }
  if (typeof body.allowPinlessStaff === "boolean") {
    await setOfficeSetting(env.DB, "allow_pinless_staff", body.allowPinlessStaff ? "1" : "0", now);
  }
  return json(await getOfficeSettings(env.DB));
}
