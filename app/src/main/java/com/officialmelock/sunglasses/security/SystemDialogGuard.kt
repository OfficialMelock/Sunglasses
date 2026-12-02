// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

/**
 * Prevents MainActivity's background auto-lock from interrupting Sunglasses' own transient
 * Android system dialogs (VpnService.prepare consent, SAF file pickers, contact picker).
 *
 * Security invariants:
 * - Cleared immediately on Activity.onResume().
 * - Expires automatically after 60 seconds.
 * - NEVER suppresses Screen-Off Panic Quick-Switch (Power button or display timeout).
 */
object SystemDialogGuard {

    @Volatile
    private var suppressUntilMs: Long = 0L

    fun allowTransientSystemDialog(durationMs: Long = 60_000L) {
        suppressUntilMs = System.currentTimeMillis() + durationMs
    }

    fun isSuppressedNow(): Boolean {
        return System.currentTimeMillis() < suppressUntilMs
    }

    fun clear() {
        suppressUntilMs = 0L
    }
}
