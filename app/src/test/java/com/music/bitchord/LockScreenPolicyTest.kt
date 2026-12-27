package com.music.bitchord

import com.music.bitchord.lockscreen.LockScreenController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenPolicyTest {

    @Test
    fun screenOff_showsOnlyWhenEnabledPermittedAndPlaying() {
        assertTrue(
            LockScreenController.shouldShowOnScreenOff(
                enabled = true,
                permitted = true,
                playing = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOff(
                enabled = false,
                permitted = true,
                playing = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOff(
                enabled = true,
                permitted = false,
                playing = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOff(
                enabled = true,
                permitted = true,
                playing = false,
            ),
        )
    }

    @Test
    fun screenOn_respectsDismissedVisibleAndKeyguardState() {
        assertTrue(
            LockScreenController.shouldShowOnScreenOn(
                enabled = true,
                permitted = true,
                playing = true,
                dismissed = false,
                visible = false,
                keyguardLocked = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOn(
                enabled = true,
                permitted = true,
                playing = true,
                dismissed = true,
                visible = false,
                keyguardLocked = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOn(
                enabled = true,
                permitted = true,
                playing = true,
                dismissed = false,
                visible = true,
                keyguardLocked = true,
            ),
        )
        assertFalse(
            LockScreenController.shouldShowOnScreenOn(
                enabled = true,
                permitted = true,
                playing = true,
                dismissed = false,
                visible = false,
                keyguardLocked = false,
            ),
        )
    }
}
