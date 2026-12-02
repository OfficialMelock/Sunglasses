// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.health

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.officialmelock.sunglasses.i18n.trNonCompose
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Locale

enum class SignatureTrustLevel(private val labelDe: String, private val labelEn: String) {
    PLATFORM_SYSTEM("Offizielle Android-Plattform-Signatur", "Official Android Platform Signature"),
    VERIFIED_OEM("Verifizierte Hersteller-/Google-Signatur", "Verified OEM / Google Signature"),
    OWN_DEVELOPER_KEY("Eigene App (selber Entwickler-Schlüssel)", "Own App (Same Developer Key)"),
    VERIFIED_VENDOR_PRELOAD("Vorinstallierte Partner-App (z. B. Meta)", "Preinstalled Partner App (e.g., Meta)"),
    TRUSTED_STORE_THIRD_PARTY("Drittanbieter (offizieller Store)", "Third-Party (Official Store)"),
    UNVERIFIED_SIDELOAD("Unbekannte Sideload-Signatur", "Unverified Sideload Signature"),
    DEBUG_KEY_DANGER("Unsicherer Debug-Schlüssel (CN=Android Debug)", "Insecure Debug Key (CN=Android Debug)");

    val label: String
        get() = trNonCompose(labelDe, labelEn)
}

data class ApkSignatureReport(
    val packageName: String,
    val appName: String,
    val trustLevel: SignatureTrustLevel,
    val matchedAnchor: String?,          // e.g. "android", "com.sec.android.app.samsungapps"
    val signerSubject: String,           // X.509 Subject DN (CN, O, L)
    val sha256Fingerprint: String,       // AA:BB:CC:...
    val isDebugSigned: Boolean,
    val isSystemApp: Boolean,
    val isPreinstalledMetaBloatware: Boolean,
    val privacyHint: String?
)

/**
 * Pure JVM helper for X.509 certificate DN parsing, SHA-256 formatting, debug-key detection,
 * and preinstalled vendor bloatware recognition (e.g. Samsung's preinstalled Meta Services).
 */
object SignatureAnalyzer {

    val PREINSTALLED_META_SERVICES_PACKAGES = setOf(
        "com.facebook.services",
        "com.facebook.appmanager",
        "com.facebook.system",
        "com.meta.appmanager",
        "com.meta.services"
    )

    fun isDebugCertificateSubject(subjectDn: String): Boolean {
        val lower = subjectDn.lowercase(Locale.ROOT)
        return lower.contains("cn=android debug") ||
            lower.contains("o=android, c=us") && lower.contains("debug")
    }

    fun formatSha256(certBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        return digest.joinToString(":") { b ->
            String.format(Locale.ROOT, "%02X", b.toInt() and 0xFF)
        }
    }

    fun classifyTrustLevel(
        matchedAnchor: String?,
        isOwnDeveloperSigned: Boolean = false,
        isDebugSigned: Boolean,
        isSystemApp: Boolean,
        isSideloaded: Boolean,
        packageName: String
    ): SignatureTrustLevel {
        if (isOwnDeveloperSigned) return SignatureTrustLevel.OWN_DEVELOPER_KEY
        if (isDebugSigned) return SignatureTrustLevel.DEBUG_KEY_DANGER
        if (matchedAnchor == "android") return SignatureTrustLevel.PLATFORM_SYSTEM
        if (matchedAnchor != null) return SignatureTrustLevel.VERIFIED_OEM
        if (isSystemApp && packageName in PREINSTALLED_META_SERVICES_PACKAGES) {
            return SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD
        }
        return if (isSideloaded && !isSystemApp) {
            SignatureTrustLevel.UNVERIFIED_SIDELOAD
        } else {
            SignatureTrustLevel.TRUSTED_STORE_THIRD_PARTY
        }
    }

    fun buildPrivacyHint(
        packageName: String,
        trustLevel: SignatureTrustLevel,
        isSystemApp: Boolean
    ): String? {
        if (packageName in PREINSTALLED_META_SERVICES_PACKAGES) {
            return trNonCompose(
                "Offizielle vorinstallierte Meta-Systemkomponente (kein Hacker-Angriff – '1 Hacker Way' ist die echte Adresse des Meta-Hauptquartiers). Kann bei Wunsch nach weniger Hintergrund-Tracking in der App-Info gefahrlos auf 'Deaktivieren' gestellt werden.",
                "Official preinstalled Meta system component (not a hack – '1 Hacker Way' is Meta's actual headquarters street address). Can safely be disabled in App Info if you want less background tracking."
            )
        }
        return when (trustLevel) {
            SignatureTrustLevel.OWN_DEVELOPER_KEY -> trNonCompose(
                "Signiert mit demselben Entwickler-Schlüssel wie Sunglasses selbst (deine eigene / interne App).",
                "Signed with the exact same developer key as Sunglasses itself (your own / internal app)."
            )
            SignatureTrustLevel.DEBUG_KEY_DANGER -> trNonCompose(
                "Achtung: Mit einem fremden Entwickler-/Debug-Zertifikat signiert! Außer bei selbst gebauten Apps ist dies ein starkes Indiz für manipulierte/bösartige APKs.",
                "Warning: Signed with a foreign developer/debug certificate! Except for self-built apps, this is a strong indicator of tampered or malicious APKs."
            )
            SignatureTrustLevel.PLATFORM_SYSTEM -> trNonCompose(
                "Kryptografisch per checkSignatures mit dem Android-Systemschlüssel ('android') bestätigt – kann nicht von Schadsoftware gefälscht werden.",
                "Cryptographically verified via checkSignatures against the Android platform key ('android') – cannot be forged by malware."
            )
            SignatureTrustLevel.VERIFIED_OEM -> trNonCompose(
                "Kryptografisch per checkSignatures mit offiziellem Hersteller-/Google-Zertifikat bestätigt.",
                "Cryptographically verified via checkSignatures against an official OEM/Google certificate."
            )
            SignatureTrustLevel.UNVERIFIED_SIDELOAD -> trNonCompose(
                "Nicht aus einem offiziellen Store installiert und nicht vom Gerätehersteller signiert – Herkunft genau prüfen.",
                "Not installed from an official store and not signed by the device manufacturer – verify its origin carefully."
            )
            SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD -> trNonCompose(
                "Ab Werk vorinstallierte Partner-Systemkomponente (nur deaktivierbar, nicht deinstallierbar).",
                "Factory-preinstalled partner system component (can be disabled, not uninstalled)."
            )
            SignatureTrustLevel.TRUSTED_STORE_THIRD_PARTY ->
                if (isSystemApp) {
                    trNonCompose("Vorinstallierte Systemkomponente.", "Preinstalled system component.")
                } else {
                    trNonCompose("Reguläre Store-App mit eigenem Entwickler-Zertifikat.", "Regular store app with its own developer certificate.")
                }
        }
    }
}

