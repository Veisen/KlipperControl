package cz.klipper.klippercontrol.wear.tile

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.Layout
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.ProgressIndicatorColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.EdgeContentLayout
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import androidx.wear.tiles.tooling.preview.Preview
import androidx.wear.tiles.tooling.preview.TilePreviewData
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.common.util.concurrent.ListenableFuture
import cz.klipper.klippercontrol.wear.MainActivity
import cz.klipper.klippercontrol.wear.data.WearJsonParser
import cz.klipper.klippercontrol.wear.data.WearPrinterSnapshot
import cz.klipper.klippercontrol.wear.data.WearRepository
import cz.klipper.klippercontrol.wear.data.WearToolhead
import cz.klipper.klippercontrol.wear.data.WearTransportMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import java.util.Locale

private const val RESOURCES_VERSION = "1"
private const val ACTION_PAUSE = "pause"
private const val ACTION_RESUME = "resume"
private const val ACTION_REFRESH = "refresh"

class KlipperTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> =
        serviceScope.future {
            val clickedId = requestParams.currentState.lastClickableId
            val forceRefresh = when (clickedId) {
                ACTION_PAUSE -> {
                    WearRepository.init(this@KlipperTileService)
                    WearRepository.sendCommand(this@KlipperTileService, "pause")
                    delay(450)
                    true
                }
                ACTION_RESUME -> {
                    WearRepository.init(this@KlipperTileService)
                    WearRepository.sendCommand(this@KlipperTileService, "resume")
                    delay(450)
                    true
                }
                ACTION_REFRESH -> true
                else -> false
            }

            val snap = WearRepository.fetchSnapshotForTile(
                context = this@KlipperTileService,
                forceNetwork = forceRefresh,
            )

            buildKlipperTile(
                context = this@KlipperTileService,
                deviceParameters = requestParams.deviceConfiguration,
                snap = snap,
            )
        }

    override fun onTileResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> =
        serviceScope.future {
            Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}

private fun buildKlipperTile(
    context: Context,
    deviceParameters: DeviceParameters,
    snap: WearPrinterSnapshot,
): Tile {
    val root = buildTileLayout(context, deviceParameters, snap)
    return Tile.Builder()
        .setResourcesVersion(RESOURCES_VERSION)
        .setFreshnessIntervalMillis(60_000L)
        .setTileTimeline(
            Timeline.fromLayoutElement(root),
        )
        .build()
}

