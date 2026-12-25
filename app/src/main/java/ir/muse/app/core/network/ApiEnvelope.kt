package ir.muse.app.core.network

import kotlinx.serialization.Serializable

@Serializable
data class ApiEnvelope<T>(
    val success: Boolean = false,
    val message: String? = null,
    val data: T? = null,
)

sealed class ApiError(override val message: String) : Exception(message) {
    data object Network : ApiError("اتصال اینترنت برقرار نیست.")
    data object Unauthorized : ApiError("نشست کاربری منقضی شده است.")
    data class RateLimited(val detail: String = "تعداد درخواست‌ها بیش از حد مجاز است.") : ApiError(detail)
    data class NotFound(val detail: String = "مورد درخواستی یافت نشد.") : ApiError(detail)
    data class Validation(val detail: String) : ApiError(detail)
    data class Server(val detail: String = "خطای سرور. لطفاً دوباره تلاش کنید.") : ApiError(detail)
    data class Unknown(val detail: String = "خطای نامشخص رخ داد.") : ApiError(detail)
}
