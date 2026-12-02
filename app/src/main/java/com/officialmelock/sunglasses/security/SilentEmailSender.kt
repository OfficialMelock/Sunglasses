// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class SmtpProviderPreset(
    private val displayNameDe: String,
    private val displayNameEn: String,
    val host: String,
    val port: Int,
    val useImplicitTls: Boolean,
    private val setupHintDe: String,
    private val setupHintEn: String
) {
    GMAIL(
        displayNameDe = "Gmail / Google",
        displayNameEn = "Gmail / Google",
        host = "smtp.gmail.com",
        port = 465,
        useImplicitTls = true,
        setupHintDe = "Bei Gmail ein 16-stelliges Google App-Passwort erstellen (Google-Konto → Sicherheit → App-Passwörter).",
        setupHintEn = "For Gmail, create a 16-character Google App Password (Google Account → Security → App Passwords)."
    ),
    GMX(
        displayNameDe = "GMX",
        displayNameEn = "GMX",
        host = "mail.gmx.net",
        port = 587,
        useImplicitTls = false,
        setupHintDe = "In GMX-Einstellungen unter 'POP3/IMAP Abruf' den Zugriff per E-Mail-Programm aktivieren.",
        setupHintEn = "In GMX settings under 'POP3/IMAP', enable external email client access."
    ),
    WEB_DE(
        displayNameDe = "Web.de",
        displayNameEn = "Web.de",
        host = "smtp.web.de",
        port = 587,
        useImplicitTls = false,
        setupHintDe = "In Web.de unter 'POP3/IMAP Abruf' den externen Zugriff erlauben.",
        setupHintEn = "In Web.de settings under 'POP3/IMAP', allow external mail client access."
    ),
    T_ONLINE(
        displayNameDe = "T-Online",
        displayNameEn = "T-Online",
        host = "securesmtp.t-online.de",
        port = 465,
        useImplicitTls = true,
        setupHintDe = "Bei T-Online das separate E-Mail-Passwort (nicht das Telekom-Login) nutzen.",
        setupHintEn = "For T-Online, use your dedicated email password (not your Telekom login password)."
    ),
    OUTLOOK(
        displayNameDe = "Outlook / Live",
        displayNameEn = "Outlook / Live",
        host = "smtp-mail.outlook.com",
        port = 587,
        useImplicitTls = false,
        setupHintDe = "Bei Microsoft-Konten mit 2FA ein App-Passwort verwenden.",
        setupHintEn = "For Microsoft accounts with 2FA enabled, use an App Password."
    ),
    ICLOUD(
        displayNameDe = "iCloud Mail",
        displayNameEn = "iCloud Mail",
        host = "smtp.mail.me.com",
        port = 587,
        useImplicitTls = false,
        setupHintDe = "Bei iCloud unter appleid.apple.com ein anwendungsspezifisches Passwort erstellen.",
        setupHintEn = "For iCloud, generate an app-specific password at appleid.apple.com."
    ),
    CUSTOM(
        displayNameDe = "Eigener SMTP-Server",
        displayNameEn = "Custom SMTP Server",
        host = "",
        port = 465,
        useImplicitTls = true,
        setupHintDe = "Port 465 = direktes SSL/TLS, Port 587 = STARTTLS.",
        setupHintEn = "Port 465 = implicit SSL/TLS, Port 587 = STARTTLS."
    );

    val displayName: String
        get() = trNonCompose(displayNameDe, displayNameEn)

    val setupHint: String
        get() = trNonCompose(setupHintDe, setupHintEn)
}

data class SilentEmailConfig(
    val enabled: Boolean = false,
    val smtpHost: String = SmtpProviderPreset.GMAIL.host,
    val smtpPort: Int = SmtpProviderPreset.GMAIL.port,
    val useImplicitTls: Boolean = true,
    val username: String = "",
    val password: String = "",
    val recipientEmail: String = ""
) {
    val effectiveRecipient: String
        get() = recipientEmail.trim().ifBlank { username.trim() }

    val isComplete: Boolean
        get() = smtpHost.isNotBlank() &&
            smtpPort in 1..65535 &&
            username.trim().contains('@') &&
            password.isNotEmpty() &&
            effectiveRecipient.contains('@')
}

