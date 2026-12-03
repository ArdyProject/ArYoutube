package com.ardyproject.aryoutube

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.webkit.WebView

/**
 * WebView that can keep media playing when the window is not visible.
 *
 * Important: we only spoof visibility for *audio* continuity.
 * Forcing VISIBLE while the surface is gone is a known cause of
 * permanent black video frames on many devices / WebView versions.
 * When the window is actually GONE/INVISIBLE we still report VISIBLE
 * to Chromium (so audio continues), but we do not touch layer type
 * or force a redraw that would detach the video surface.
 */
class BackgroundAudioWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : WebView(context, attrs, defStyleAttr) {

    var keepBackgroundAudio: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepBackgroundAudio && visibility != View.VISIBLE) {
            // Tell Chromium the page is still "visible" so media is not paused,
            // but only for non-VISIBLE states (INVISIBLE / GONE).
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}
