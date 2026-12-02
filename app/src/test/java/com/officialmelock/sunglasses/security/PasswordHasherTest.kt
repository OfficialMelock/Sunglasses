// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun hashAndVerifySucceedsForMatchingPassword() {
        val hash = PasswordHasher.hashPassword("S3cur3!Sunglasses".toCharArray())
        assertTrue(PasswordHasher.verifyPassword("S3cur3!Sunglasses".toCharArray(), hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPassword".toCharArray(), hash))
    }

    @Test
    fun hashingSamePasswordProducesDistinctSaltedHashes() {
        val hash1 = PasswordHasher.hashPassword("MyPass123!".toCharArray())
        val hash2 = PasswordHasher.hashPassword("MyPass123!".toCharArray())
        assertNotEquals(hash1, hash2)
        assertTrue(PasswordHasher.verifyPassword("MyPass123!".toCharArray(), hash1))
        assertTrue(PasswordHasher.verifyPassword("MyPass123!".toCharArray(), hash2))
    }

    @Test
    fun tamperedHashRecordFailsVerification() {
        val hash = PasswordHasher.hashPassword("Test1234".toCharArray())
        assertFalse(PasswordHasher.verifyPassword("Test1234".toCharArray(), hash + "x"))
        assertFalse(PasswordHasher.verifyPassword("Test1234".toCharArray(), "invalid-format"))
    }

    @Test
    fun strengthEvaluatorRatesPasswordsProperly() {
        assertTrue(PasswordHasher.evaluateStrength("123").score == 0)
        assertTrue(PasswordHasher.evaluateStrength("1234").score == 1)
        assertTrue(PasswordHasher.evaluateStrength("StrongP@ss2026!").score >= 4)
    }
}
