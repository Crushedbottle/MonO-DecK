package com.nothingmedia.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.PlaybackState
import android.view.KeyEvent

class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val controller = MediaSessions.pick(MediaSessions.activeControllers(context))

        if (controller != null) {
            val tc = controller.transportControls
            when (action) {
                WidgetUpdater.ACTION_PLAY_PAUSE -> {
                    val st = controller.playbackState?.state
                    if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) tc.pause() else tc.play()
                }
                WidgetUpdater.ACTION_PREV -> tc.skipToPrevious()
                WidgetUpdater.ACTION_NEXT -> tc.skipToNext()
            }
            return
        }

        // No active session (player closed): fall back to a hardware-style media key.
        val code = when (action) {
            WidgetUpdater.ACTION_PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            WidgetUpdater.ACTION_PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            WidgetUpdater.ACTION_NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            else -> return
        }
        val am = context.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
