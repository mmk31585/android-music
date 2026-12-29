package ir.muse.app.data.music

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NotificationItem(
    val id: String = "",
    val type: String = "",
    val title: String = "",
    val body: String = "",
    @SerialName("entityType") @JsonNames("entity_type") val entityType: String? = null,
    @SerialName("entityId") @JsonNames("entity_id") val entityId: String? = null,
    @SerialName("isRead") @JsonNames("is_read") val isRead: Boolean = false,
    @SerialName("readAt") @JsonNames("read_at") val readAt: String? = null,
    @SerialName("createdAt") @JsonNames("created_at") val createdAt: String = "",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NotificationListResponse(
    @SerialName("notifications") @JsonNames("items") val notifications: List<NotificationItem> = emptyList(),
    @SerialName("unreadCount") @JsonNames("unread_count") val unreadCount: Int = 0,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UnreadCountResponse(
    @SerialName("unreadCount") @JsonNames("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class MarkReadResponse(
    val message: String = "",
)

interface NotificationApi {
    @Headers("Cache-Control: no-cache")
    @GET("notifications")
    suspend fun listNotifications(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): NotificationListResponse

    @Headers("Cache-Control: no-cache")
    @GET("notifications/unread-count")
    suspend fun unreadCount(): UnreadCountResponse

    @POST("notifications/{id}/read")
    suspend fun markAsRead(@Path("id") id: String): MarkReadResponse

    @POST("notifications/read-all")
    suspend fun markAllAsRead(): MarkReadResponse
}
