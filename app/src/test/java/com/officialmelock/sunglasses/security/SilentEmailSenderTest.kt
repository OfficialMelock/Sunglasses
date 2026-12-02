// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.Executors

class SilentEmailSenderTest {

    @Test
    fun buildsValidMultipartMimeMessageWithJpegAttachment() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22, 0x33)
        val mime = SilentEmailSender.buildMimeMessage(
            from = "sender@example.com",
            to = "alert@example.com",
            subject = "⚠️ Einbrecher-Alarm",
            bodyText = "Fehlgeschlagene Anmeldung erkannt.",
            attachmentFilename = "Einbrecher_2026.jpg",
            attachmentJpegBytes = fakeJpeg
        )

        assertTrue(mime.contains("Content-Type: multipart/mixed; boundary="))
        assertTrue(mime.contains("Content-Type: image/jpeg; name=\"Einbrecher_2026.jpg\""))
        assertTrue(mime.contains("Content-Disposition: attachment; filename=\"Einbrecher_2026.jpg\""))
        assertTrue(mime.contains("Subject: =?UTF-8?B?"))
        val expectedB64 = Base64.getEncoder().encodeToString(fakeJpeg)
        assertTrue(mime.contains(expectedB64))
    }

    @Test
    fun dotStuffsLeadingPeriodsPerRfc5321() {
        val raw = "Hello\r\n.hidden\r\n..double\r\nNormal"
        val stuffed = SilentEmailSender.dotStuffSmtpBody(raw)
        assertEquals("Hello\r\n..hidden\r\n...double\r\nNormal", stuffed)
    }

    @Test
    fun completesFullSmtpHandshakeAndTransfersPhotoAttachment() {
        val server = ServerSocket(0)
        val port = server.localPort
        val receivedCommands = mutableListOf<String>()
        val receivedBody = StringBuilder()

        val executor = Executors.newSingleThreadExecutor()
        val future = executor.submit {
            server.accept().use { client ->
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                val writer = OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8)

                fun sendLine(line: String) {
                    writer.write("$line\r\n")
                    writer.flush()
                }

                sendLine("220 localhost ESMTP Mock")
                while (true) {
                    val cmd = reader.readLine() ?: break
                    receivedCommands.add(cmd)
                    when {
                        cmd.startsWith("EHLO") -> {
                            sendLine("250-localhost")
                            sendLine("250 AUTH LOGIN PLAIN")
                        }
                        cmd == "AUTH LOGIN" -> {
                            sendLine("334 VXNlcm5hbWU6")
                            val user = reader.readLine()
                            receivedCommands.add("USER:$user")
                            sendLine("334 UGFzc3dvcmQ6")
                            val pass = reader.readLine()
                            receivedCommands.add("PASS:$pass")
                            sendLine("235 2.7.0 Authentication successful")
                        }
                        cmd.startsWith("MAIL FROM:") -> sendLine("250 OK")
                        cmd.startsWith("RCPT TO:") -> sendLine("250 OK")
                        cmd == "DATA" -> {
                            sendLine("354 Start mail input")
                            while (true) {
                                val dataLine = reader.readLine() ?: break
                                if (dataLine == ".") break
                                receivedBody.append(dataLine).append('\n')
                            }
                            sendLine("250 2.0.0 Queued")
                        }
                        cmd == "QUIT" -> {
                            sendLine("221 Bye")
                            break
                        }
                    }
                }
            }
        }

        try {
            val cfg = SilentEmailConfig(
                enabled = true,
                smtpHost = "127.0.0.1",
                smtpPort = port,
                useImplicitTls = false,
                username = "alarm@example.com",
                password = "secret-app-password",
                recipientEmail = "owner@example.com"
            )
            val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
            val res = SilentEmailSender.sendEmail(
                config = cfg,
                subject = "Test Alarm",
                bodyText = "Intruder captured",
                attachmentFilename = "intruder.jpg",
                attachmentJpegBytes = jpegBytes,
                requireTls = false // Only false for local loopback mock socket test
            )
            future.get()
            assertTrue("Expected SMTP send success, got: ${res.exceptionOrNull()}", res.isSuccess)
            assertTrue(receivedCommands.any { it.startsWith("MAIL FROM:<alarm@example.com>") })
            assertTrue(receivedCommands.any { it.startsWith("RCPT TO:<owner@example.com>") })
            assertTrue(receivedBody.toString().contains("filename=\"intruder.jpg\""))
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }
}
