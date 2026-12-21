package com.music.bitchord.ui.player

import androidx.compose.ui.geometry.Rect

/**
 * Hook allowing the shared player UI (e.g. long-pressing Play/Pause or tapping
 * Audio Effects in a menu) to open the host app's floating Audio Effects window
 * anchored to a screen [Rect] (or centred when null).
 */
object PlayFx {
    var openWindow: (anchor: Rect?) -> Unit = {}
}
