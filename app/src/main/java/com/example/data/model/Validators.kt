package com.example.data.model

import java.net.URI

object Validators {
    private val phoneRegex = Regex("^\\+[1-9]\\d{7,14}$")
    private val usernameRegex = Regex("^[a-z0-9_]{3,30}$")
    private val urlPattern = Regex("(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)", RegexOption.IGNORE_CASE)

    fun normalizePhone(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[\\s\\-()]"), "")
        return if (cleaned.startsWith("+")) cleaned else "+$cleaned"
    }

    fun isValidPhone(phone: String): Boolean = phoneRegex.matches(normalizePhone(phone))

    fun isValidUsername(username: String): Boolean = usernameRegex.matches(username.trim().lowercase())

    fun validatePassword(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (password.length > 15) return "Password must be at most 15 characters."
        return null
    }

    fun maskPhone(raw: String?): String {
        if (raw.isNullOrBlank()) return "Hidden"
        val clean = raw.trim()
        if (clean.length <= 6) return "••••" + clean.takeLast(2)
        return clean.take(3) + "•".repeat((clean.length - 7).coerceAtLeast(3)) + clean.takeLast(4)
    }

    fun extractFirstValidUrl(text: String): String? {
        val match = urlPattern.find(text)?.value ?: return null
        return if (isSafeHttpUrl(match)) match else null
    }

    fun isSafeHttpUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            if (host == "localhost" || host.endsWith(".local") || host == "127.0.0.1" || host == "0.0.0.0" || host == "169.254.169.254") {
                return false
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    const val MAX_IMAGE_BYTES: Long = 10L * 1024L * 1024L // 10 MB
    const val MAX_VIDEO_BYTES: Long = 50L * 1024L * 1024L // 50 MB
}
