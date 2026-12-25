export const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PATCH, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Office-Key",
};

export function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

export function errorJson(status, message, code = "ERROR", details = undefined) {
  const payload = { error: message, code };
  if (details !== undefined) {
    payload.details = details;
  }
  return json(payload, status);
}

export async function readJsonBody(request, maxBytes = 1_500_000) {
  const contentLength = Number.parseInt(request.headers.get("content-length") || "0", 10);
  if (Number.isFinite(contentLength) && contentLength > maxBytes) {
    throw { status: 413, message: "Request payload too large", code: "PAYLOAD_TOO_LARGE" };
  }
  const raw = await request.text();
  if (raw.length > maxBytes) {
    throw { status: 413, message: "Request payload too large", code: "PAYLOAD_TOO_LARGE" };
  }
  if (!raw.trim()) return {};
  try {
    return JSON.parse(raw);
  } catch {
    throw { status: 400, message: "Invalid JSON body", code: "INVALID_JSON" };
  }
}

export function cleanText(value, maxLen = 200) {
  if (typeof value !== "string") return "";
  return value.trim().slice(0, maxLen);
}

export function cleanInt(value, fallback = 0) {
  const parsed = Number(value);
  if (!Number.isFinite(parsed)) return fallback;
  return Math.trunc(parsed);
}

export function isValidId(id) {
  return typeof id === "string" && /^[a-zA-Z0-9_-]{3,80}$/.test(id);
}
