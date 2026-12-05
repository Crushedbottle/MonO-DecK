package com.nothingmedia.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

class MediaWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (val action = intent.action) {
            WidgetUpdater.ACTION_PLAY_PAUSE,
            WidgetUpdater.ACTION_PREV,
            WidgetUpdater.ACTION_NEXT -> handleControl(context.applicationContext, action)
            else -> super.onReceive(context, intent) // APPWIDGET_UPDATE, OPTIONS_CHANGED, ...
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        rebindListener(context)
        WidgetUpdater.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        WidgetUpdater.updateOne(context, appWidgetId)
    }

    override fun onEnabled(context: Context) {
        rebindListener(context)
    }

    // ------------------------------------------------------------------ playback control

    /**
     * 1) Ask MediaSessionManager for the active sessions (needs the notification listener
     *    component) and drive the chosen MediaController directly.
     * 2) If there is no session, it is not in a usable state, or the call throws,
     *    dispatch a media KeyEvent (DOWN + UP) through AudioManager instead.
     */
    private fun handleControl(context: Context, action: String) {
        val controller = MediaSessions.pick(MediaSessions.activeControllers(context))
        val handled = controller != null && sendViaController(controller, action)
        if (!handled) sendMediaKey(context, action)
    }

    private fun sendViaController(controller: MediaController, action: String): Boolean {
        return try {
            val ps = controller.playbackState ?: return false
            val state = ps.state
            if (state == PlaybackState.STATE_NONE || state == PlaybackState.STATE_ERROR) return false

            val tc = controller.transportControls
            val actions = ps.actions
            when (action) {
                WidgetUpdater.ACTION_PLAY_PAUSE -> {
                    if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                        tc.pause()
                    } else {
                        tc.play()
                    }
                    true
                }
                WidgetUpdater.ACTION_NEXT -> {
                    // some players report 0 actions even though they work; only bail if they declare others
                    if (actions != 0L && (actions and PlaybackState.ACTION_SKIP_TO_NEXT) == 0L) {
                        false
                    } else {
                        tc.skipToNext()
                        true
                    }
                }
                WidgetUpdater.ACTION_PREV -> {
                    if (actions != 0L && (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) == 0L) {
                        false
                    } else {
                        tc.skipToPrevious()
                        true
                    }
                }
                else -> false
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun sendMediaKey(context: Context, action: String) {
        val code = when (action) {
            WidgetUpdater.ACTION_PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            WidgetUpdater.ACTION_NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            WidgetUpdater.ACTION_PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> return
        }
        val am = context.getSystemService(AudioManager::class.java) ?: return
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun rebindListener(context: Context) {
        if (MediaSessions.isListenerEnabled(context)) {
            try {
                NotificationListenerService.requestRebind(MediaSessions.listenerComponent(context))
            } catch (e: Exception) {
                // ignore
            }
        }
    }
}