private fun buildTileLayout(
    context: Context,
    deviceParameters: DeviceParameters,
    snap: WearPrinterSnapshot,
): LayoutElement {
    val openAppAction = ActionBuilders.LaunchAction.Builder()
        .setAndroidActivity(
            ActionBuilders.AndroidActivity.Builder()
                .setPackageName(context.packageName)
                .setClassName(MainActivity::class.java.name)
                .build(),
        )
        .build()

    val openAppClickable = Clickable.Builder()
        .setId("open_app")
        .setOnClick(openAppAction)
        .build()

    val refreshClickable = Clickable.Builder()
        .setId(ACTION_REFRESH)
        .setOnClick(ActionBuilders.LoadAction.Builder().build())
        .build()

    val accentArgb = when {
        !snap.connected -> 0xFF94A3B8.toInt()
        snap.printState == "printing" -> 0xFF60A5FA.toInt()
        snap.printState == "paused" -> 0xFFFBBF24.toInt()
        snap.printState == "complete" -> 0xFF34D399.toInt()
        snap.printState == "error" -> 0xFFF87171.toInt()
        else -> 0xFFCBD5E1.toInt()
    }

    val isPrintingOrPaused = snap.connected && (snap.printState == "printing" || snap.printState == "paused")
    val showPercent = snap.connected && (isPrintingOrPaused || snap.printState == "complete")
    val pct = snap.progressPercent()
    val progressRatio = if (snap.connected) snap.progress.coerceIn(0f, 1f) else 0f

    val progressIndicator = CircularProgressIndicator.Builder()
        .setStartAngle(-150f)
        .setEndAngle(150f)
        .setProgress(progressRatio)
        .setCircularProgressIndicatorColors(
            ProgressIndicatorColors(
                argb(accentArgb),
                argb(0xFF1E293B.toInt()),
            ),
        )
        .build()

    val headerText = Text.Builder(context, "${snap.profileName} • ${snap.transportLabel()}")
        .setTypography(Typography.TYPOGRAPHY_CAPTION1)
        .setColor(argb(0xFF94A3B8.toInt()))
        .setMaxLines(1)
        .build()

    val heroText = Text.Builder(
        context,
        when {
            !snap.connected -> "OFF"
            showPercent -> "$pct%"
            else -> snap.stateLabel()
        },
    )
        .setTypography(if (!snap.connected || showPercent) Typography.TYPOGRAPHY_DISPLAY2 else Typography.TYPOGRAPHY_TITLE2)
        .setColor(argb(accentArgb))
        .setMaxLines(1)
        .build()

    val subLine = when {
        !snap.connected -> snap.statusText.ifBlank { "Odpojeno" }
        isPrintingOrPaused -> snap.shortFilename()
        else -> snap.stateLabel()
    }
    val subText = Text.Builder(context, subLine)
        .setTypography(Typography.TYPOGRAPHY_CAPTION1)
        .setColor(argb(0xFFF1F5F9.toInt()))
        .setMaxLines(1)
        .build()

    val centerColumnBuilder = Column.Builder()
        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        .setModifiers(
            Modifiers.Builder()
                .setClickable(openAppClickable)
                .build(),
        )
        .addContent(heroText)
        .addContent(subText)

    val remSec = snap.remainingSeconds()
    if (remSec != null) {
        val etaStr = buildString {
            append("~${WearJsonParser.formatDurationShort(remSec)}")
            if (snap.totalLayers > 0) {
                append(" • ${snap.currentLayer}/${snap.totalLayers}")
            }
        }
        centerColumnBuilder.addContent(
            Text.Builder(context, etaStr)
                .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                .setColor(argb(0xFFCBD5E1.toInt()))
                .setMaxLines(1)
                .build(),
        )
    }

    val tool = snap.activeTool()
    if (snap.connected && tool != null) {
        val tempsStr = String.format(
            Locale.US,
            "T %.0f/%.0f° B %.0f/%.0f°",
            tool.temp,
            tool.target,
            snap.bedTemp,
            snap.bedTarget,
        )
        centerColumnBuilder.addContent(
            Text.Builder(context, tempsStr)
                .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                .setColor(argb(0xFF93C5FD.toInt()))
                .setMaxLines(1)
                .build(),
        )
    }

    val secondaryColors = ChipColors(
        argb(0xFF1E293B.toInt()),
        argb(0xFFE2E8F0.toInt()),
    )
    val primaryColors = ChipColors(
        argb(0xFF2563EB.toInt()),
        argb(0xFFFFFFFF.toInt()),
    )

    val actionsRow = Row.Builder()
        .setWidth(wrap())
        .setHeight(wrap())
        .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)

    if (isPrintingOrPaused) {
        val toggleId = if (snap.printState == "printing") ACTION_PAUSE else ACTION_RESUME
        val toggleLabel = if (snap.printState == "printing") "Pauza" else "Pokrač."
        val toggleClickable = Clickable.Builder()
            .setId(toggleId)
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()
        actionsRow
            .addContent(
                CompactChip.Builder(context, toggleLabel, toggleClickable, deviceParameters)
                    .setChipColors(primaryColors)
                    .build(),
            )
            .addContent(Spacer.Builder().setWidth(dp(6f)).build())
            .addContent(
                CompactChip.Builder(context, "Obnovit", refreshClickable, deviceParameters)
                    .setChipColors(secondaryColors)
                    .build(),
            )
    } else {
        actionsRow
            .addContent(
                CompactChip.Builder(context, "Obnovit", refreshClickable, deviceParameters)
                    .setChipColors(secondaryColors)
                    .build(),
            )
            .addContent(Spacer.Builder().setWidth(dp(6f)).build())
            .addContent(
                CompactChip.Builder(context, "Otevřít", openAppClickable, deviceParameters)
                    .setChipColors(primaryColors)
                    .build(),
            )
    }

    return EdgeContentLayout.Builder(deviceParameters)
        .setResponsiveContentInsetEnabled(true)
        .setEdgeContent(progressIndicator)
        .setPrimaryLabelTextContent(headerText)
        .setContent(centerColumnBuilder.build())
        .setSecondaryLabelTextContent(actionsRow.build())
        .build()
}

private fun sampleTileSnapshot(): WearPrinterSnapshot = WearPrinterSnapshot(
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

@Preview(device = WearDevices.LARGE_ROUND, name = "Tile Large Round")
fun klipperTileLargePreview(context: Context): TilePreviewData = TilePreviewData(
    onTileRequest = { request ->
        buildKlipperTile(
            context = context,
            deviceParameters = request.deviceConfiguration,
            snap = sampleTileSnapshot(),
        )
    },
)

@Preview(device = WearDevices.SMALL_ROUND, name = "Tile Small Round")
fun klipperTileSmallPreview(context: Context): TilePreviewData = TilePreviewData(
    onTileRequest = { request ->
        buildKlipperTile(
            context = context,
            deviceParameters = request.deviceConfiguration,
            snap = sampleTileSnapshot(),
        )
    },
)
