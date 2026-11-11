package com.safetrack.app.data.remote

import com.safetrack.app.data.datastore.SessionManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class AuthInterceptor @Inject constructor(
    private val sessionManager: SessionManager
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val token = sessionManager.getAuthToken()
        val serverUrl = sessionManager.getServerUrl()

        val requestBuilder = original.newBuilder()
            .header("Accept", "application/json")

        // Dynamically redirect host/scheme/port to current configured serverUrl
        val targetHttpUrl = serverUrl.toHttpUrlOrNull()
        if (targetHttpUrl != null) {
            val newUrl = original.url.newBuilder()
                .scheme(targetHttpUrl.scheme)
                .host(targetHttpUrl.host)
                .port(targetHttpUrl.port)
                .build()
            requestBuilder.url(newUrl)
        }

        if (!token.isNullOrEmpty() && original.header("Authorization") == null) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        return chain.proceed(requestBuilder.build())
    }
}
