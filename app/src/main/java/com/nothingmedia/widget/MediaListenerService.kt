package com.nothingmedia.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Bound by the system once Notification Access is granted. It follows the active media
 * sessions of every player app, caches the last track and drives the 1-second progress tick
 * (only while playing AND the screen is interactive).
 */
class MediaListenerService : NotificationListenerService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var store: MediaStateStore

    @Volatile private var controllers: List<MediaController> = emptyList()
    @Volatile private var connected = false
    @Volatile private var lastWidgetKey: String? = null
    private var sessionManager: MediaSessionManager? = null
    private var screenReceiverRegistered = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = requestSync()
        override fun onMetadataChanged(metadata: MediaMetadata?) = requestSync()
        override fun onSessionDestroyed() = requestSync()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bind(list)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON) requestSync()
            updateTicker()
        }
    }

    private val ticker = Runnable { tick() }

    override fun onCreate() {
        super.onCreate()
        store = MediaStateStore(this)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        screenReceiverRegistered = true
    }

    override fun onListenerConnected() {
        connected = true
        lastWidgetKey = null // force one full refresh after (re)connecting
        val comp = ComponentName(this, MediaListenerService::class.java)
        try {
            val msm = getSystemService(MediaSessionManager::class.java)
            sessionManager = msm
            msm.addOnActiveSessionsChangedListener(sessionsListener, comp, mainHandler)
            bind(msm.getActiveSessions(comp))
        } catch (e: SecurityException) {
            requestSync()
        }
    }

    override fun onListenerDisconnected() {
        connected = false
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
            // ignore
        }
        unbindControllers()
        mainHandler.removeCallbacks(ticker)
        store.markStopped()
        lastWidgetKey = null
        WidgetUpdater.updateAll(this)
        try {
            NotificationListenerService.requestRebind(ComponentName(this, MediaListenerService::class.java))
        } catch (e: Exception) {
            // ignore
        }
    }

    override fun onDestroy() {
        connected = false
        mainHandler.removeCallbacks(ticker)
        unbindControllers()
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (e: Exception) {
                // ignore
            }
        }
        executor.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ sessions

    private fun unbindControllers() {
        controllers.forEach { runCatching { it.unregisterCallback(controllerCallback) } }
        controllers = emptyList()
    }

    private fun bind(list: List<MediaController>?) {
        unbindControllers()
        val fresh = list ?: emptyList()
        fresh.forEach { it.registerCallback(controllerCallback, mainHandler) }
        controllers = fresh
        requestSync()
    }

    private fun requestSync() {
        try {
            executor.execute {
                try {
                    sync()
                } catch (t: Throwable) {
                    // never crash the listener
                }
            }
        } catch (e: RejectedExecutionException) {
            // service is shutting down
        }
    }

    private fun first(vararg s: String?): String? = s.firstOrNull { !it.isNullOrBlank() }?.trim()

    private fun sync() {
        val c = MediaSessions.pick(controllers)
        if (c == null) {
            store.markStopped()
        } else {
            val md = c.metadata
            val title = md?.let {
                first(it.getString(MediaMetadata.METADATA_KEY_TITLE), it.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            }
            if (md != null && title != null) {
                val artist = first(
                    md.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                    md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                    md.getString(MediaMetadata.METADATA_KEY_AUTHOR)
                ) ?: ""
                val pkg = c.packageName
                store.saveTrack(title, artist, pkg, appLabel(pkg), md.getLong(MediaMetadata.METADATA_KEY_DURATION))

                val key = "$title|$artist|$pkg"
                val art = extractArt(md)
                if (art != null && store.artKey != key) {
                    store.saveArt(ArtUtils.toMonochrome(art), key)
                } else if (art == null && store.artKey != key) {
                    store.clearArt() // new track without art: do not show the previous cover
                }
            }

            val ps = c.playbackState
            val state = ps?.state ?: PlaybackState.STATE_NONE
            val pos = (ps?.position ?: 0L).coerceAtLeast(0L)
            val ts = ps?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
            val speed = ps?.playbackSpeed ?: 1f
            store.savePlayback(state, pos, ts, speed, true)
        }

        // Full update only when what the TextViews/art show has changed (restarts the marquee);
        // otherwise a partial update that leaves title/artist untouched.
        val snap = store.snapshot()
        val widgetKey = "${snap.title}|${snap.artist}|${snap.pkg}|${snap.appName}|${store.artKey}"
        if (widgetKey != lastWidgetKey) {
            lastWidgetKey = widgetKey
            WidgetUpdater.updateAll(this)
        } else {
            WidgetUpdater.updatePlayback(this)
        }
        mainHandler.post { updateTicker() }
    }

    private fun extractArt(md: MediaMetadata): Bitmap? {
        for (k in listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART,
            MediaMetadata.METADATA_KEY_ART,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON
        )) md.getBitmap(k)?.let { return it }
        for (k in listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
        )) {
            val s = md.getString(k) ?: continue
            ArtUtils.decodeUri(this, s)?.let { return it }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.')
    }

    // ------------------------------------------------------------------ 1 Hz progress ticker

    private fun shouldTick(): Boolean {
        if (!connected) return false
        if (store.snapshot().state != PlaybackState.STATE_PLAYING) return false
        return getSystemService(PowerManager::class.java).isInteractive
    }

    private fun updateTicker() {
        mainHandler.removeCallbacks(ticker)
        if (shouldTick()) mainHandler.postDelayed(ticker, 1000L)
    }

    private fun tick() {
        if (!shouldTick()) return
        WidgetUpdater.updateProgress(this)
        mainHandler.postDelayed(ticker, 1000L)
    }
}