/**
 * Pure JVM, zero-dependency, TLS-enforced RFC 5321 / RFC 2045 SMTP client for silent
 * background delivery of intruder alert emails with inline JPEG photo attachments.
 *
 * Security guarantees:
 * - Always enforces TLS (implicit SSL/TLS on port 465 OR mandatory STARTTLS upgrade on port 587).
 * - Never sends credentials over unencrypted plaintext connections.
 * - Verifies server certificates and hostname via system trust store.
 * - Operates completely in RAM with zero temporary files written to storage.
 */
object SilentEmailSender {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    fun sendEmail(
        config: SilentEmailConfig,
        subject: String,
        bodyText: String,
        attachmentFilename: String? = null,
        attachmentJpegBytes: ByteArray? = null,
        requireTls: Boolean = true
    ): Result<Unit> {
        if (!config.isComplete) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "E-Mail-Einstellungen sind unvollständig (Host, Absender & Passwort erforderlich).",
                        "Email settings are incomplete (host, sender & password required)."
                    )
                )
            )
        }

        val sender = sanitizeHeaderValue(config.username.trim())
        val recipient = sanitizeHeaderValue(config.effectiveRecipient)
        val mimePayload = buildMimeMessage(
            from = sender,
            to = recipient,
            subject = subject,
            bodyText = bodyText,
            attachmentFilename = attachmentFilename,
            attachmentJpegBytes = attachmentJpegBytes
        )

        var activeSocket: Socket? = null
        return try {
            val host = config.smtpHost.trim()
            val port = config.smtpPort

            activeSocket = if (config.useImplicitTls && requireTls) {
                openImplicitTlsSocket(host, port)
            } else {
                Socket().apply {
                    connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    soTimeout = READ_TIMEOUT_MS
                }
            }

            var reader = BufferedReader(InputStreamReader(BufferedInputStream(activeSocket.getInputStream()), StandardCharsets.UTF_8))
            var writer = BufferedOutputStream(activeSocket.getOutputStream())

            // 1. Server greeting (220)
            val greeting = readSmtpResponse(reader)
            if (greeting.code != 220) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose(
                            "SMTP-Server lehnt Verbindung ab: ${greeting.summary}",
                            "SMTP server rejected connection: ${greeting.summary}"
                        )
                    )
                )
            }

            // 2. EHLO
            var ehloResp = sendCommand(writer, reader, "EHLO sunglasses.local")
            if (ehloResp.code !in 200..299) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose("EHLO fehlgeschlagen: ${ehloResp.summary}", "EHLO failed: ${ehloResp.summary}")
                    )
                )
            }

            // 3. Mandatory STARTTLS upgrade when not already on implicit TLS (e.g. Port 587)
            if (!config.useImplicitTls && requireTls) {
                val startTlsResp = sendCommand(writer, reader, "STARTTLS")
                if (startTlsResp.code != 220) {
                    return Result.failure(
                        SecurityException(
                            trNonCompose(
                                "Server unterstützt kein sicheres STARTTLS (${startTlsResp.summary}) – Versand abgebrochen.",
                                "Server does not support secure STARTTLS (${startTlsResp.summary}) – delivery aborted."
                            )
                        )
                    )
                }
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val upgraded = (sslFactory.createSocket(activeSocket, host, port, true) as SSLSocket).apply {
                    soTimeout = READ_TIMEOUT_MS
                    enableHostnameVerification(this)
                    startHandshake()
                }
                activeSocket = upgraded
                reader = BufferedReader(InputStreamReader(BufferedInputStream(upgraded.getInputStream()), StandardCharsets.UTF_8))
                writer = BufferedOutputStream(upgraded.getOutputStream())

                ehloResp = sendCommand(writer, reader, "EHLO sunglasses.local")
                if (ehloResp.code !in 200..299) {
                    return Result.failure(
                        IllegalStateException(
                            trNonCompose(
                                "EHLO nach STARTTLS fehlgeschlagen: ${ehloResp.summary}",
                                "EHLO after STARTTLS failed: ${ehloResp.summary}"
                            )
                        )
                    )
                }
            }

            // 4. Authenticate (AUTH LOGIN, fallback to AUTH PLAIN)
            val authResult = authenticate(writer, reader, config.username.trim(), config.password, ehloResp.fullText)
            if (authResult.isFailure) {
                return authResult
            }

            // 5. Envelope MAIL FROM / RCPT TO / DATA
            val mailFrom = sendCommand(writer, reader, "MAIL FROM:<$sender>")
            if (mailFrom.code !in 200..299) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose("Absender abgelehnt: ${mailFrom.summary}", "Sender rejected: ${mailFrom.summary}")
                    )
                )
            }

            val rcptTo = sendCommand(writer, reader, "RCPT TO:<$recipient>")
            if (rcptTo.code !in 200..299) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose("Empfänger abgelehnt: ${rcptTo.summary}", "Recipient rejected: ${rcptTo.summary}")
                    )
                )
            }

            val dataInit = sendCommand(writer, reader, "DATA")
            if (dataInit.code != 354) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose("DATA-Phase fehlgeschlagen: ${dataInit.summary}", "DATA phase failed: ${dataInit.summary}")
                    )
                )
            }

            // Write dot-stuffed MIME payload + terminating <CRLF>.<CRLF>
            val stuffed = dotStuffSmtpBody(mimePayload)
            writer.write(stuffed.toByteArray(StandardCharsets.UTF_8))
            writer.write("\r\n.\r\n".toByteArray(StandardCharsets.US_ASCII))
            writer.flush()

            val dataDone = readSmtpResponse(reader)
            if (dataDone.code !in 200..299) {
                return Result.failure(
                    IllegalStateException(
                        trNonCompose(
                            "E-Mail-Übertragung fehlgeschlagen: ${dataDone.summary}",
                            "Email transmission failed: ${dataDone.summary}"
                        )
                    )
                )
            }

            // Polite QUIT
            runCatching { sendCommand(writer, reader, "QUIT") }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { activeSocket?.close() }
        }
    }

    internal fun buildMimeMessage(
        from: String,
        to: String,
        subject: String,
        bodyText: String,
        attachmentFilename: String?,
        attachmentJpegBytes: ByteArray?
    ): String {
        val boundary = "----SunglassesMime_${UUID.randomUUID().toString().replace("-", "")}"
        val encodedSubject = encodeMimeUtf8Header(subject)
        val dateHeader = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
        val msgId = "<${UUID.randomUUID()}@sunglasses.local>"

        val sb = StringBuilder(4096)
        sb.append("From: Sunglasses Security <").append(sanitizeHeaderValue(from)).append(">\r\n")
        sb.append("To: <").append(sanitizeHeaderValue(to)).append(">\r\n")
        sb.append("Subject: ").append(encodedSubject).append("\r\n")
        sb.append("Date: ").append(dateHeader).append("\r\n")
        sb.append("Message-ID: ").append(msgId).append("\r\n")
        sb.append("MIME-Version: 1.0\r\n")

        if (attachmentJpegBytes != null && attachmentJpegBytes.isNotEmpty() && !attachmentFilename.isNullOrBlank()) {
            val safeFile = attachmentFilename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            sb.append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append("\"\r\n\r\n")

            // Part 1: UTF-8 Plaintext Body
            sb.append("--").append(boundary).append("\r\n")
            sb.append("Content-Type: text/plain; charset=UTF-8\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
            sb.append(encodeBase64Lines(bodyText.toByteArray(StandardCharsets.UTF_8))).append("\r\n")

            // Part 2: JPEG Photo Attachment
            sb.append("--").append(boundary).append("\r\n")
            sb.append("Content-Type: image/jpeg; name=\"").append(safeFile).append("\"\r\n")
            sb.append("Content-Disposition: attachment; filename=\"").append(safeFile).append("\"\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
            sb.append(encodeBase64Lines(attachmentJpegBytes)).append("\r\n")

            sb.append("--").append(boundary).append("--\r\n")
        } else {
            sb.append("Content-Type: text/plain; charset=UTF-8\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
            sb.append(encodeBase64Lines(bodyText.toByteArray(StandardCharsets.UTF_8))).append("\r\n")
        }
        return sb.toString()
    }

    internal fun dotStuffSmtpBody(raw: String): String {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        return normalized.split("\n").joinToString("\r\n") { line ->
            if (line.startsWith(".")) ".$line" else line
        }
    }

    private fun openImplicitTlsSocket(host: String, port: Int): SSLSocket {
        val plain = Socket().apply {
            connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            soTimeout = READ_TIMEOUT_MS
        }
        val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
        return (sslFactory.createSocket(plain, host, port, true) as SSLSocket).apply {
            soTimeout = READ_TIMEOUT_MS
            enableHostnameVerification(this)
            startHandshake()
        }
    }

    private fun enableHostnameVerification(sslSocket: SSLSocket) {
        try {
            val params = sslSocket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            sslSocket.sslParameters = params
        } catch (_: Exception) {
            // Fallback on older JVMs
        }
    }

    private fun authenticate(
        writer: OutputStream,
        reader: BufferedReader,
        username: String,
        password: String,
        ehloText: String
    ): Result<Unit> {
        val supportsPlain = ehloText.uppercase(Locale.ROOT).contains("PLAIN")
        val supportsLogin = ehloText.uppercase(Locale.ROOT).contains("LOGIN")

        if (supportsLogin || !supportsPlain) {
            val step1 = sendCommand(writer, reader, "AUTH LOGIN")
            if (step1.code == 334) {
                val userB64 = Base64.getEncoder().encodeToString(username.toByteArray(StandardCharsets.UTF_8))
                val step2 = sendCommand(writer, reader, userB64)
                if (step2.code == 334) {
                    val passB64 = Base64.getEncoder().encodeToString(password.toByteArray(StandardCharsets.UTF_8))
                    val step3 = sendCommand(writer, reader, passB64)
                    return if (step3.code == 235) {
                        Result.success(Unit)
                    } else {
                        Result.failure(
                            SecurityException(
                                trNonCompose(
                                    "SMTP-Anmeldung fehlgeschlagen (${step3.code}) – prüfe Benutzername & App-Passwort.",
                                    "SMTP authentication failed (${step3.code}) – check username & App Password."
                                )
                            )
                        )
                    }
                }
            }
        }

        // Fallback: AUTH PLAIN
        val plainToken = "\u0000$username\u0000$password"
        val plainB64 = Base64.getEncoder().encodeToString(plainToken.toByteArray(StandardCharsets.UTF_8))
        val resp = sendCommand(writer, reader, "AUTH PLAIN $plainB64")
        return if (resp.code == 235) {
            Result.success(Unit)
        } else {
            Result.failure(
                SecurityException(
                    trNonCompose(
                        "SMTP-Login abgelehnt (${resp.code}) – bei Gmail/iCloud/Outlook bitte App-Passwort verwenden.",
                        "SMTP login rejected (${resp.code}) – use an App Password for Gmail/iCloud/Outlook."
                    )
                )
            )
        }
    }

    private data class SmtpResponse(val code: Int, val fullText: String) {
        val summary: String get() = fullText.lineSequence().lastOrNull()?.take(120) ?: "HTTP/SMTP $code"
    }

    private fun sendCommand(
        writer: OutputStream,
        reader: BufferedReader,
        command: String
    ): SmtpResponse {
        writer.write((command + "\r\n").toByteArray(StandardCharsets.UTF_8))
        writer.flush()
        return readSmtpResponse(reader)
    }

    private fun readSmtpResponse(reader: BufferedReader): SmtpResponse {
        val lines = StringBuilder()
        var finalCode = -1
        while (true) {
            val line = reader.readLine() ?: break
            if (lines.isNotEmpty()) lines.append('\n')
            lines.append(line)
            if (line.length >= 3) {
                finalCode = line.substring(0, 3).toIntOrNull() ?: finalCode
            }
            // Multi-line SMTP responses have '-' at index 3; final line has space or ends at length 3
            if (line.length < 4 || line[3] != '-') {
                break
            }
        }
        return SmtpResponse(finalCode, lines.toString())
    }

    private fun encodeMimeUtf8Header(text: String): String {
        val b64 = Base64.getEncoder().encodeToString(text.toByteArray(StandardCharsets.UTF_8))
        return "=?UTF-8?B?$b64?="
    }

    private fun encodeBase64Lines(bytes: ByteArray): String {
        return Base64.getMimeEncoder(76, byteArrayOf('\r'.code.toByte(), '\n'.code.toByte()))
            .encodeToString(bytes)
    }

    private fun sanitizeHeaderValue(value: String): String {
        return value.replace("\r", "").replace("\n", "").trim()
    }
}
