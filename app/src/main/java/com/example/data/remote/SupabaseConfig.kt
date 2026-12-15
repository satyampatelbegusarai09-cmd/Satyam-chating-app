package com.example.data.remote

import com.example.BuildConfig

object SupabaseConfig {
    val baseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") &&
            !baseUrl.contains("YOUR_PROJECT_REF", ignoreCase = true) &&
            anonKey.isNotBlank() &&
            !anonKey.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)

    fun realtimeWebsocketUrl(): String {
        val wsHost = baseUrl.removePrefix("https://").removePrefix("http://")
        return "wss://$wsHost/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
    }

    fun publicStorageUrl(bucket: String, path: String): String {
        return "$baseUrl/storage/v1/object/public/$bucket/$path"
    }
}
