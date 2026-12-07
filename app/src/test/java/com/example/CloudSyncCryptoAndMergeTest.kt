package com.example

import com.example.data.sync.SyncBase64
import com.example.data.sync.SyncCourseDTO
import com.example.data.sync.SyncCrypto
import com.example.data.sync.SyncCryptoException
import com.example.data.sync.SyncMerger
import com.example.data.sync.SyncReminderDTO
import com.example.data.sync.SyncScope
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.MessageDigest

class CloudSyncCryptoAndMergeTest {

    @Test
    fun deriveVaultIdAndAuthToken_matchIosSha256Prefixes() {
        val secret = "  ecut-Ab34Ef-Gh56Jk-Mn78Pq-Rs90Tu  "
        val normalized = "ecut-Ab34Ef-Gh56Jk-Mn78Pq-Rs90Tu"

        val expectedVaultHash = sha256Hex("ecut:vault:$normalized").take(32)
        val expectedAuthHash = sha256Hex("ecut:auth:$normalized")

        val vaultId = SyncCrypto.deriveVaultId(secret)
        val authToken = SyncCrypto.deriveAuthToken(secret)

        assertEquals(32, vaultId.length)
        assertEquals(64, authToken.length)
        assertEquals(expectedVaultHash, vaultId)
        assertEquals(expectedAuthHash, authToken)
        assertNotEquals(vaultId, authToken.take(32))
    }

    @Test
    fun pbkdf2HmacSha256_matchesKnownTestVectorsAndNativeFastPath() {
        // Known PBKDF2-HMAC-SHA256 test vectors (password="password", salt="salt")
        val dk1 = SyncCrypto.pbkdf2HmacSha256(
            passwordBytes = "password".toByteArray(Charsets.UTF_8),
            saltBytes = "salt".toByteArray(Charsets.UTF_8),
            iterations = 1,
            keyLengthBytes = 32
        )
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            toHex(dk1)
        )

        val dk2 = SyncCrypto.pbkdf2HmacSha256(
            passwordBytes = "password".toByteArray(Charsets.UTF_8),
            saltBytes = "salt".toByteArray(Charsets.UTF_8),
            iterations = 2,
            keyLengthBytes = 32
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            toHex(dk2)
        )

