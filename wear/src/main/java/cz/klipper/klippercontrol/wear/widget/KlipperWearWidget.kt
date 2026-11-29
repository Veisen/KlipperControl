package cz.klipper.klippercontrol.wear.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.remote.creation.compose.action.RemoteAction
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.tooling.preview.RectangularAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import androidx.wear.compose.remote.material3.RemoteButtonDefaults
import androidx.wear.compose.remote.material3.RemoteCompactButton
import androidx.wear.compose.remote.material3.RemoteText
import cz.klipper.klippercontrol.wear.MainActivity
import cz.klipper.klippercontrol.wear.data.WearJsonParser
import cz.klipper.klippercontrol.wear.data.WearPrinterSnapshot
import cz.klipper.klippercontrol.wear.data.WearRepository
import cz.klipper.klippercontrol.wear.data.WearToolhead
import cz.klipper.klippercontrol.wear.data.WearTransportMode
import java.util.Locale

@AssociateWithGlanceWearWidget(KlipperWearWidget::class)
class KlipperWearWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = KlipperWearWidget()
}

class KlipperWearWidget(
    private val previewSnapshot: WearPrinterSnapshot? = null,
) : GlanceWearWidget() {

    override suspend fun provideWidgetData(
        context: Context,
        params: WearWidgetParams,
    ): WearWidgetData {
        val snap = previewSnapshot ?: WearRepository.readSnapshotForWidget(context)
        val isLarge = params.containerType == ContainerInfo.CONTAINER_TYPE_LARGE

        return WearWidgetDocument(
            background = WearWidgetBrush.color(Color(0xFF0F131A).rc),
        ) {
            KlipperWearWidgetContent(
                snap = snap,
                isLarge = isLarge,
            )
        }
    }
}

@RemoteComposable
@Composable
fun KlipperWearWidgetContent(
    snap: WearPrinterSnapshot,
    isLarge: Boolean,
) {
    val openAppAction = rememberPendingIntentAction { ctx ->
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        PendingIntent.getActivity(
            ctx,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    val refreshAction = rememberPendingIntentAction { ctx ->
        val intent = Intent(ctx, WearWidgetUpdateReceiver::class.java).apply {
            action = ACTION_REFRESH_WEAR_WIDGET
        }
        PendingIntent.getBroadcast(
            ctx,
            201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    val pct = snap.progressPercent()
    val tool = snap.activeTool()
    val compactTemps = if (snap.connected && tool != null) {
        String.format(Locale.US, "T %.0f°  B %.0f°", tool.temp, snap.bedTemp)
    } else {
        snap.statusText.ifBlank { "Odpojeno" }
    }
    val tempsText = if (snap.connected && tool != null) {
        String.format(
            Locale.US,
            "T %.0f°/%.0f°  B %.0f°/%.0f°",
            tool.temp,
            tool.target,
            snap.bedTemp,
            snap.bedTarget
        )
    } else {
        snap.statusText.ifBlank { "Odpojeno" }
    }

    val accentColor = when {
        !snap.connected -> Color(0xFF94A3B8)
        snap.printState == "printing" -> Color(0xFF60A5FA)
        snap.printState == "paused" -> Color(0xFFFBBF24)
        snap.printState == "complete" -> Color(0xFF34D399)
        snap.printState == "error" -> Color(0xFFF87171)
        else -> Color(0xFFCBD5E1)
    }

    if (!isLarge) {
        val showPercent = snap.connected && (
            snap.printState == "printing" ||
                snap.printState == "paused" ||
                snap.printState == "complete"
            )
        SmallKlipperWidgetLayout(
            headerText = if (showPercent) "${snap.profileName} • ${snap.stateLabel()}" else snap.profileName,
            heroText = when {
                !snap.connected -> "OFF"
                showPercent -> "$pct%"
                else -> snap.stateLabel()
            },
            secondaryText = compactTemps,
            accentColor = accentColor,
            onOpenClick = openAppAction,
        )
    } else {
        val remSec = snap.remainingSeconds()
        val subtitle = when {
            !snap.connected -> snap.statusText.ifBlank { "Zkontroluj spojení" }
            snap.printState == "printing" || snap.printState == "paused" -> buildString {
                if (remSec != null) {
                    append("~${WearJsonParser.formatDurationShort(remSec)} • ")
                }
                append(snap.shortFilename())
            }
            else -> "${snap.stateLabel()} • ${snap.transportLabel()}"
        }

        LargeKlipperWidgetLayout(
            headerText = "${snap.profileName} • ${snap.transportLabel()}",
            pctText = if (snap.connected) "$pct%" else "OFF",
            stateText = snap.stateLabel(),
            subtitleText = subtitle,
            tempsText = tempsText,
            accentColor = accentColor,
            onOpenClick = openAppAction,
            onRefreshClick = refreshAction,
        )
    }
}

@RemoteComposable
@Composable
private fun SmallKlipperWidgetLayout(
    headerText: String,
    heroText: String,
    secondaryText: String,
    accentColor: Color,
    onOpenClick: RemoteAction,
) {
    RemoteBox(
        modifier = RemoteModifier
            .fillMaxSize()
            .background(Color(0xFF0F131A).rc)
            .clickable(onOpenClick),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteColumn(
            modifier = RemoteModifier.fillMaxSize(),
            verticalArrangement = RemoteArrangement.Center,
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            RemoteText(
                text = headerText.rs,
                color = Color(0xFF94A3B8).rc,
                fontSize = 11.rsp,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
            )
            RemoteRow(
                modifier = RemoteModifier.padding(top = 2.rdp),
                horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                RemoteText(
                    text = heroText.rs,
                    color = accentColor.rc,
                    fontSize = 18.rsp,
                    fontWeight = RemoteFontWeight.Bold,
                    maxLines = 1,
                )
                RemoteText(
                    text = secondaryText.rs,
                    color = Color(0xFFE2E8F0).rc,
                    fontSize = 11.rsp,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                )
            }
        }
    }
}

@RemoteComposable
@Composable
private fun LargeKlipperWidgetLayout(
    headerText: String,
    pctText: String,
    stateText: String,
    subtitleText: String,
    tempsText: String,
    accentColor: Color,
    onOpenClick: RemoteAction,
    onRefreshClick: RemoteAction,
) {
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxSize()
            .background(Color(0xFF0F131A).rc)
            .clickable(onOpenClick),
        verticalArrangement = RemoteArrangement.Center,
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteText(
            text = headerText.rs,
            color = Color(0xFF94A3B8).rc,
            fontSize = 10.rsp,
            maxLines = 1,
            overflow = RemoteTextOverflow.Ellipsis,
        )
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth(),
            horizontalArrangement = RemoteArrangement.Center,
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteText(
                text = pctText.rs,
                color = accentColor.rc,
                fontSize = 20.rsp,
                fontWeight = RemoteFontWeight.Bold,
                maxLines = 1,
            )
            RemoteText(
                text = " • $stateText".rs,
                color = Color(0xFFF8FAFC).rc,
                fontSize = 12.rsp,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
            )
        }
        RemoteText(
            text = subtitleText.rs,
            color = Color(0xFFCBD5E1).rc,
            fontSize = 11.rsp,
            maxLines = 1,
            overflow = RemoteTextOverflow.Ellipsis,
        )
        RemoteText(
            text = tempsText.rs,
            color = Color(0xFF60A5FA).rc,
            fontSize = 10.rsp,
            maxLines = 1,
            overflow = RemoteTextOverflow.Ellipsis,
        )
        RemoteRow(
            horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteCompactButton(
                onClick = onRefreshClick,
                colors = RemoteButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B).rc,
                    contentColor = Color(0xFFE2E8F0).rc,
                ),
            ) {
                RemoteText(text = "Obnovit".rs, fontSize = 11.rsp, maxLines = 1)
            }
            RemoteCompactButton(
                onClick = onOpenClick,
                colors = RemoteButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2563EB).rc,
                    contentColor = Color.White.rc,
                ),
            ) {
                RemoteText(text = "Otevřít".rs, fontSize = 11.rsp, maxLines = 1)
            }
        }
    }
}

