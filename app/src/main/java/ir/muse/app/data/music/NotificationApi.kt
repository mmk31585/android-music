package ir.muse.app.data.music

import ir.muse.app.core.network.MuseEnvelope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class NotificationItem(
    val id: String = "",
    val type: String = "",
    val title: String = "",
    val body: String = "",
    @SerialName("entity_type") val entityType: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class NotificationListData(
    val items: List<NotificationItem> = emptyList(),
)

@Serializable
data class UnreadCountData(
    @SerialName("unread_count") val unreadCount: Int = 0,
)

interface NotificationApi {
    @GET("notifications")
    suspend fun listNotifications(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): MuseEnvelope<NotificationListData>

    @GET("notifications/unread-count")
    suspend fun unreadCount(): MuseEnvelope<UnreadCountData>

    @POST("notifications/{id}/read")
    suspend fun markAsRead(@Path("id") id: String): MuseEnvelope<Unit>

    @POST("notifications/read-all")
    suspend fun markAllAsRead(): MuseEnvelope<Unit>
}
