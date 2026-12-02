// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemDialogGuardTest {

    @After
    fun tearDown() {
        SystemDialogGuard.clear()
    }

    @Test
    fun notSuppressedByDefault() {
        SystemDialogGuard.clear()
        assertFalse(SystemDialogGuard.isSuppressedNow())
    }

    @Test
    fun allowTransientDialogSuppressesUntilCleared() {
        SystemDialogGuard.allowTransientSystemDialog(durationMs = 15_000L)
        assertTrue(SystemDialogGuard.isSuppressedNow())

        SystemDialogGuard.clear()
        assertFalse(SystemDialogGuard.isSuppressedNow())
    }

    @Test
    fun zeroDurationExpiresImmediately() {
        SystemDialogGuard.allowTransientSystemDialog(durationMs = 0L)
        assertFalse(SystemDialogGuard.isSuppressedNow())
    }
}