const val ACTION_REFRESH_WEAR_WIDGET = "cz.klipper.klippercontrol.wear.ACTION_REFRESH_WEAR_WIDGET"

private fun sampleWidgetSnapshot(): WearPrinterSnapshot = WearPrinterSnapshot(
    profileId = "1",
    profileName = "Snapmaker U1",
    connected = true,
    printState = "printing",
    filename = "benchy_v2.gcode",
    progress = 0.64f,
    printDurationSec = 1800.0,
    estimatedTimeSec = 2800.0,
    currentLayer = 42,
    totalLayers = 120,
    bedTemp = 60.0,
    bedTarget = 60.0,
    tools = listOf(WearToolhead("extruder", "T0", 215.0, 215.0, true)),
    transportMode = WearTransportMode.DIRECT_LAN,
)

@Preview(
    name = "Squircle",
    device = "spec:width=1000dp,height=1000dp,dpi=320",
)
@Composable
fun KlipperWidgetSquirclePreview(
    @PreviewParameter(SquircleAllWidgetPreviewParams::class)
    params: WearWidgetParams,
) {
    WearWidgetPreview(KlipperWearWidget(sampleWidgetSnapshot()), params)
}

@Preview(
    name = "Round",
    device = "spec:width=1000dp,height=1000dp,dpi=320",
)
@Composable
fun KlipperWidgetRoundPreview(
    @PreviewParameter(RoundAllWidgetPreviewParams::class)
    params: WearWidgetParams,
) {
    WearWidgetPreview(KlipperWearWidget(sampleWidgetSnapshot()), params)
}

@Preview(
    name = "Widget Preview Asset",
    device = "spec:width=1000dp,height=1000dp,dpi=320",
)
@Composable
fun KlipperWidgetCatalogPreview(
    @PreviewParameter(RectangularAllWidgetPreviewParams::class)
    params: WearWidgetParams,
) {
    WearWidgetPreview(KlipperWearWidget(sampleWidgetSnapshot()), params)
}
