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

    /** Prefers a playing session, then one that has a title, then the top-priority session. */
    fun pick(list: List<MediaController>): MediaController? {
        if (list.isEmpty()) return null
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }?.let { return it }
        list.firstOrNull { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }?.let { return it }
        return list.first()
    }
}
