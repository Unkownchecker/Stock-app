import {
  handleAuthStaffList,
  handleAuthStatus,
  handleBootstrap,
  handleCreateStaff,
  handleGetOffice,
  handleListStaff,
  handleLogin,
  handleLogout,
  handleUpdateOffice,
  handleUpdateStaff,
} from "./auth.js";
import { CORS_HEADERS, errorJson, json } from "./http.js";
import {
  handleGetPhoto,
  handleSyncPull,
  handleSyncPushAndPull,
  handleUploadPhoto,
} from "./sync.js";

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    const method = request.method.toUpperCase();

    try {
      if (path === "/api/health" && method === "GET") {
        return json({ ok: true, service: "office-stock-sync", time: Date.now() });
      }

      if (path === "/api/auth/status" && method === "GET") {
        return await handleAuthStatus(request, env);
      }
      if (path === "/api/auth/staff" && method === "GET") {
        return await handleAuthStaffList(request, env);
      }
      if (path === "/api/auth/bootstrap" && method === "POST") {
        return await handleBootstrap(request, env);
      }
      if (path === "/api/auth/login" && method === "POST") {
        return await handleLogin(request, env);
      }
      if (path === "/api/auth/logout" && method === "POST") {
        return await handleLogout(request, env);
      }

      if (path === "/api/staff" && method === "GET") {
        return await handleListStaff(request, env);
      }
      if (path === "/api/staff" && method === "POST") {
        return await handleCreateStaff(request, env);
      }
      if (path.startsWith("/api/staff/") && method === "PATCH") {
        const targetId = decodeURIComponent(path.slice("/api/staff/".length));
        return await handleUpdateStaff(request, env, targetId);
      }

      if (path === "/api/office" && method === "GET") {
        return await handleGetOffice(request, env);
      }
      if (path === "/api/office" && method === "PATCH") {
        return await handleUpdateOffice(request, env);
      }

      if (path === "/api/sync" && method === "GET") {
        return await handleSyncPull(request, env);
      }
      if (path === "/api/sync" && method === "POST") {
        return await handleSyncPushAndPull(request, env);
      }

      if (path === "/api/photos" && method === "POST") {
        return await handleUploadPhoto(request, env);
      }
      if (path.startsWith("/api/photos/") && method === "GET") {
        const photoId = decodeURIComponent(path.slice("/api/photos/".length));
        return await handleGetPhoto(request, env, photoId);
      }

      return errorJson(404, `Route not found: ${method} ${path}`, "NOT_FOUND");
    } catch (err) {
      if (err && typeof err.status === "number" && typeof err.message === "string") {
        return errorJson(err.status, err.message, err.code || "BAD_REQUEST");
      }
      console.error("Unhandled worker error:", err);
      return errorJson(500, "Internal server error", "INTERNAL_ERROR");
    }
  },
};
