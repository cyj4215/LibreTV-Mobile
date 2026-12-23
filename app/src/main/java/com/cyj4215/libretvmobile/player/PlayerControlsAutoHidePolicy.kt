package com.cyj4215.libretvmobile.player

/**
 * Controls hide after a short idle period only while playing, with no error shown,
 * and while no control menu is open (which would otherwise vanish with the controls).
 */
internal fun shouldAutoHideControls(state: PlayerUiState): Boolean =
    state.isPlaying &&
        state.controlsVisible &&
        state.errorMessage == null &&
        !state.controlsInteractionHeld