        // Verify parity between native SecretKeyFactory path and pure-HmacSHA256 fallback at 200,000 iterations
        val secret = "ecut-Test12-Sync34-Key567-Abc890"
        val saltBytes = ByteArray(16) { (it + 1).toByte() }
        SyncCrypto.clearKeyCache()
        val fastPathKey = SyncCrypto.deriveEncryptionKey(secret, saltBytes, SyncCrypto.DEFAULT_ITERATIONS).encoded
        val fallbackKey = SyncCrypto.pbkdf2HmacSha256(
            passwordBytes = secret.toByteArray(Charsets.UTF_8),
            saltBytes = saltBytes,
            iterations = SyncCrypto.DEFAULT_ITERATIONS,
            keyLengthBytes = 32
        )
        assertArrayEquals(fallbackKey, fastPathKey)
    }

    @Test
    fun aes256GcmEnvelope_roundTripAndAadTamperRejection() {
        val secret = "ecut-Abc123-Def456-Ghi789-Jkl234"
        val vaultId = SyncCrypto.deriveVaultId(secret)
        val salt = SyncCrypto.generateRandomSaltBase64()
        val plaintext = """{"schemaVersion":1,"courses":[{"name":"高等数学","syncId":"s-1"}]}""".toByteArray(Charsets.UTF_8)

        val envelope = SyncCrypto.encrypt(
            plaintext = plaintext,
            secret = secret,
            saltBase64 = salt,
            vaultId = vaultId,
            scope = SyncScope.MANUAL_COURSES
        )

        assertEquals(SyncCrypto.CIPHER_NAME, envelope.cipher)
        assertEquals(SyncCrypto.KDF_NAME, envelope.kdf)
        assertEquals(SyncCrypto.DEFAULT_ITERATIONS, envelope.iterations)
        assertEquals(16, SyncBase64.decode(envelope.salt)?.size)
        assertEquals(12, SyncBase64.decode(envelope.iv)?.size)

        // 1. Valid decrypt succeeds byte-for-byte
        val decrypted = SyncCrypto.decrypt(envelope, secret, vaultId, SyncScope.MANUAL_COURSES)
        assertArrayEquals(plaintext, decrypted)

        // 2. Cross-scope ciphertext swap MUST fail AAD authentication
        try {
            SyncCrypto.decrypt(envelope, secret, vaultId, SyncScope.REMINDERS)
            fail("Cross-scope decryption should have failed AAD verification")
        } catch (e: SyncCryptoException) {
            assertEquals(SyncCryptoException.ErrorCode.DECRYPTION_FAILED, e.code)
        }

        // 3. Wrong secret MUST fail decryption
        try {
            SyncCrypto.decrypt(envelope, "ecut-Wrong1-Secret-999999-AAAAAA", vaultId, SyncScope.MANUAL_COURSES)
            fail("Wrong secret decryption should have failed")
        } catch (e: SyncCryptoException) {
            assertEquals(SyncCryptoException.ErrorCode.DECRYPTION_FAILED, e.code)
        }

        // 4. Tampered ciphertext bit MUST fail GCM tag check
        val rawPayload = SyncBase64.decode(envelope.payload)!!
        rawPayload[0] = (rawPayload[0].toInt() xor 0x01).toByte()
        val tampered = envelope.copy(payload = SyncBase64.encode(rawPayload))
        try {
            SyncCrypto.decrypt(tampered, secret, vaultId, SyncScope.MANUAL_COURSES)
            fail("Tampered ciphertext should have failed GCM verification")
        } catch (e: SyncCryptoException) {
            assertEquals(SyncCryptoException.ErrorCode.DECRYPTION_FAILED, e.code)
        }
    }

    @Test
    fun syncSecretFormatAndEndpointValidation() {
        val generated = SyncCrypto.generateSyncSecret()
        assertTrue(
            "Generated secret format mismatch: $generated",
            generated.matches(Regex("^ecut-[A-Za-z0-9]{6}-[A-Za-z0-9]{6}-[A-Za-z0-9]{6}-[A-Za-z0-9]{6}$"))
        )

        assertEquals(
            "https://sync.course.ysqgd.top",
            SyncCrypto.validateAndNormalizeEndpoint("  https://sync.course.ysqgd.top///  ").getOrThrow()
        )
        assertEquals(
            SyncCrypto.DEFAULT_ENDPOINT_URL,
            SyncCrypto.validateAndNormalizeEndpoint("").getOrThrow()
        )
        assertTrue(SyncCrypto.validateAndNormalizeEndpoint("http://sync.course.ysqgd.top").isFailure)
        assertTrue(SyncCrypto.validateAndNormalizeEndpoint("javascript:alert(1)").isFailure)
        assertTrue(SyncCrypto.validateAndNormalizeEndpoint("https://user:pass@sync.course.ysqgd.top").isFailure)
    }

    @Test
    fun syncBase64_roundTripsAllByteLengths() {
        for (len in 0..48) {
            val bytes = ByteArray(len) { ((it * 37) and 0xFF).toByte() }
            val encoded = SyncBase64.encode(bytes)
            assertEquals(0, encoded.length % 4)
            assertFalse(encoded.contains("\n"))
            if (len == 0) {
                assertEquals("", encoded)
            } else {
                val decoded = SyncBase64.decode(encoded)
                assertArrayEquals(bytes, decoded)
            }
        }
    }

    @Test
    fun syncMerger_enforcesDeterministicLwwAndTieBreakers() {
        val baseCourse = SyncCourseDTO(
            syncId = "course-1",
            year = 2025,
            term = 2,
            name = "线性代数",
            teacher = "张老师",
            position = "3-101",
            day = 1,
            sectionsCsv = "1,2",
            weeksCsv = "1,2,3",
            weekType = "all",
            originalWeeks = "1-3周",
            isManual = true,
            updatedAtMillis = 1000L,
            deletedAtMillis = null,
            updatedByDeviceId = "device-a"
        )

        // Higher updatedAtMillis wins
        val newerCourse = baseCourse.copy(name = "线性代数A", updatedAtMillis = 2000L)
        assertTrue(SyncMerger.shouldPreferCourse(newerCourse, baseCourse))
        assertFalse(SyncMerger.shouldPreferCourse(baseCourse, newerCourse))

        // Same timestamp: deleted tombstone wins over active
        val deletedTie = baseCourse.copy(deletedAtMillis = 1000L, updatedByDeviceId = "device-0")
        assertTrue(SyncMerger.shouldPreferCourse(deletedTie, baseCourse))
        assertFalse(SyncMerger.shouldPreferCourse(baseCourse, deletedTie))

        // Same timestamp + both active: lexicographically larger deviceId wins
        val devBTie = baseCourse.copy(name = "线性代数B", updatedByDeviceId = "device-b")
        assertTrue(SyncMerger.shouldPreferCourse(devBTie, baseCourse))
        assertFalse(SyncMerger.shouldPreferCourse(baseCourse, devBTie))

        // Reminder tie-breaker: deleted > isDone=true > larger deviceId
        val baseRem = SyncReminderDTO(
            syncId = "rem-1",
            courseName = "线性代数",
            title = "交作业",
            note = "",
            triggerAtMillis = 5000L,
            leadMinutes = 0,
            isDone = false,
            createdAt = 100L,
            updatedAtMillis = 1000L,
            deletedAtMillis = null,
            updatedByDeviceId = "device-z"
        )
        val doneTie = baseRem.copy(isDone = true, updatedByDeviceId = "device-a")
        val deletedRemTie = baseRem.copy(isDone = false, deletedAtMillis = 1000L, updatedByDeviceId = "device-0")

        assertTrue(SyncMerger.shouldPreferReminder(doneTie, baseRem))
        assertTrue(SyncMerger.shouldPreferReminder(deletedRemTie, doneTie))

        // Merge + 60-day tombstone GC cutoff
        val expiredTombstone = baseCourse.copy(
            syncId = "course-expired",
            updatedAtMillis = 100L,
            deletedAtMillis = 100L
        )
        val merged = SyncMerger.mergeCourses(
            local = listOf(baseCourse, expiredTombstone),
            remote = listOf(devBTie),
            tombstoneCutoffMillis = 500L
        )
        assertEquals(1, merged.size)
        assertEquals("course-1", merged[0].syncId)
        assertEquals("线性代数B", merged[0].name)
    }

    private fun sha256Hex(text: String): String =
        toHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
