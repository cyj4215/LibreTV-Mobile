package com.cyj4215.libretvmobile.player

import androidx.lifecycle.Lifecycle

object PlayerLifecyclePolicy {
    fun shouldPauseOnCreation(state: Lifecycle.State): Boolean =
        !state.isAtLeast(Lifecycle.State.STARTED)

    fun shouldResumeOnStart(pausedByLifecycle: Boolean): Boolean = pausedByLifecycle
}