/**
 * Inspects any installed Android package using both PackageManager.checkSignatures()
 * against OS/OEM trust anchors AND X.509 signing certificate inspection (Subject DN + SHA-256).
 */
object ApkSignatureInspector {

    private val TRUST_ANCHORS = listOf(
        "android" to "Android Plattform ('android')",
        "com.sec.android.app.samsungapps" to "Samsung Galaxy Store",
        "com.samsung.android.app.updatecenter" to "Samsung System Update",
        "com.google.android.gms" to "Google Play Services",
        "com.android.vending" to "Google Play Store"
    )

    @Suppress("DEPRECATION")
    fun findMatchedTrustAnchor(pm: PackageManager, packageName: String): String? {
        for ((anchorPkg, _) in TRUST_ANCHORS) {
            try {
                if (pm.checkSignatures(packageName, anchorPkg) == PackageManager.SIGNATURE_MATCH) {
                    return anchorPkg
                }
            } catch (_: Exception) {
                // Anchor not present on device
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    fun matchesOwnDeveloperSignature(pm: PackageManager, packageName: String, selfPackageName: String): Boolean {
        return try {
            pm.checkSignatures(packageName, selfPackageName) == PackageManager.SIGNATURE_MATCH
        } catch (_: Exception) {
            false
        }
    }

    fun inspectPackage(
        pm: PackageManager,
        packageName: String,
        selfPackageName: String,
        appName: String,
        isSystemApp: Boolean,
        isSideloaded: Boolean
    ): ApkSignatureReport {
        val matchedAnchor = findMatchedTrustAnchor(pm, packageName)
        val isOwnDeveloper = matchesOwnDeveloperSignature(pm, packageName, selfPackageName)
        val firstCertBytes = extractPrimarySigningCertBytes(pm, packageName)

        var subjectDn = trNonCompose("Unbekanntes Zertifikat", "Unknown certificate")
        var fingerprint = trNonCompose("Nicht verfügbar", "Unavailable")
        if (firstCertBytes != null) {
            fingerprint = SignatureAnalyzer.formatSha256(firstCertBytes)
            subjectDn = try {
                val cf = CertificateFactory.getInstance("X.509")
                val cert = cf.generateCertificate(ByteArrayInputStream(firstCertBytes)) as X509Certificate
                cert.subjectX500Principal?.name ?: cert.subjectDN?.name ?: trNonCompose("Unbekannt", "Unknown")
            } catch (_: Exception) {
                trNonCompose("Zertifikat nicht lesbar", "Certificate unreadable")
            }
        }

        val isDebug = SignatureAnalyzer.isDebugCertificateSubject(subjectDn)
        val trustLevel = SignatureAnalyzer.classifyTrustLevel(
            matchedAnchor = matchedAnchor,
            isOwnDeveloperSigned = isOwnDeveloper,
            isDebugSigned = isDebug,
            isSystemApp = isSystemApp,
            isSideloaded = isSideloaded,
            packageName = packageName
        )

        return ApkSignatureReport(
            packageName = packageName,
            appName = appName,
            trustLevel = trustLevel,
            matchedAnchor = matchedAnchor ?: if (isOwnDeveloper) selfPackageName else null,
            signerSubject = subjectDn,
            sha256Fingerprint = fingerprint,
            isDebugSigned = isDebug,
            isSystemApp = isSystemApp,
            isPreinstalledMetaBloatware = packageName in SignatureAnalyzer.PREINSTALLED_META_SERVICES_PACKAGES,
            privacyHint = SignatureAnalyzer.buildPrivacyHint(packageName, trustLevel, isSystemApp)
        )
    }

    @Suppress("DEPRECATION")
    private fun extractPrimarySigningCertBytes(pm: PackageManager, packageName: String): ByteArray? {
        return try {
            val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    )
                } else {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                val signingInfo = info.signingInfo
                if (signingInfo == null) {
                    null
                } else if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
            }
            signatures?.firstOrNull()?.toByteArray()
        } catch (_: Exception) {
            null
        }
    }
}
