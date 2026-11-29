package cz.klipper.klippercontrol.auto

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.content.edit
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.PrinterState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

object CarMediaBridge {
    const val PREF_KEY = "aa_coolwalk_media_widget"
    const val PREF_CAM_SNAPSHOT = "aa_coolwalk_cam_snapshot"
    private const val CUSTOM_ACTION_REFRESH_CAM = "cz.klipper.klippercontrol.aa.REFRESH_CAM"
    private const val SNAPSHOT_REFRESH_INTERVAL_MS = 5000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSessionCompat? = null
    private var collectJob: Job? = null
    private var snapshotLoopJob: Job? = null
    private var lastUpdateMs: Long = 0L
    private var lastPrintState: String = ""
    private var lastPct: Int = -1
    private var lastProfileId: String = ""
    private var cachedArtKey: String = ""
    private var cachedArtBitmap: Bitmap? = null

    @Volatile
    private var latestCamBitmap: Bitmap? = null
    @Volatile
    private var latestCamProfileId: String = ""

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_KEY, false)
    }

    fun isCameraSnapshotEnabled(context: Context): Boolean {
        return context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_CAM_SNAPSHOT, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
            putBoolean(PREF_KEY, enabled)
        }
        setServiceComponentEnabled(appCtx, enabled)
        if (enabled) {
            ensureSession(appCtx)
        } else {
            releaseSession()
        }
    }

    fun setCameraSnapshotEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
            putBoolean(PREF_CAM_SNAPSHOT, enabled)
        }
        if (!enabled) {
            latestCamBitmap = null
            cachedArtKey = ""
        }
        if (isEnabled(appCtx)) {
            ensureSession(appCtx)
            if (enabled) {
                triggerImmediateSnapshot(appCtx)
            } else {
                updateSession(appCtx, force = true)
            }
        }
    }

    fun syncFromPrefs(context: Context) {
        val appCtx = context.applicationContext
        val enabled = isEnabled(appCtx)
        setServiceComponentEnabled(appCtx, enabled)
        if (enabled) {
            ensureSession(appCtx)
        } else {
            releaseSession()
        }
    }

    private fun setServiceComponentEnabled(context: Context, enabled: Boolean) {
        try {
            val cn = ComponentName(context, KlipperCarMediaService::class.java)
            val targetState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (context.packageManager.getComponentEnabledSetting(cn) != targetState) {
                context.packageManager.setComponentEnabledSetting(
                    cn,
                    targetState,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Exception) { }
    }

    @Synchronized
    fun ensureSession(context: Context): MediaSessionCompat {
        val appCtx = context.applicationContext
        mediaSession?.let { existing ->
            startObserving(appCtx)
            startSnapshotLoop(appCtx)
            return existing
        }

        val session = MediaSessionCompat(appCtx, "KlipperCarMedia").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    val st = PrinterSession.moonraker.state.value
                    if (st.printState == "paused") {
                        PrinterSession.moonraker.resumePrint()
                    } else if (!st.connected) {
                        CarPrinterHelper.ensureSessionInitialized(appCtx)
                    }
                    updateSession(appCtx, force = true)
                }

                override fun onPause() {
                    if (PrinterSession.moonraker.state.value.printState == "printing") {
                        PrinterSession.moonraker.pausePrint()
                    }
                    updateSession(appCtx, force = true)
                }

                override fun onSkipToNext() {
                    CarPrinterHelper.cycleNextProfile(appCtx)
                    latestCamBitmap = null
                    triggerImmediateSnapshot(appCtx)
                    updateSession(appCtx, force = true)
                }

                override fun onCustomAction(action: String?, extras: Bundle?) {
                    if (action == CUSTOM_ACTION_REFRESH_CAM) {
                        triggerImmediateSnapshot(appCtx)
                    }
                }

                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    val id = mediaId?.removePrefix("profile_").orEmpty()
                    if (id.isNotBlank()) {
                        CarPrinterHelper.switchProfile(appCtx, id)
                        latestCamBitmap = null
                        triggerImmediateSnapshot(appCtx)
                        updateSession(appCtx, force = true)
                    }
                }
            })
            isActive = true
        }
        mediaSession = session
        startObserving(appCtx)
        startSnapshotLoop(appCtx)
        updateSession(appCtx, force = true)
        return session
    }

    private fun startObserving(context: Context) {
        if (collectJob?.isActive == true) return
        collectJob = scope.launch {
            PrinterSession.moonraker.state.collect {
                if (isEnabled(context)) {
                    updateSession(context, force = false)
                }
            }
        }
    }

    private fun startSnapshotLoop(context: Context) {
        if (snapshotLoopJob?.isActive == true) return
        snapshotLoopJob = scope.launch {
            while (isActive) {
                if (isEnabled(context) && isCameraSnapshotEnabled(context)) {
                    val st = PrinterSession.moonraker.state.value
                    if (st.connected) {
                        val profileId = PrinterSession.currentProfileId
                        val res = CarSnapshotHelper.fetchSnapshot(
                            context = context,
                            camIndex = 0,
                            maxWidth = 480,
                            maxHeight = 480
                        )
                        if (res.bitmap != null) {
                            latestCamBitmap = res.bitmap
                            latestCamProfileId = profileId
                            cachedArtKey = ""
                            updateSession(context, force = true)
                        }
                    }
                }
                delay(SNAPSHOT_REFRESH_INTERVAL_MS)
            }
        }
    }

    private fun triggerImmediateSnapshot(context: Context) {
        if (!isEnabled(context) || !isCameraSnapshotEnabled(context)) return
        scope.launch {
            val profileId = PrinterSession.currentProfileId
            val res = CarSnapshotHelper.fetchSnapshot(
                context = context,
                camIndex = 0,
                maxWidth = 480,
                maxHeight = 480
            )
            if (res.bitmap != null) {
                latestCamBitmap = res.bitmap
                latestCamProfileId = profileId
                cachedArtKey = ""
                updateSession(context, force = true)
            }
        }
    }

    @Synchronized
    fun releaseSession() {
        collectJob?.cancel()
        collectJob = null
        snapshotLoopJob?.cancel()
        snapshotLoopJob = null
        mediaSession?.let {
            it.isActive = false
            it.release()
        }
        mediaSession = null
        cachedArtKey = ""
        cachedArtBitmap = null
        latestCamBitmap = null
    }

    fun updateSession(context: Context, force: Boolean = false) {
        val session = mediaSession ?: return
        val st = PrinterSession.moonraker.state.value
        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
        val now = System.currentTimeMillis()
        val profileId = PrinterSession.currentProfileId

        val changed = st.printState != lastPrintState ||
            pct != lastPct ||
            profileId != lastProfileId

        if (!force && !changed && now - lastUpdateMs < 2000L) return

        lastUpdateMs = now
        lastPrintState = st.printState
        lastPct = pct
        lastProfileId = profileId

        val profileName = PrinterSession.currentProfileName.ifBlank { "Klipper" }
        val fileShort = st.filename.substringAfterLast("/").ifBlank { "Připraveno" }
        val remSec = CarPrinterHelper.computeRemainingSeconds(st)

        val title = when {
            !st.connected -> "$profileName • Odpojeno"
            st.printState == "printing" || st.printState == "paused" -> "$pct% • $fileShort"
            st.printState == "complete" -> "Dokončeno • $fileShort"
            st.printState == "error" -> "Chyba • $fileShort"
            else -> "$profileName • ${CarPrinterHelper.localizedStateLabel(st)}"
        }

        val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder }
            ?: st.toolheads.firstOrNull()
        val artist = if (st.connected && activeTool != null) {
            String.format(
                Locale.US,
                "%s • T %.0f°/%.0f° • B %.0f°/%.0f°",
                profileName,
                activeTool.temp,
                activeTool.target,
                st.bedTemp,
                st.bedTarget
            )
        } else {
            st.statusText.ifBlank { profileName }
        }

        val album = when {
            remSec != null && st.totalLayers > 0 ->
                "Zbývá ~${CarPrinterHelper.formatDuration(remSec)} • Vrstva ${st.currentLayer}/${st.totalLayers}"
            remSec != null ->
                "Zbývá ~${CarPrinterHelper.formatDuration(remSec)}"
            st.totalLayers > 0 ->
                "Vrstva ${st.currentLayer}/${st.totalLayers}"
            else -> CarPrinterHelper.localizedStateLabel(st)
        }

        val durationMs = 100_000L
        val posMs = (pct * 1000L).coerceIn(0L, durationMs)

        val camBmp = if (isCameraSnapshotEnabled(context) && latestCamProfileId == profileId) {
            latestCamBitmap
        } else {
            null
        }

        val art = if (camBmp != null && st.connected) {
            CarSnapshotHelper.renderCoolwalkSnapshotArtwork(camBmp, pct, st)
        } else {
            val artKey = "$profileName|$pct|${st.printState}|${activeTool?.temp?.toInt() ?: 0}|${st.bedTemp.toInt()}"
            if (artKey == cachedArtKey && cachedArtBitmap != null) {
                cachedArtBitmap!!
            } else {
                renderStatusArtwork(profileName, pct, st).also {
                    cachedArtKey = artKey
                    cachedArtBitmap = it
                }
            }
        }

        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, profileId.ifBlank { "active" })
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, art)
            .build()
        session.setMetadata(metadata)

        val pbState = when {
            !st.connected -> PlaybackStateCompat.STATE_PAUSED
            st.printState == "printing" -> PlaybackStateCompat.STATE_PLAYING
            st.printState == "paused" -> PlaybackStateCompat.STATE_PAUSED
            else -> PlaybackStateCompat.STATE_PAUSED
        }

        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT

        val pbBuilder = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(pbState, posMs, 0f)

        if (isCameraSnapshotEnabled(context)) {
            pbBuilder.addCustomAction(
                PlaybackStateCompat.CustomAction.Builder(
                    CUSTOM_ACTION_REFRESH_CAM,
                    "Obnovit snímek",
                    android.R.drawable.ic_popup_sync
                ).build()
            )
        }

        session.setPlaybackState(pbBuilder.build())
    }

    private fun renderStatusArtwork(profileName: String, pct: Int, st: PrinterState): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        c.drawColor(Color.parseColor("#0F172A"))

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 18f
            color = Color.parseColor("#1E293B")
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 18f
            strokeCap = Paint.Cap.ROUND
            color = when (st.printState) {
                "printing" -> Color.parseColor("#3B82F6")
                "paused" -> Color.parseColor("#F59E0B")
                "complete" -> Color.parseColor("#10B981")
                "error" -> Color.parseColor("#EF4444")
                else -> Color.parseColor("#64748B")
            }
        }

        val oval = RectF(28f, 28f, size - 28f, size - 28f)
        c.drawArc(oval, 0f, 360f, false, trackPaint)
        val sweep = (pct.coerceIn(0, 100) / 100f) * 360f
        if (sweep > 0f) {
            c.drawArc(oval, -90f, sweep, false, arcPaint)
        }

        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        val mainText = if (st.connected) "$pct%" else "OFF"
        c.drawText(mainText, size / 2f, size / 2f + 14f, pctPaint)
        c.drawText(profileName.take(12), size / 2f, size / 2f + 46f, subPaint)

        return bmp
    }
}
