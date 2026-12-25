package ir.muse.app.core.network

import io.mockk.every
import io.mockk.mockk
import ir.muse.app.core.security.SecureTokenStorage
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthNetworkingTest {

    private fun fakeChain(request: Request, captured: MutableList<Request>): Interceptor.Chain {
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers {
            val req = firstArg<Request>()
            captured.add(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("".toResponseBody())
                .build()
        }
        return chain
    }

    @Test
    fun `AuthInterceptor attaches bearer and device headers for API host`() {
        val storage = mockk<SecureTokenStorage>()
        every { storage.getAccessTokenBlocking() } returns "jwt-abc"
        every { storage.getDeviceIdBlocking() } returns "dev-123"

        val interceptor = AuthInterceptor(storage, apiHost = "api.muse.ir")
        val captured = mutableListOf<Request>()
        val request = Request.Builder().url("https://api.muse.ir/api/v1/tracks/featured").build()

        interceptor.intercept(fakeChain(request, captured))

        assertEquals("Bearer jwt-abc", captured.single().header("Authorization"))
        assertEquals("dev-123", captured.single().header("X-Device-ID"))
    }

    @Test
    fun `AuthInterceptor does not leak bearer or device headers to S3 host`() {
        val storage = mockk<SecureTokenStorage>()
        every { storage.getAccessTokenBlocking() } returns "jwt-abc"
        every { storage.getDeviceIdBlocking() } returns "dev-123"

        val interceptor = AuthInterceptor(storage, apiHost = "api.muse.ir")
        val captured = mutableListOf<Request>()
        val s3Url = "https://bucket.s3.us-east-1.amazonaws.com/audio.mp3?X-Amz-Signature=deadbeef"
        val request = Request.Builder().url(s3Url).build()

        interceptor.intercept(fakeChain(request, captured))

        assertNull(captured.single().header("Authorization"))
        assertNull(captured.single().header("X-Device-ID"))
    }
}
