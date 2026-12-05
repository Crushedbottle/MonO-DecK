package com.nothingmedia.widget

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings

object MediaSessions {

    fun listenerComponent(context: Context) = ComponentName(context, MediaListenerService::class.java)

    fun isListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }
    }

    /** Needs Notification Access; returns an empty list if it has not been granted. */
    fun activeControllers(context: Context): List<MediaController> = try {
        val msm = context.getSystemService(MediaSessionManager::class.java)
        msm.getActiveSessions(listenerComponent(context))
    } catch (e: SecurityException) {
        emptyList()
    }

    /** PLAYING, BUFFERING and CONNECTING all count as "about to be / is playing". */
    fun isPlayingLike(state: Int?): Boolean =
        state == PlaybackState.STATE_PLAYING ||
            state == PlaybackState.STATE_BUFFERING ||
            state == PlaybackState.STATE_CONNECTING

    /**
     * No capability filtering at all (playbackState.actions is ignored).
     * Order: a playing-like session, otherwise the most recently updated session that has a title,
     * otherwise the most recently updated session.
     */
    fun pick(list: List<MediaController>): MediaController? {
        if (list.isEmpty()) return null
        list.firstOrNull { isPlayingLike(it.playbackState?.state) }?.let { return it }
        val recent = { c: MediaController -> c.playbackState?.lastPositionUpdateTime ?: 0L }
        val titled = list.filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }
        return (if (titled.isNotEmpty()) titled else list).maxByOrNull(recent)
    }

    /**
     * The session the widget is currently showing: same package as the cached track,
     * chosen with the same rules as [pick]. Falls back to [pick] if that app has no live session.
     */
    fun pickDisplayed(context: Context, list: List<MediaController>): MediaController? {
        if (list.isEmpty()) return null
        val pkg = MediaStateStore(context).snapshot().pkg
        if (pkg.isNotEmpty()) {
            val same = list.filter { it.packageName == pkg }
            if (same.isNotEmpty()) return pick(same)
        }
        return pick(list)
    }
}
