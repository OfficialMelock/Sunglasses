// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.browser.UrlSecurityPolicy
import com.officialmelock.sunglasses.i18n.trNonCompose
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

enum class LinkRiskLevel(private val labelDe: String, private val labelEn: String) {
    SAFE("Unauffällig", "Clean / Low Risk"),
    CAUTION("Vorsicht / Verdächtig", "Caution / Suspicious"),
    DANGEROUS("Hohe Phishing- / Malware-Gefahr!", "High Phishing / Malware Risk!");

    val label: String
        get() = trNonCompose(labelDe, labelEn)
}

data class LinkAnalysisReport(
    val originalInput: String,
    val extractedUrl: String,
    val finalUrl: String,
    val redirectChain: List<String>,
    val riskScore: Int, // 0..100
    val riskLevel: LinkRiskLevel,
    val flags: List<String>,
    val canSafelyOpenInBrowser: Boolean
)

/**
 * Pure JVM Phishing, Homograph, Brand-Impersonation, and Malware URL analyzer
 * paired with a zero-JavaScript, zero-cookie HTTP HEAD redirect chain resolver.
 */
object PhishingLinkAnalyzer {

    private const val MAX_REDIRECT_HOPS = 8

    // Official registrable base domains for frequently impersonated German & global brands
    private val PROTECTED_BRANDS: Map<String, Set<String>> = mapOf(
        "dhl" to setOf("dhl.de", "dhl.com"),
        "deutschepost" to setOf("deutschepost.de"),
        "sparkasse" to setOf("sparkasse.de"),
        "volksbank" to setOf("vr.de", "volksbank.de"),
        "commerzbank" to setOf("commerzbank.de"),
        "postbank" to setOf("postbank.de"),
        "dkb" to setOf("dkb.de"),
        "paypal" to setOf("paypal.com", "paypal.de"),
        "amazon" to setOf("amazon.de", "amazon.com", "amzn.to", "amzn.eu"),
        "apple" to setOf("apple.com", "icloud.com"),
        "icloud" to setOf("icloud.com", "apple.com"),
        "microsoft" to setOf("microsoft.com", "live.com", "office.com", "outlook.com"),
        "google" to setOf("google.com", "google.de", "youtube.com", "youtu.be", "goo.gl"),
        "whatsapp" to setOf("whatsapp.com", "wa.me"),
        "netflix" to setOf("netflix.com"),
        "elster" to setOf("elster.de"),
        "finanzamt" to setOf("elster.de", "bundesfinanzministerium.de"),
        "telekom" to setOf("telekom.de", "t-online.de"),
        "vodafone" to setOf("vodafone.de"),
        "klarna" to setOf("klarna.com"),
        "kleinanzeigen" to setOf("kleinanzeigen.de"),
        "ebay" to setOf("ebay.de", "ebay.com"),
        "instagram" to setOf("instagram.com"),
        "facebook" to setOf("facebook.com", "fb.com", "meta.com")
    )

