package com.example.typepaste

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Client-side activation cache only. Token issuance and validation happen on the license server. */
object LicenseManager {
    private const val PREFS = "typepaste_activation"
    private const val DEVICE_ID = "installation_id"
    private const val CHECKED_AT = "checked_at"
    private const val CACHE_MAX_AGE_MS = 15 * 60 * 1000L
    private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

    data class License(
        val id: String,
        val issuedTo: String,
        val expiresAt: String?,
        val allowedPackages: Set<String>,
        val modes: Set<String>,
        val allowClipboard: Boolean,
        val maxChars: Int
    ) {
        fun allowsPackage(packageName: String?): Boolean =
            packageName != null && (allowedPackages.contains("*") || allowedPackages.contains(packageName))
        fun allowsMode(mode: String): Boolean = modes.contains("*") || modes.contains(mode)
        fun isUnexpired(nowMs: Long = System.currentTimeMillis()): Boolean =
            expiresAt == null || runCatching { java.time.Instant.parse(expiresAt).toEpochMilli() > nowMs }.getOrDefault(false)
    }

    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID, created).apply()
        return created
    }

    /** Activates a one-time admin-issued code. Server binds it to the installation ID. */
    fun activate(context: Context, code: String): Result<License> = runCatching {
        require(code.isNotBlank()) { "أدخل رمز التفعيل" }
        val result = request(JSONObject().apply {
            put("action", "activate")
            put("deviceId", deviceId(context))
            put("code", code.trim())
        })
        val license = parseLicense(result.getJSONObject("license"))
        save(context, license)
        license
    }

    /** Re-checks active/revoked status centrally whenever the app opens. */
    fun refresh(context: Context): Result<License> = runCatching {
        val result = request(JSONObject().apply {
            put("action", "status")
            put("deviceId", deviceId(context))
        })
        val license = parseLicense(result.getJSONObject("license"))
        save(context, license)
        license
    }.onFailure { error ->
        val reason = error.message.orEmpty()
        if (reason.contains("لا يوجد ترخيص") || reason.contains("انتهت صلاحية") || reason.contains("أُلغي")) clearCache(context)
    }

    fun refreshDue(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("license_json", null).isNullOrBlank()) return false
        val checked = prefs.getLong(CHECKED_AT, 0L)
        return System.currentTimeMillis() - checked >= REFRESH_INTERVAL_MS
    }

    /** Used by the IME while typing; cache is short-lived and contains no issued secret. */
    fun cached(context: Context): License? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val checked = prefs.getLong(CHECKED_AT, 0L)
        if (System.currentTimeMillis() - checked > CACHE_MAX_AGE_MS) return null
        val raw = prefs.getString("license_json", null) ?: return null
        return runCatching { parseLicense(JSONObject(raw)).takeIf { it.isUnexpired() } }.getOrNull()
    }

    fun clearCache(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("license_json").remove(CHECKED_AT).apply()
    }

    private fun save(context: Context, license: License) {
        require(license.isUnexpired()) { "انتهت صلاحية الترخيص" }
        val json = JSONObject().apply {
            put("id", license.id); put("issuedTo", license.issuedTo)
            put("expiresAt", license.expiresAt ?: JSONObject.NULL)
            put("allowedPackages", org.json.JSONArray(license.allowedPackages.toList()))
            put("modes", org.json.JSONArray(license.modes.toList()))
            put("allowClipboard", license.allowClipboard); put("maxChars", license.maxChars)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("license_json", json.toString())
            .putLong(CHECKED_AT, System.currentTimeMillis()).apply()
    }

    private fun request(body: JSONObject): JSONObject {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val anonKey = BuildConfig.SUPABASE_ANON_KEY
        require(baseUrl.startsWith("https://") && !baseUrl.contains("YOUR_PROJECT")) {
            "لم يتم إعداد خادم التراخيص في نسخة التطبيق"
        }
        require(anonKey.isNotBlank() && !anonKey.contains("YOUR_ANON_KEY")) {
            "لم يتم إعداد مفتاح الاتصال العام"
        }
        val connection = (URL("$baseUrl/functions/v1/license-gateway").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $anonKey")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(response.ifBlank { "{}" })
            if (connection.responseCode !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(json.optString("error", "تعذر الاتصال بخادم التراخيص"))
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun parseLicense(json: JSONObject): License {
        fun set(name: String): Set<String> {
            val array = json.optJSONArray(name) ?: return emptySet()
            return buildSet { for (i in 0 until array.length()) add(array.optString(i)) }
        }
        val expiry = json.optString("expiresAt").takeUnless { it.isBlank() || it == "null" }
        return License(
            id = json.optString("id", ""),
            issuedTo = json.optString("issuedTo", ""),
            expiresAt = expiry,
            allowedPackages = set("allowedPackages"),
            modes = set("modes"),
            allowClipboard = json.optBoolean("allowClipboard", false),
            maxChars = json.optInt("maxChars", 50_000).coerceIn(1, 1_000_000)
        )
    }
}
