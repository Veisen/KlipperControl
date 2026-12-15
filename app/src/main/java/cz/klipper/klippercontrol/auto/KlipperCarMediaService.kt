package cz.klipper.klippercontrol.auto

import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import androidx.media.MediaBrowserServiceCompat
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.loadProfiles

class KlipperCarMediaService : MediaBrowserServiceCompat() {

    override fun onCreate() {
        super.onCreate()
        CarPrinterHelper.ensureSessionInitialized(this)
        val session = CarMediaBridge.ensureSession(this)
        sessionToken = session.sessionToken
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot {
        return BrowserRoot("klipper_root", null)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        val items = mutableListOf<MediaBrowserCompat.MediaItem>()
        val profiles = loadProfiles(this)
        val activeId = PrinterSession.currentProfileId
        val st = PrinterSession.moonraker.state.value
        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)

        profiles.forEach { profile ->
            val isActive = profile.id == activeId
            val subtitle = if (isActive) {
                "${CarPrinterHelper.localizedStateLabel(st)} • $pct%"
            } else {
                when {
                    profile.isSnapmakerCloud -> "Snapmaker Cloud ${profile.snapmakerSn}".trim()
                    profile.useRemote -> "Cloudflare"
                    else -> "LAN ${profile.host}"
                }
            }
            val desc = MediaDescriptionCompat.Builder()
                .setMediaId("profile_${profile.id}")
                .setTitle(if (isActive) "● ${profile.name}" else profile.name)
                .setSubtitle(subtitle)
                .build()
            items.add(
                MediaBrowserCompat.MediaItem(
                    desc,
                    MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
                )
            )
        }
        result.sendResult(items)
    }
}
