package com.example.data.remote

import com.example.data.model.AdminDashboardStatsDto
import com.example.data.model.AttachmentDto
import com.example.data.model.AuthSessionDto
import com.example.data.model.ContactDto
import com.example.data.model.ConversationMemberDto
import com.example.data.model.MessageDto
import com.example.data.model.NotificationDto
import com.example.data.model.PasswordLoginRequest
import com.example.data.model.ProfileDto
import com.example.data.model.PublicUserDto
import com.example.data.model.RefreshTokenRequest
import com.example.data.model.SendOtpRequest
import com.example.data.model.SignedUrlRequest
import com.example.data.model.SignedUrlResponse
import com.example.data.model.UpdateAuthUserRequest
import com.example.data.model.UserBlockDto
import com.example.data.model.UserReportDto
import com.example.data.model.VerifyOtpRequest
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface SupabaseApi {
    // --- GoTrue Auth Endpoints ---
    @POST("auth/v1/otp")
    suspend fun sendPhoneOtp(
        @Header("apikey") apiKey: String,
        @Body body: SendOtpRequest
    ): Response<ResponseBody>

    @POST("auth/v1/verify")
    suspend fun verifyPhoneOtp(
        @Header("apikey") apiKey: String,
        @Body body: VerifyOtpRequest
    ): Response<AuthSessionDto>

    @POST("auth/v1/token?grant_type=password")
    suspend fun loginWithPassword(
        @Header("apikey") apiKey: String,
        @Body body: PasswordLoginRequest
    ): Response<AuthSessionDto>

    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refreshSession(
        @Header("apikey") apiKey: String,
        @Body body: RefreshTokenRequest
    ): Response<AuthSessionDto>

    @PUT("auth/v1/user")
    suspend fun updateAuthPassword(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body body: UpdateAuthUserRequest
    ): Response<ResponseBody>

    @POST("auth/v1/logout")
    suspend fun logout(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String
    ): Response<ResponseBody>

    // --- Profiles ---
    @GET("rest/v1/profiles")
    suspend fun getProfiles(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String? = null,
        @Query("select") select: String = "*",
        @Query("order") order: String? = null,
        @Query("limit") limit: Int? = null
    ): Response<List<ProfileDto>>

    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    @POST("rest/v1/profiles")
    suspend fun upsertProfile(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<ProfileDto>>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/profiles")
    suspend fun updateProfile(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<ProfileDto>>

    // --- Safe User Discovery & Direct Conversations RPC ---
    @POST("rest/v1/rpc/search_users_safe")
    suspend fun searchUsersSafe(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, String>
    ): Response<List<PublicUserDto>>

    @POST("rest/v1/rpc/get_or_create_direct_conversation")
    suspend fun getOrCreateDirectConversation(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, String>
    ): Response<String>

    // --- Conversations & Members ---
    @GET("rest/v1/conversation_members")
    suspend fun getConversationMembers(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("user_id") userIdFilter: String? = null,
        @Query("conversation_id") conversationIdFilter: String? = null,
        @Query("select") select: String = "conversation_id,user_id,unread_count,is_muted,conversations(*),profiles(*)"
    ): Response<List<ConversationMemberDto>>

    @PATCH("rest/v1/conversation_members")
    suspend fun updateConversationMember(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("conversation_id") convIdFilter: String,
        @Query("user_id") userIdFilter: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<ResponseBody>

    // --- Messages ---
    @GET("rest/v1/messages")
    suspend fun getMessages(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("conversation_id") convIdFilter: String? = null,
        @Query("message_type") messageTypeFilter: String? = null,
        @Query("select") select: String = "*,message_attachments(*)",
        @Query("order") order: String = "created_at.asc",
        @Query("limit") limit: Int = 100
    ): Response<List<MessageDto>>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/messages")
    suspend fun insertMessage(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<MessageDto>>

    @Headers("Prefer: return=representation")
    @PATCH("rest/v1/messages")
    suspend fun updateMessage(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<MessageDto>>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/message_attachments")
    suspend fun insertAttachment(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<AttachmentDto>>

    // --- Contacts ---
    @GET("rest/v1/contacts")
    suspend fun getContacts(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("owner_id") ownerIdFilter: String,
        @Query("select") select: String = "*,profiles!contacts_contact_user_id_fkey(*)"
    ): Response<List<ContactDto>>

    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    @POST("rest/v1/contacts")
    suspend fun insertContact(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<ContactDto>>

    @DELETE("rest/v1/contacts")
    suspend fun deleteContact(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("owner_id") ownerIdFilter: String,
        @Query("contact_user_id") contactUserIdFilter: String
    ): Response<ResponseBody>

    // --- Blocks ---
    @GET("rest/v1/user_blocks")
    suspend fun getBlocks(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("blocker_id") blockerIdFilter: String,
        @Query("select") select: String = "*,profiles!user_blocks_blocked_id_fkey(*)"
    ): Response<List<UserBlockDto>>

    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    @POST("rest/v1/user_blocks")
    suspend fun insertBlock(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<List<UserBlockDto>>

    @DELETE("rest/v1/user_blocks")
    suspend fun deleteBlock(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("blocker_id") blockerIdFilter: String,
        @Query("blocked_id") blockedIdFilter: String
    ): Response<ResponseBody>

    // --- Notifications ---
    @GET("rest/v1/notifications")
    suspend fun getNotifications(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("user_id") userIdFilter: String,
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 50
    ): Response<List<NotificationDto>>

    @POST("rest/v1/notifications")
    suspend fun insertNotification(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<ResponseBody>

    @PATCH("rest/v1/notifications")
    suspend fun updateNotification(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<ResponseBody>

    // --- Reports & Admin ---
    @POST("rest/v1/user_reports")
    suspend fun insertReport(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<ResponseBody>

    @GET("rest/v1/user_reports")
    suspend fun getReports(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 100
    ): Response<List<UserReportDto>>

    @PATCH("rest/v1/user_reports")
    suspend fun updateReport(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>
    ): Response<ResponseBody>

    @POST("rest/v1/rpc/admin_dashboard_stats")
    suspend fun getAdminDashboardStats(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String
    ): Response<AdminDashboardStatsDto>

    // --- Storage ---
    @POST("storage/v1/object/{bucket}/{path}")
    suspend fun uploadStorageObject(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Header("x-upsert") upsert: String = "true",
        @Path("bucket") bucket: String,
        @Path(value = "path", encoded = true) path: String,
        @Body body: RequestBody
    ): Response<ResponseBody>

    @POST("storage/v1/object/sign/{bucket}/{path}")
    suspend fun createSignedUrl(
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearer: String,
        @Path("bucket") bucket: String,
        @Path(value = "path", encoded = true) path: String,
        @Body body: SignedUrlRequest = SignedUrlRequest(3600)
    ): Response<SignedUrlResponse>
}

object SupabaseServiceFactory {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun create(): SupabaseApi {
        val safeBaseUrl = if (SupabaseConfig.isConfigured) {
            SupabaseConfig.baseUrl + "/"
        } else {
            "https://unconfigured.invalid/"
        }
        return Retrofit.Builder()
            .baseUrl(safeBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SupabaseApi::class.java)
    }
}
