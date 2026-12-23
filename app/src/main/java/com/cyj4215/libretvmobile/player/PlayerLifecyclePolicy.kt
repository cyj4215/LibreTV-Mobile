package com.cyj4215.libretvmobile.player

import androidx.lifecycle.Lifecycle

object PlayerLifecyclePolicy {
    fun shouldPauseOnCreation(state: Lifecycle.State): Boolean =
        !state.isAtLeast(Lifecycle.State.STARTED)

    /**
     * Whether a stop should be remembered as a lifecycle pause that resumes on return.
     * Only a player that still intends to play (playWhenReady) qualifies: a manual pause
     * keeps playWhenReady=false and must stay paused, while buffering also has
     * playWhenReady=true even though isPlaying is false and must resume.
     */
    fun shouldPauseOnStop(playWhenReady: Boolean): Boolean = playWhenReady

    fun shouldResumeOnStart(pausedByLifecycle: Boolean): Boolean = pausedByLifecycle
}
