package com.nothingmedia.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.session.PlaybackState
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream

data class Snapshot(
    val title: String,
    val artist: String,
    val pkg: String,
    val appName: String,
    val durationMs: Long,
    val positionMs: Long,
    val positionTs: Long,
    val speed: Float,
    val state: Int,
    val hasSession: Boolean
) {
    val isPlayingState: Boolean
        get() = state == PlaybackState.STATE_PLAYING

    /** Pause icon is shown while playing or buffering. */
    val showsPause: Boolean
        get() = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING

    fun position(now: Long = SystemClock.elapsedRealtime()): Long {
        var p = positionMs
        if (state == PlaybackState.STATE_PLAYING && positionTs in 1..now) {
            val sp = if (speed > 0f) speed else 1f
            p += ((now - positionTs) * sp).toLong()
        }
        return if (durationMs > 0) p.coerceIn(0L, durationMs) else p.coerceAtLeast(0L)
    }
}

/** Persists the last known track, playback state and monochrome art so the widget never goes blank. */
class MediaStateStore(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("nmp_state", Context.MODE_PRIVATE)
    private val artFile = File(app.filesDir, "art_mono.png")

    fun snapshot(): Snapshot = Snapshot(
        title = prefs.getString("title", "") ?: "",
        artist = prefs.getString("artist", "") ?: "",
        pkg = prefs.getString("pkg", "") ?: "",
        appName = prefs.getString("app_name", "") ?: "",
        durationMs = prefs.getLong("duration", 0L),
        positionMs = prefs.getLong("position", 0L),
        positionTs = prefs.getLong("position_ts", 0L),
        speed = prefs.getFloat("speed", 1f),
        state = prefs.getInt("state", PlaybackState.STATE_NONE),
        hasSession = prefs.getBoolean("has_session", false)
    )

    fun saveTrack(title: String, artist: String, pkg: String, appName: String, durationMs: Long) {
        prefs.edit()
            .putString("title", title)
            .putString("artist", artist)
            .putString("pkg", pkg)
            .putString("app_name", appName)
            .putLong("duration", durationMs)
            .apply()
    }

    fun savePlayback(state: Int, positionMs: Long, positionTs: Long, speed: Float, hasSession: Boolean) {
        prefs.edit()
            .putInt("state", state)
            .putLong("position", positionMs)
            .putLong("position_ts", positionTs)
            .putFloat("speed", speed)
            .putBoolean("has_session", hasSession)
            .apply()
    }

    /** Keeps the cached track but freezes it as paused (player closed / swiped away). */
    fun markStopped() {
        val s = snapshot()
        savePlayback(PlaybackState.STATE_PAUSED, s.position(), SystemClock.elapsedRealtime(), 1f, false)
    }

    val artKey: String get() = prefs.getString("art_key", "") ?: ""

    fun saveArt(mono: Bitmap, key: String) {
        try {
            val tmp = File(app.filesDir, "art_mono.tmp")
            FileOutputStream(tmp).use { mono.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!tmp.renameTo(artFile)) {
                artFile.delete()
                tmp.renameTo(artFile)
            }
            prefs.edit().putString("art_key", key).apply()
        } catch (e: Exception) {
            // keep going without art
        }
    }

    fun clearArt() {
        artFile.delete()
        prefs.edit().remove("art_key").apply()
    }

    fun loadArt(): Bitmap? = try {
        if (artFile.exists()) BitmapFactory.decodeFile(artFile.absolutePath) else null
    } catch (e: Exception) {
        null
    }
}
