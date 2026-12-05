package com.nothingmedia.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object WidgetUpdater {

    const val ACTION_PLAY_PAUSE = "com.nothingmedia.widget.action.PLAY_PAUSE"
    const val ACTION_PREV = "com.nothingmedia.widget.action.PREV"
    const val ACTION_NEXT = "com.nothingmedia.widget.action.NEXT"

    private const val REQ_TRACK = 100
    private const val REQ_PLAY_PAUSE = 101
    private const val REQ_PREV = 102
    private const val REQ_NEXT = 103

    private const val GAP_DP = 6f
    private const val SAFE_MARGIN_DP = 16f

    // marquee text placement / size, as fractions of the pill height d
    private const val TITLE_SIZE = 0.22f
    private const val ARTIST_SIZE = 0.16f
    private const val TEXT_TOP = 0.385f
    private const val TEXT_LEFT = 1.03f   // art circle + padding
    private const val TEXT_RIGHT = 0.30f  // pill end cap

    private class Geo(val d: Int, val trackW: Int, val progW: Int)

    private fun ids(context: Context, mgr: AppWidgetManager): IntArray =
        mgr.getAppWidgetIds(ComponentName(context, MediaWidgetProvider::class.java))

    /** All sizes derive from the widget's real dp size so circles stay 1:1 at any resize. */
    private fun geometry(context: Context, options: Bundle): Geo {
        val density = context.resources.displayMetrics.density
        val land = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        var wDp = options.getInt(
            if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0
        )
        var hDp = options.getInt(
            if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0
        )
        if (wDp <= 0) wDp = 300
        if (hDp <= 0) hDp = 120
        val gap = (GAP_DP * density).roundToInt()
        val availW = ((wDp - SAFE_MARGIN_DP) * density).toInt()
        val availH = ((hDp - SAFE_MARGIN_DP) * density).toInt()
        var d = (availH - gap) / 2
        d = min(d, (availW * 0.27f).toInt())
        d = max(d, (24 * density).toInt())
        val trackW = max(d * 2, availW - gap - d)
        val progW = max(d * 2, availW - 2 * d - 2 * gap)
        return Geo(d, trackW, progW)
    }

    // ------------------------------------------------------------------ FULL updates
    // These re-set title/artist text and setSelected (marquee restarts). Only used when the
    // track, art or widget size changes.

    fun updateAll(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = ids(app, mgr)
        if (ids.isEmpty()) return
        val store = MediaStateStore(app)
        val snap = store.snapshot()
        val art = store.loadArt()
        for (id in ids) mgr.updateAppWidget(id, build(app, snap, art, mgr.getAppWidgetOptions(id)))
    }

    fun updateOne(context: Context, id: Int) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val store = MediaStateStore(app)
        mgr.updateAppWidget(id, build(app, store.snapshot(), store.loadArt(), mgr.getAppWidgetOptions(id)))
    }

    // ------------------------------------------------------------------ PARTIAL updates
    // Never touch txt_title / txt_artist or setSelected, so the marquee keeps scrolling.

    /** Play/pause + prev/next icons and progress (play state changed, track did not). */
    fun updatePlayback(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = ids(app, mgr)
        if (ids.isEmpty()) return
        val snap = MediaStateStore(app).snapshot()
        val density = app.resources.displayMetrics.density
        for (id in ids) {
            val g = geometry(app, mgr.getAppWidgetOptions(id))
            val rv = RemoteViews(app.packageName, R.layout.widget_media)
            bindPlaybackViews(rv, snap, g, density)
            bindClicks(app, rv, snap.pkg)
            mgr.partiallyUpdateAppWidget(id, rv)
        }
    }

    /** 1 Hz tick: ONLY the progress/elapsed-time bitmap (plus click listeners, never text). */
    fun updateProgress(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = ids(app, mgr)
        if (ids.isEmpty()) return
        val snap = MediaStateStore(app).snapshot()
        val density = app.resources.displayMetrics.density
        for (id in ids) {
            val g = geometry(app, mgr.getAppWidgetOptions(id))
            val rv = RemoteViews(app.packageName, R.layout.widget_media)
            rv.setImageViewBitmap(R.id.img_progress, progressBitmap(snap, g, density))
            bindClicks(app, rv, snap.pkg)
            mgr.partiallyUpdateAppWidget(id, rv)
        }
    }

    // ------------------------------------------------------------------ building

    private fun fmt(ms: Long): String {
        val s = max(0L, ms / 1000L)
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    private fun progressBitmap(snap: Snapshot, g: Geo, density: Float): Bitmap {
        val dur = snap.durationMs
        val pos = snap.position()
        val frac = if (dur > 0) pos.toFloat() / dur else 0f
        val total = if (dur > 0) fmt(dur) else "--:--"
        return DotRenderer.progressPill(g.progW, g.d, density, frac, fmt(pos), total)
    }

    private fun bindPlaybackViews(rv: RemoteViews, snap: Snapshot, g: Geo, density: Float) {
        val navColor = if (snap.hasSession) DotRenderer.WHITE else DotRenderer.MUTED
        val playIcon = if (snap.showsPause) DotRenderer.Icon.PAUSE else DotRenderer.Icon.PLAY
        rv.setImageViewBitmap(R.id.img_play, DotRenderer.circleButton(g.d, density, playIcon, DotRenderer.WHITE))
        rv.setImageViewBitmap(R.id.img_prev, DotRenderer.circleButton(g.d, density, DotRenderer.Icon.PREV, navColor))
        rv.setImageViewBitmap(R.id.img_next, DotRenderer.circleButton(g.d, density, DotRenderer.Icon.NEXT, navColor))
        rv.setImageViewBitmap(R.id.img_progress, progressBitmap(snap, g, density))
    }

    private fun build(context: Context, snap: Snapshot, art: Bitmap?, options: Bundle): RemoteViews {
        val density = context.resources.displayMetrics.density
        val g = geometry(context, options)
        val rv = RemoteViews(context.packageName, R.layout.widget_media)

        val hasTrack = snap.title.isNotBlank()
        val locale = Locale.getDefault()
        val appName = if (hasTrack) snap.appName.ifBlank { "Music" } else "Nothing"
        val title = (if (hasTrack) snap.title else "Nothing playing").uppercase(locale)
        val artist = (
            if (hasTrack) snap.artist
            else if (MediaSessions.isListenerEnabled(context)) "Play something"
            else "Tap to set up"
            ).uppercase(locale)

        // Bitmap carries pill + album art + dot-matrix app name; title/artist are marquee TextViews.
        rv.setImageViewBitmap(
            R.id.img_track,
            DotRenderer.trackPill(g.trackW, g.d, density, appName, "", "", art)
        )

        rv.setViewPadding(
            R.id.text_overlay,
            (g.d * TEXT_LEFT).toInt(),
            (g.d * TEXT_TOP).toInt(),
            (g.d * TEXT_RIGHT).toInt(),
            0
        )
        rv.setTextViewText(R.id.txt_title, title)
        rv.setTextViewText(R.id.txt_artist, artist)
        rv.setTextViewTextSize(R.id.txt_title, TypedValue.COMPLEX_UNIT_PX, g.d * TITLE_SIZE)
        rv.setTextViewTextSize(R.id.txt_artist, TypedValue.COMPLEX_UNIT_PX, g.d * ARTIST_SIZE)
        // starts the marquee on launcher side (only here, never in the 1 s tick)
        rv.setBoolean(R.id.txt_title, "setSelected", true)
        rv.setBoolean(R.id.txt_artist, "setSelected", true)

        bindPlaybackViews(rv, snap, g, density)
        bindClicks(context, rv, snap.pkg)
        return rv
    }

    /** Attaches the click action of every interactive view. Called on every single update. */
    private fun bindClicks(context: Context, rv: RemoteViews, pkg: String) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val launch = if (pkg.isNotEmpty()) context.packageManager.getLaunchIntentForPackage(pkg) else null
        val trackIntent = (launch ?: Intent(context, MainActivity::class.java)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPlayer = PendingIntent.getActivity(context, REQ_TRACK, trackIntent, flags)
        rv.setOnClickPendingIntent(R.id.img_track, openPlayer)
        rv.setOnClickPendingIntent(R.id.text_overlay, openPlayer) // overlay sits above the bitmap

        rv.setOnClickPendingIntent(R.id.img_play, controlIntent(context, ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE))
        rv.setOnClickPendingIntent(R.id.img_prev, controlIntent(context, ACTION_PREV, REQ_PREV))
        rv.setOnClickPendingIntent(R.id.img_next, controlIntent(context, ACTION_NEXT, REQ_NEXT))
    }

    /** Explicit broadcast to the widget provider itself. */
    private fun controlIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MediaWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
