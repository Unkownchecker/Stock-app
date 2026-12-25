package com.officestock.app.data.remote

import android.util.Base64
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class CloudApiClient {
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun normalizeUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "Server URL must start with https:// or http://"
        }
        return trimmed
    }

    private suspend inline fun <reified T> executeJson(
        request: Request
    ): T = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsedErr = runCatching {
                        gson.fromJson(rawBody, ApiErrorResponse::class.java)
                    }.getOrNull()
                    throw ApiException(
                        statusCode = response.code,
                        errorCode = parsedErr?.code ?: "HTTP_${response.code}",
                        message = parsedErr?.error ?: "Server returned HTTP ${response.code}"
                    )
                }
                gson.fromJson(rawBody, T::class.java)
                    ?: throw IOException("Empty server response")
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: "Network connection error", e)
        }
    }

    suspend fun checkHealth(baseUrl: String): HealthResponse {
        val url = "${normalizeUrl(baseUrl)}/api/health"
        val req = Request.Builder().url(url).get().build()
        return executeJson(req)
    }

    suspend fun getAuthStatus(baseUrl: String, officeKey: String): AuthStatusResponse {
        val url = "${normalizeUrl(baseUrl)}/api/auth/status"
        val req = Request.Builder()
            .url(url)
            .header("X-Office-Key", officeKey.trim())
            .get()
            .build()
        return executeJson(req)
    }

    suspend fun getPublicStaff(baseUrl: String, officeKey: String): AuthStaffResponse {
        val url = "${normalizeUrl(baseUrl)}/api/auth/staff"
        val req = Request.Builder()
            .url(url)
            .header("X-Office-Key", officeKey.trim())
            .get()
            .build()
        return executeJson(req)
    }

    suspend fun bootstrapAdmin(
        baseUrl: String,
        officeKey: String,
        adminName: String,
        officeName: String,
        pin: String,
        allowPinlessStaff: Boolean,
        deviceName: String
    ): LoginResponse {
        val payload = mapOf(
            "adminName" to adminName,
            "officeName" to officeName,
            "pin" to pin,
            "allowPinlessStaff" to allowPinlessStaff,
            "deviceName" to deviceName
        )
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/auth/bootstrap")
            .header("X-Office-Key", officeKey.trim())
            .post(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson(req)
    }

    suspend fun login(
        baseUrl: String,
        officeKey: String,
        staffId: String,
        pin: String?,
        deviceName: String
    ): LoginResponse {
        val payload = mapOf(
            "staffId" to staffId,
            "pin" to (pin ?: ""),
            "deviceName" to deviceName
        )
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/auth/login")
            .header("X-Office-Key", officeKey.trim())
            .post(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson(req)
    }

    suspend fun logout(baseUrl: String, token: String) {
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/auth/logout")
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        runCatching { executeJson<Map<String, Any>>(req) }
    }

    suspend fun sync(baseUrl: String, token: String, body: SyncRequest): SyncResponse {
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/sync")
            .header("Authorization", "Bearer $token")
            .post(gson.toJson(body).toRequestBody(jsonMediaType))
            .build()
        return executeJson(req)
    }

    suspend fun createStaff(
        baseUrl: String,
        token: String,
        name: String,
        role: String,
        pin: String
    ): RemoteStaff {
        val payload = mapOf("name" to name, "role" to role, "pin" to pin)
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/staff")
            .header("Authorization", "Bearer $token")
            .post(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson<StaffSingleResponse>(req).staff
    }

    suspend fun updateStaff(
        baseUrl: String,
        token: String,
        staffId: String,
        name: String?,
        role: String?,
        pin: String?,
        active: Boolean?
    ): RemoteStaff {
        val payload = mutableMapOf<String, Any>()
        if (name != null) payload["name"] = name
        if (role != null) payload["role"] = role
        if (pin != null) payload["pin"] = pin
        if (active != null) payload["active"] = active
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/staff/$staffId")
            .header("Authorization", "Bearer $token")
            .patch(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson<StaffSingleResponse>(req).staff
    }

    suspend fun updateOfficeSettings(
        baseUrl: String,
        token: String,
        officeName: String,
        allowPinlessStaff: Boolean
    ): OfficeSettingsDto {
        val payload = mapOf(
            "officeName" to officeName,
            "allowPinlessStaff" to allowPinlessStaff
        )
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/office")
            .header("Authorization", "Bearer $token")
            .patch(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson(req)
    }

    suspend fun uploadPhoto(
        baseUrl: String,
        token: String,
        photoId: String,
        mimeType: String,
        bytes: ByteArray
    ): PhotoUploadResponse {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val payload = mapOf(
            "id" to photoId,
            "mimeType" to mimeType,
            "dataBase64" to b64
        )
        val req = Request.Builder()
            .url("${normalizeUrl(baseUrl)}/api/photos")
            .header("Authorization", "Bearer $token")
            .post(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        return executeJson(req)
    }

    suspend fun downloadPhotoBytes(baseUrl: String, token: String, photoId: String): ByteArray =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalizeUrl(baseUrl)}/api/photos/$photoId")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to fetch photo ($photoId): HTTP ${response.code}")
                }
                response.body?.bytes() ?: throw IOException("Empty photo body")
            }
        }
}
