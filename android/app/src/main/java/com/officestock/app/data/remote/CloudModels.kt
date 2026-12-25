package com.officestock.app.data.remote

data class ApiErrorResponse(
    val error: String? = null,
    val code: String? = null
)

class ApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String
) : Exception(message)

data class HealthResponse(
    val ok: Boolean = false,
    val service: String = "",
    val time: Long = 0L
)

data class AuthStatusResponse(
    val initialized: Boolean = false,
    val staffCount: Int = 0,
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true
)

data class RemoteStaff(
    val id: String = "",
    val name: String = "",
    val role: String = "STAFF",
    val hasPin: Boolean = false,
    val active: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class AuthStaffResponse(
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true,
    val staff: List<RemoteStaff> = emptyList()
)

data class LoginResponse(
    val token: String = "",
    val expiresAt: Long = 0L,
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true,
    val staff: RemoteStaff = RemoteStaff()
)

data class OfficeSettingsDto(
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true
)

data class RemoteLocation(
    val id: String,
    val parentId: String? = null,
    val level: String = "ZONE",
    val name: String,
    val code: String = "",
    val qrCode: String = "",
    val notes: String = "",
    val photoId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class RemoteProduct(
    val id: String,
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val category: String = "General",
    val unit: String = "pcs",
    val minQuantity: Int = 0,
    val notes: String = "",
    val photoId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null
)

data class RemoteBalance(
    val id: String,
    val productId: String,
    val locationId: String,
    val quantity: Int = 0,
    val updatedAt: Long = 0L
)

data class RemoteMovement(
    val id: String,
    val productId: String,
    val productName: String = "",
    val type: String,
    val quantityDelta: Int,
    val fromLocationId: String? = null,
    val fromLocationLabel: String = "",
    val toLocationId: String? = null,
    val toLocationLabel: String = "",
    val reason: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val createdAt: Long = 0L
)

data class SyncRequest(
    val since: Long,
    val locations: List<RemoteLocation>,
    val products: List<RemoteProduct>,
    val movements: List<RemoteMovement>
)

data class SyncMovementAck(
    val status: String = "",
    val id: String = "",
    val warning: String? = null,
    val appliedDelta: Int? = null
)

data class SyncAck(
    val movements: List<SyncMovementAck> = emptyList()
)

data class SyncResponse(
    val fullSync: Boolean = false,
    val serverTime: Long = 0L,
    val officeSettings: OfficeSettingsDto = OfficeSettingsDto(),
    val staff: List<RemoteStaff> = emptyList(),
    val locations: List<RemoteLocation> = emptyList(),
    val products: List<RemoteProduct> = emptyList(),
    val balances: List<RemoteBalance> = emptyList(),
    val movements: List<RemoteMovement> = emptyList(),
    val ack: SyncAck? = null
)

data class StaffListResponse(
    val staff: List<RemoteStaff> = emptyList()
)

data class StaffSingleResponse(
    val staff: RemoteStaff = RemoteStaff()
)

data class PhotoUploadResponse(
    val id: String = "",
    val mimeType: String = "image/jpeg",
    val sizeBytes: Int = 0
)
