package com.example.typepaste

import android.content.Context
import java.util.UUID

/**
 * Unified offline license adapter for كيبورد برو.
 *
 * Uses the SAME Ed25519 scheme, key pair, and request/activation code format
 * as تطبيق التراخيص (License Issuer) and every other bundled app, so a code
 * issued by the issuer app activates this keyboard. Verification is100% local;
 * the previous RSA token scheme was retired. The public API used by the
 * activity and the IME is unchanged.
 */
object LicenseManager {
    private const val PREFS = "typepaste_activation"
    private const val DEVICE_ID = "installation_id"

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

        /** This build issues perpetual licenses only. */
        fun isUnexpired(): Boolean = expiresAt == null
    }

    /** Random installation ID; kept for display/identification continuity. */
    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getString(DEVICE_ID, null)
        if (!old.isNullOrBlank()) return old
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID, id).apply()
        return id
    }

    /** Device-bound request code to paste into تطبيق التراخيص (21 Base32 chars). */
    fun requestCode(context: Context): String =
        com.example.license.LicenseManager.requestCode(context)

    /** Verifies the Ed25519 activation code issued for THIS device's request code. */
    fun activate(context: Context, code: String): Result<License> = runCatching {
        val ok = com.example.license.LicenseManager.tryActivate(context, code)
        if (!ok) throw IllegalStateException("رمز التفعيل غير صالح لهذا الجهاز")
        perpetual(context)
    }

    /** Re-checks the stored activation locally whenever the app opens. */
    fun refresh(context: Context): Result<License> = runCatching {
        // Free edition (BuildConfig.FREE_EDITION): no activation required, fully permissive.
        if (BuildConfig.FREE_EDITION) return@runCatching perpetual(context)
        if (!com.example.license.LicenseManager.isActivated(context)) {
            throw IllegalStateException("لا يوجد ترخيص محفوظ على هذا الجهاز")
        }
        perpetual(context)
    }

    /** Called before licensed clipboard insertion; null when not activated. */
    fun cached(context: Context): License? = refresh(context).getOrNull()

    fun clearCache(context: Context) {
        com.example.license.LicenseManager.prefs(context).edit().clear().apply()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Perpetual, device-bound, fully permissive license (matches this build's behavior). */
    private fun perpetual(context: Context): License = License(
        id = deviceId(context),
        issuedTo = "",
        expiresAt = null,
        allowedPackages = setOf("*"),
        modes = setOf("*"),
        allowClipboard = true,
        maxChars = 0
    )
}