    private val KNOWN_URL_SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "ow.ly", "rb.gy", "is.gd", "v.gd",
        "rebrand.ly", "cutt.ly", "shorturl.at", "tiny.cc", "t.ly", "bl.ink",
        "s.id", "lnkd.in", "shrtco.de", "clck.ru", "adf.ly", "ouo.io", "linkvertise.com"
    )

    private val SUSPICIOUS_TLDS = setOf(
        "xyz", "top", "click", "icu", "cfd", "sbs", "cyou", "buzz", "tk", "ml",
        "ga", "cf", "gq", "pw", "loan", "bid", "win", "work", "vip", "monster", "rest"
    )

    private val PHISHING_KEYWORDS = listOf(
        "verify", "verifizieren", "sperrung", "entsperren", "gesperrt",
        "tan-", "pushtan", "phototan", "sicherheit-update", "konto-update",
        "paket-zoll", "zollgebuehr", "lieferung-bestaetigen", "zustellung",
        "gewinnspiel", "gratis-iphone", "password-reset", "account-verify",
        "signin-alert", "wallet-connect", "claim-reward", "banking-login"
    )

    private val URL_EXTRACT_REGEX = Regex("""https?://[^\s<>"'()]+""", RegexOption.IGNORE_CASE)
    private val IPV4_HOST_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    /**
     * Extracts the first URL even if the user pasted an entire SMS/WhatsApp message.
     */
    fun extractUrlFromText(rawInput: String): String {
        val trimmed = rawInput.trim()
        val match = URL_EXTRACT_REGEX.find(trimmed)
        if (match != null) {
            return match.value.trimEnd('.', ',', ';', '!', '?')
        }
        val firstToken = trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
        return if (firstToken.contains('.') && !firstToken.contains("://")) {
            "https://$firstToken"
        } else {
            trimmed
        }
    }

    /**
     * Safely resolves HTTP redirect chains (301/302/303/307/308) using HEAD requests only
     * (no body download, no cookies, no JavaScript execution!). Must run on background IO thread.
     */
    fun resolveAndAnalyze(
        rawInput: String,
        adBlocker: AdBlockerEngine? = null
    ): LinkAnalysisReport {
        val extracted = extractUrlFromText(rawInput)
        val chain = resolveRedirectChainSafely(extracted)
        return analyzeChain(
            originalInput = rawInput,
            extractedUrl = extracted,
            redirectChain = chain,
            adBlocker = adBlocker
        )
    }

    /**
     * Pure JVM offline analysis of a URL & its resolved redirect chain (rigorously unit-testable!).
     */
    fun analyzeChain(
        originalInput: String,
        extractedUrl: String,
        redirectChain: List<String>,
        adBlocker: AdBlockerEngine? = null
    ): LinkAnalysisReport {
        val effectiveChain = if (redirectChain.isEmpty()) listOf(extractedUrl) else redirectChain
        val finalUrl = effectiveChain.last()
        val flags = mutableListOf<String>()
        var score = 0

        if (effectiveChain.size > 1) {
            flags.add(
                trNonCompose(
                    "Kurzlink / Weiterleitung über ${effectiveChain.size - 1} Zwischenstation(en) aufgelöst.",
                    "Shortlink / redirect resolved across ${effectiveChain.size - 1} intermediate hop(s)."
                )
            )
            if (effectiveChain.size >= 4) {
                score += 20
                flags.add(
                    trNonCompose(
                        "Ungewöhnlich lange Weiterleitungskette (${effectiveChain.size} Hops) – typisch für Tracking/Phishing.",
                        "Unusually long redirect chain (${effectiveChain.size} hops) – typical of tracking or phishing."
                    )
                )
            }
        }

        // Analyze both initial URL and final destination
        val urlsToInspect = listOf(extractedUrl, finalUrl).distinct()
        var blockedSchemeOrDownload = false

        for (candidate in urlsToInspect) {
            val isFinal = candidate == finalUrl
            val prefix = if (urlsToInspect.size > 1 && !isFinal) trNonCompose("[Start-Link] ", "[Initial Link] ") else ""

            val scheme = candidate.substringBefore(':', "").lowercase(Locale.ROOT)
            if (scheme == "http") {
                score += 20
                flags.add(
                    trNonCompose(
                        "${prefix}Unverschlüsselte HTTP-Verbindung (kein HTTPS – Daten können mitgelesen werden).",
                        "${prefix}Unencrypted HTTP connection (no HTTPS – traffic can be intercepted)."
                    )
                )
            } else if (scheme != "https") {
                score += 80
                blockedSchemeOrDownload = true
                flags.add(
                    trNonCompose(
                        "${prefix}Gefährliches Protokoll ($scheme://) – kann Apps starten oder Schadcode ausführen!",
                        "${prefix}Dangerous protocol ($scheme://) – can launch apps or execute malicious payloads!"
                    )
                )
                continue
            }

            // Check UrlSecurityPolicy (downloads / malicious hosts / schemes)
            when (val nav = UrlSecurityPolicy.evaluateNavigation(candidate, adBlocker)) {
                is UrlSecurityPolicy.NavigationDecision.Block -> {
                    when (nav.category) {
                        UrlSecurityPolicy.BlockCategory.DOWNLOAD_BLOCKED -> {
                            score += 65
                            blockedSchemeOrDownload = true
                            flags.add(
                                trNonCompose(
                                    "${prefix}Direkter Datei-/APK-/Skript-Download erkannt! Hohes Malware-Risiko.",
                                    "${prefix}Direct file/APK/script download detected! High malware risk."
                                )
                            )
                        }
                        UrlSecurityPolicy.BlockCategory.MALICIOUS_HOST -> {
                            score += 70
                            flags.add(
                                trNonCompose(
                                    "${prefix}Domain steht auf der Sunglasses Werbe-/Malware-/Spam-Blocklist!",
                                    "${prefix}Domain is listed on the Sunglasses ad/malware/spam blocklist!"
                                )
                            )
                        }
                        else -> {
                            score += 60
                            blockedSchemeOrDownload = true
                            flags.add("${prefix}${nav.reason}")
                        }
                    }
                }
                else -> Unit
            }

            val uri = try {
                URI(candidate)
            } catch (_: Exception) {
                score += 50
                blockedSchemeOrDownload = true
                flags.add(
                    trNonCompose(
                        "${prefix}Manipulierte oder ungültige URL-Syntax.",
                        "${prefix}Tampered or invalid URL syntax."
                    )
                )
                continue
            }

            val rawAuthority = uri.rawAuthority.orEmpty()
            if (rawAuthority.contains('@')) {
                score += 60
                flags.add(
                    trNonCompose(
                        "${prefix}'@'-Täuschungstrick erkannt! Die echte Ziel-Domain steht erst hinter dem '@'.",
                        "${prefix}'@' authority spoofing trick detected! The real target domain comes after the '@'."
                    )
                )
            }

            val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
            if (host.isNullOrBlank()) {
                score += 50
                blockedSchemeOrDownload = true
                flags.add(
                    trNonCompose(
                        "${prefix}Kein gültiger Hostname erkannt.",
                        "${prefix}No valid hostname detected."
                    )
                )
                continue
            }

            val baseDomain = UrlSecurityPolicy.extractRegistrableDomain(candidate) ?: host

            // Raw IP address URL
            if (IPV4_HOST_REGEX.matches(host) || host.startsWith("[")) {
                score += 45
                flags.add(
                    trNonCompose(
                        "${prefix}Direkte IP-Adresse ($host) statt regulärer Domain – sehr häufig bei Phishing/C2-Servern.",
                        "${prefix}Direct IP address ($host) instead of a regular domain – very common on phishing/C2 servers."
                    )
                )
            }

            // Punycode / Homograph spoof (xn-- or non-ASCII characters in hostname)
            if (host.contains("xn--") || host.any { it.code > 127 }) {
                score += 55
                flags.add(
                    trNonCompose(
                        "${prefix}Punycode / Homograph-Verdacht ($host) – Sonderzeichen können bekannte Marken täuschend echt fälschen!",
                        "${prefix}Punycode / Homograph suspicion ($host) – special characters can convincingly spoof known brands!"
                    )
                )
            }

            // Shortener check (warn if it could not be resolved)
            if (isFinal && baseDomain in KNOWN_URL_SHORTENERS && effectiveChain.size == 1) {
                score += 20
                flags.add(
                    trNonCompose(
                        "Kurzlink ($baseDomain) konnte nicht weiter aufgelöst werden – echtes Ziel bleibt verborgen.",
                        "Shortlink ($baseDomain) could not be expanded further – real destination remains hidden."
                    )
                )
            }

            // Brand impersonation check (e.g. "dhl-paket-zoll.xyz" or "paypal.com.verify.top")
            val hostWithoutDots = host.replace(".", "").replace("-", "")
            for ((brand, officialBases) in PROTECTED_BRANDS) {
                if (baseDomain !in officialBases &&
                    (host.contains(brand) || hostWithoutDots.contains(brand))
                ) {
                    score += 65
                    flags.add(
                        trNonCompose(
                            "${prefix}MARKEN-FÄLSCHUNG VERMUTET: Enthält '$brand', führt aber zur fremden Domain '$baseDomain'!",
                            "${prefix}SUSPECTED BRAND SPOOFING: Mentions '$brand' but leads to unrelated domain '$baseDomain'!"
                        )
                    )
                    break
                }
            }

            // Excessive subdomain chaining (e.g. login.secure.account.verify.evil.com)
            val labelCount = host.split('.').size
            if (labelCount >= 5) {
                score += 20
                flags.add(
                    trNonCompose(
                        "${prefix}Ungewöhnlich viele Subdomains ($labelCount Ebenen) – typisch für Phishing-Tarnung.",
                        "${prefix}Unusually deep subdomain chain ($labelCount levels) – typical phishing camouflage."
                    )
                )
            }

            // Suspicious throwaway TLD
            val tld = host.substringAfterLast('.', "")
            if (tld in SUSPICIOUS_TLDS) {
                score += 25
                flags.add(
                    trNonCompose(
                        "${prefix}Häufig für Phishing/Spam genutzte Wegwerf-Domain-Endung (.$tld).",
                        "${prefix}Throwaway top-level domain (.$tld) frequently abused for phishing/spam."
                    )
                )
            }

            // Phishing urgency keywords in URL
            val pathAndQuery = ((uri.rawPath ?: "") + "?" + (uri.rawQuery ?: "")).lowercase(Locale.ROOT)
            val fullLower = "$host$pathAndQuery"
            val matchedKeywords = PHISHING_KEYWORDS.filter { fullLower.contains(it) }
            if (matchedKeywords.isNotEmpty()) {
                score += (matchedKeywords.size * 15).coerceAtMost(35)
                flags.add(
                    trNonCompose(
                        "${prefix}Typische Phishing-Schlüsselwörter erkannt: ${matchedKeywords.take(3).joinToString(", ")}.",
                        "${prefix}Typical phishing keywords detected: ${matchedKeywords.take(3).joinToString(", ")}."
                    )
                )
            }
        }

        val clampedScore = score.coerceIn(0, 100)
        val level = when {
            clampedScore >= 55 -> LinkRiskLevel.DANGEROUS
            clampedScore >= 20 -> LinkRiskLevel.CAUTION
            else -> LinkRiskLevel.SAFE
        }

        return LinkAnalysisReport(
            originalInput = originalInput,
            extractedUrl = extractedUrl,
            finalUrl = finalUrl,
            redirectChain = effectiveChain,
            riskScore = clampedScore,
            riskLevel = level,
            flags = flags.distinct(),
            canSafelyOpenInBrowser = !blockedSchemeOrDownload &&
                (finalUrl.startsWith("https://", true) || finalUrl.startsWith("http://", true))
        )
    }

    private fun resolveRedirectChainSafely(startUrl: String): List<String> {
        val chain = mutableListOf(startUrl)
        if (!startUrl.startsWith("http://", true) && !startUrl.startsWith("https://", true)) {
            return chain
        }

        var current = startUrl
        for (hop in 0 until MAX_REDIRECT_HOPS) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(current)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "Sunglasses-LinkInspector/1.0")
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")?.trim()
                    if (loc.isNullOrBlank()) break
                    val resolved = try {
                        URI(current).resolve(loc).toString()
                    } catch (_: Exception) {
                        loc
                    }
                    if (resolved in chain) break
                    chain.add(resolved)
                    current = resolved
                    if (!current.startsWith("http://", true) && !current.startsWith("https://", true)) {
                        break
                    }
                } else {
                    break
                }
            } catch (_: Exception) {
                break
            } finally {
                conn?.disconnect()
            }
        }
        return chain
    }
}
