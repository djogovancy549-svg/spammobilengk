package com.example

import com.example.security.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator

class SecurityUtilsTest {

    @Test
    fun `sanitizeHttpsUrl accepts trusted google urls and rejects unsafe urls`() {
        assertEquals(
            "https://drive.google.com/file/d/abc123/view",
            SecurityUtils.sanitizeHttpsUrl("https://drive.google.com/file/d/abc123/view")
        )
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=-8.76,121.31",
            SecurityUtils.sanitizeHttpsUrl("https://www.google.com/maps/search/?api=1&query=-8.76,121.31")
        )
        assertEquals(
            "https://script.google.com/macros/s/test-id/exec",
            SecurityUtils.sanitizeHttpsUrl("https://script.google.com/macros/s/test-id/exec")
        )

        assertNull(SecurityUtils.sanitizeHttpsUrl("http://drive.google.com/file/d/abc123"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("javascript:alert(1)"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("https://evil.example.com/payload"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("https://script.google.com@evil.example.com/exec"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("https://www.google.com/search?q=test"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("https://drive.google.com/file\nheader"))
        assertNull(SecurityUtils.sanitizeHttpsUrl("https://drive.google.com/" + "a".repeat(2050)))
    }

    @Test
    fun `isAllowedApiUrl and isValidCoordinate enforce strict boundaries`() {
        assertTrue(SecurityUtils.isAllowedApiUrl("https", "script.google.com"))
        assertTrue(SecurityUtils.isAllowedApiUrl("HTTPS", "script.googleusercontent.com"))
        assertFalse(SecurityUtils.isAllowedApiUrl("http", "script.google.com"))
        assertFalse(SecurityUtils.isAllowedApiUrl("https", "untrusted.com"))
        assertFalse(SecurityUtils.isAllowedApiUrl("https", ""))

        assertTrue(SecurityUtils.isValidCoordinate(-8.7654, 121.3123))
        assertFalse(SecurityUtils.isValidCoordinate(0.0, 0.0))
        assertFalse(SecurityUtils.isValidCoordinate(Double.NaN, 121.3123))
        assertFalse(SecurityUtils.isValidCoordinate(91.0, 121.3123))
        assertFalse(SecurityUtils.isValidCoordinate(-8.76, 181.0))
    }

    @Test
    fun `sanitizeTextInput and neutralizeFormulaInjection sanitize payloads`() {
        assertEquals(
            "Laporan normal",
            SecurityUtils.sanitizeTextInput("  Laporan\u0000 normal\u0007  ")
        )
        assertEquals(
            "Baris 1 Baris 2",
            SecurityUtils.sanitizeTextInput("Baris 1\u0008 Baris 2", allowNewlines = false)
        )
        assertEquals("abcde", SecurityUtils.sanitizeTextInput("abcdefgh", maxLength = 5))

        assertEquals("'=CMD()", SecurityUtils.neutralizeFormulaInjection("=CMD()"))
        assertEquals("'+1+1", SecurityUtils.neutralizeFormulaInjection("+1+1"))
        assertEquals("'@SUM(A1:A2)", SecurityUtils.neutralizeFormulaInjection("@SUM(A1:A2)"))
        assertEquals("'-SUM(A1)", SecurityUtils.neutralizeFormulaInjection("-SUM(A1)"))
        assertEquals("-8.7654", SecurityUtils.neutralizeFormulaInjection("-8.7654"))
        assertEquals("-", SecurityUtils.neutralizeFormulaInjection("-"))
    }

    @Test
    fun `path helpers prevent directory traversal`() {
        assertEquals("______etc_passwd", SecurityUtils.sanitizeIdForFilename("../../etc/passwd"))
        val tempDir = Files.createTempDirectory("sec_test_").toFile()
        try {
            val child = SecurityUtils.resolveSafeChildFile(tempDir, "../../secret.txt")
            assertTrue(SecurityUtils.isFileInsideDir(tempDir, child))
            assertFalse(SecurityUtils.isFileInsideDir(tempDir, File(tempDir.parentFile, "outside.txt")))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `isValidImageBytes validates magic headers only`() {
        val jpeg = ByteArray(16).apply {
            this[0] = 0xFF.toByte()
            this[1] = 0xD8.toByte()
            this[2] = 0xFF.toByte()
        }
        val png = ByteArray(16).apply {
            this[0] = 0x89.toByte()
            this[1] = 0x50.toByte()
            this[2] = 0x4E.toByte()
            this[3] = 0x47.toByte()
        }
        val webp = "RIFF1234WEBP".toByteArray(Charsets.US_ASCII) + ByteArray(4)
        val htmlPayload = "<html><script>alert(1)</script></html>".toByteArray(Charsets.UTF_8)

        assertTrue(SecurityUtils.isValidImageBytes(jpeg))
        assertTrue(SecurityUtils.isValidImageBytes(png))
        assertTrue(SecurityUtils.isValidImageBytes(webp))
        assertFalse(SecurityUtils.isValidImageBytes(htmlPayload))
        assertFalse(SecurityUtils.isValidImageBytes(ByteArray(4)))
    }

    @Test
    fun `aes gcm encryption round-trips uses unique IVs and rejects tampering`() {
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGen.generateKey()
        val plaintext = """{"staffId":"081126-1109","token":"secret-session-token"}""".toByteArray(Charsets.UTF_8)

        val enc1 = SecurityUtils.encryptRawWithKey(plaintext, key)
        val enc2 = SecurityUtils.encryptRawWithKey(plaintext, key)

        assertFalse(enc1.contentEquals(plaintext))
        assertNotEquals(enc1.toList(), enc2.toList())

        val decrypted = SecurityUtils.decryptRawWithKey(enc1, key)
        assertNotNull(decrypted)
        assertEquals(String(plaintext, Charsets.UTF_8), String(decrypted!!, Charsets.UTF_8))

        // Flip a byte in the ciphertext/tag and verify authentication rejects it
        val tampered = enc1.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        assertNull(SecurityUtils.decryptRawWithKey(tampered, key))
    }
}
