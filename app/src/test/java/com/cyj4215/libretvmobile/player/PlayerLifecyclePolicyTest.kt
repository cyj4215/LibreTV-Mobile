package com.cyj4215.libretvmobile.player

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLifecyclePolicyTest {
    @Test
    fun shouldPauseWhenControllerIsCreatedInBackground() {
        assertTrue(PlayerLifecyclePolicy.shouldPauseOnCreation(Lifecycle.State.CREATED))
        assertFalse(PlayerLifecyclePolicy.shouldPauseOnCreation(Lifecycle.State.STARTED))
    }

    @Test
    fun lifecyclePausedPlayerResumesOnStart() {
        assertTrue(PlayerLifecyclePolicy.shouldResumeOnStart(pausedByLifecycle = true))
        assertFalse(PlayerLifecyclePolicy.shouldResumeOnStart(pausedByLifecycle = false))
    }
}
