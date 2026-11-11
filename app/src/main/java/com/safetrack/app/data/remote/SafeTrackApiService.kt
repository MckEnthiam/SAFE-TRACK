package com.safetrack.app.data.remote

import com.safetrack.app.data.remote.dto.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface SafeTrackApiService {

    // Auth
    @POST("auth/connexion")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/inscription")
    suspend fun register(@Body request: RegisterRequest): Response<MessageResponse>

    @POST("auth/verifier-otp")
    suspend fun verifyOtp(@Body request: OtpVerifyRequest): Response<AuthResponse>

    @POST("auth/rafraichir")
    suspend fun refreshToken(@Header("Authorization") bearerToken: String): Response<AuthResponse>

    @POST("auth/deconnexion")
    suspend fun logout(): Response<MessageResponse>

    @POST("auth/mdp-oublie")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<MessageResponse>

    @POST("auth/reinitialiser-mdp")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<MessageResponse>

    // Profile
    @GET("moi")
    suspend fun getProfile(): Response<UserDto>

    @PUT("moi")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<UserDto>

    @PUT("moi/consentements")
    suspend fun updateConsent(@Body request: ConsentRequest): Response<MessageResponse>

    @GET("moi/export")
    suspend fun exportData(): Response<okhttp3.ResponseBody>

    @DELETE("moi")
    suspend fun deleteAccount(@Body body: Map<String, String>): Response<MessageResponse>

    // 2FA
    @POST("moi/2fa/activer")
    suspend fun enable2FA(): Response<Map<String, String>>

    @POST("moi/2fa/desactiver")
    suspend fun disable2FA(@Body body: Map<String, String>): Response<MessageResponse>

    // Contacts
    @GET("contacts")
    suspend fun getContacts(): Response<List<ContactDto>>

    @POST("contacts")
    suspend fun addContact(@Body request: ContactRequest): Response<ContactDto>

    @PUT("contacts/{id}")
    suspend fun updateContact(@Path("id") id: String, @Body request: ContactRequest): Response<ContactDto>

    @DELETE("contacts/{id}")
    suspend fun revokeContact(@Path("id") id: String): Response<MessageResponse>

    @GET("contacts/je-protege")
    suspend fun getProtectedUsers(): Response<List<UserDto>>

    // Alerts
    @POST("alertes")
    suspend fun startAlert(@Body request: AlertStartRequest): Response<AlertDto>

    @PUT("alertes/{id}/terminer")
    suspend fun endAlert(@Path("id") id: String): Response<AlertDto>

    @GET("alertes")
    suspend fun getAlerts(): Response<List<AlertDto>>

    @GET("alertes/{id}")
    suspend fun getAlertDetail(@Path("id") id: String): Response<AlertDetailDto>

    @POST("alertes/{id}/positions")
    suspend fun sendPosition(@Path("id") alertId: String, @Body request: PositionRequest): Response<MessageResponse>

    @Multipart
    @POST("alertes/{id}/preuves")
    suspend fun uploadEvidence(
        @Path("id") alertId: String,
        @Part file: MultipartBody.Part
    ): Response<EvidenceDto>

    // Trackers
    @GET("trackers")
    suspend fun getTrackers(): Response<List<TrackerDto>>

    @POST("trackers")
    suspend fun addTracker(@Body request: TrackerRequest): Response<TrackerDto>

    @PUT("trackers/{id}")
    suspend fun updateTracker(@Path("id") id: String, @Body request: TrackerRequest): Response<TrackerDto>

    @DELETE("trackers/{id}")
    suspend fun deleteTracker(@Path("id") id: String): Response<MessageResponse>

    @POST("trackers/{id}/armer")
    suspend fun armTracker(@Path("id") id: String, @Body request: ArmTrackerRequest): Response<TrackerDto>

    @POST("trackers/{id}/desarmer")
    suspend fun disarmTracker(@Path("id") id: String): Response<TrackerDto>

    @POST("trackers/{id}/simuler")
    suspend fun simulatePosition(@Path("id") id: String, @Body request: PositionRequest): Response<MessageResponse>
}
