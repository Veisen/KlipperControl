package org.orcaport.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.klipper.klippercontrol.slicer.LocalSlicerStrings
import org.orcaport.mobile.AppState
import org.orcaport.mobile.MainTab

/** The frame colours resolved from the active skin (FramePalette). */
object FrameColors {
    val topbar: Color @Composable get() = LocalFrameColors.current.topbar
    val tabbar: Color @Composable get() = LocalFrameColors.current.tabbar
    val tabSelected: Color @Composable get() = LocalFrameColors.current.tabSelected
    val onSelected: Color @Composable get() = LocalFrameColors.current.onSelected
    val text: Color @Composable get() = LocalFrameColors.current.text
    val textDim: Color @Composable get() = LocalFrameColors.current.textDim
    val sliceNormal: Color @Composable get() = LocalFrameColors.current.sliceNormal
    val slicePressed: Color @Composable get() = LocalFrameColors.current.slicePressed
    val sliceDisabled: Color @Composable get() = LocalFrameColors.current.sliceDisabled
    val isDark: Boolean @Composable get() = LocalFrameColors.current.isDark
}

/** BBLTopbar: File menu, the dropdown menu, save / undo / redo, calibration, and the project title. */
@Composable
fun TitleBar(app: AppState, compact: Boolean, onFile: () -> Unit, onMenu: () -> Unit) {
    val p = app.project
    val statusBarMod = if (cz.klipper.klippercontrol.slicer.OrcaKlipperBridge.embeddedMode) Modifier else Modifier.statusBarsPadding()
    Row(Modifier.fillMaxWidth().background(FrameColors.topbar).then(statusBarMod).height(40.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TopbarTool("topbar_file", if (compact) null else tr("File"), onClick = onFile)
        TopbarTool("topbar_dropdown", null, onClick = onMenu)
        Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(20.dp).background(FrameColors.textDim.copy(alpha = 0.45f)))
        TopbarTool("topbar_save", null) { app.saveProject() }
        TopbarTool(if (p.optBoolean("can_undo")) "topbar_undo" else "topbar_undo_inactive", null, enabled = p.optBoolean("can_undo")) { app.projectCall("project.undo") }
        TopbarTool(if (p.optBoolean("can_redo")) "topbar_redo" else "topbar_redo_inactive", null, enabled = p.optBoolean("can_redo")) { app.projectCall("project.redo") }
        Box {
            var calibMenu by remember { mutableStateOf(false) }
            TopbarTool("calib_sf", if (compact) null else tr("Calibration")) { calibMenu = true }
            CalibrationMenu(app, calibMenu) { calibMenu = false }
        }
        Box(Modifier.weight(1f), Alignment.Center) {
            val name = p.optString("project").ifEmpty { tr("Untitled") } + if (p.optBoolean("dirty")) "*" else ""
            Text(name, color = FrameColors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TopbarTool(icon: String, label: String?, enabled: Boolean = true, onClick: () -> Unit) {
    val iconTint = if (!FrameColors.isDark) FrameColors.text else null
    Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(4.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        OrcaIcon(icon, 22.dp, darkVariant = false, alpha = if (enabled) 1f else 0.45f, tint = iconTint)
        if (label != null) Text(label, Modifier.padding(start = 6.dp), color = FrameColors.text, fontSize = 13.sp)
    }
}

private val TAB_ICONS = mapOf(MainTab.Home to "tab_home_active", MainTab.Prepare to "tab_3d_active", MainTab.Preview to "tab_preview_active",
    MainTab.Device to "tab_monitor_active", MainTab.Project to "tab_auxiliary_active", MainTab.Calibration to "tab_calibration_active")

/**
 * MainFrame's tab bar: Home (icon only), Prepare, Preview, Device, Project, then the slice and print / export buttons.
 * On a phone held upright the buttons don't fit next to the tabs: they get a row of their own under the tabs.
 */
@Composable
fun TabBar(app: AppState, compact: Boolean, onSlice: (all: Boolean) -> Unit, onExport: (String) -> Unit) {
    val s = LocalSlicerStrings.current
    @Composable
    fun RowScope.Buttons(narrow: Boolean) {
        val bm = if (narrow) Modifier.weight(1f) else Modifier
        SplitButton(tr(if (app.sliceAll) "Slice all" else "Slice plate"), enabled = !app.slicing && app.hasObjects, modifier = bm, fill = narrow,
            menu = listOf(tr("Slice all") to { app.sliceAll = true; onSlice(true) }, tr("Slice plate") to { app.sliceAll = false; onSlice(false) })) { onSlice(app.sliceAll) }
        Spacer(Modifier.width(10.dp))
        // MainFrame::available_print_actions (device.state): Print (send to the print host), the sliced file, the G-code
        val actions = app.device.optJSONArray("actions")
        val baseMenu = if (actions != null && actions.length() > 0) List(actions.length()) { i ->
            val a = actions.getJSONObject(i)
            Tr.translateEngineText(a.optString("label")) to when (a.optString("key")) { "send_gcode" -> "send"; "export_sliced_file" -> "plate_3mf"; else -> "gcode" }
        } else listOf(tr("Export G-code file") to "gcode")
        val klipperMenu = if (cz.klipper.klippercontrol.slicer.OrcaKlipperBridge.sendGcodeToKlipper != null) {
            val pName = cz.klipper.klippercontrol.slicer.OrcaKlipperBridge.activePrinterName.ifBlank { "Klipper" }
            listOf(
                s.printOnTargetFmt.replace("%s", pName) to "klipper_print",
                s.uploadToTargetFmt.replace("%s", pName) to "klipper_upload"
            )
        } else emptyList()
        val menu = klipperMenu + baseMenu
        val current = menu.firstOrNull { it.second == app.exportAction || it.first == app.exportAction } ?: menu.first()
        SplitButton(current.first, enabled = app.canExport, modifier = bm, fill = narrow,
            menu = menu.map { (label, what) -> label to { app.exportAction = what; onExport(what) } }) { onExport(current.second) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(FrameColors.tabbar)) {
        val narrow = compact && maxWidth < 600.dp
        if (narrow) Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(48.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Tabs(app, compact)
            }
            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Buttons(narrow = true)
            }
        } else Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            // the tabs scroll when the plugins' pages make them too wide: the slice and print buttons always keep their room
            Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Tabs(app, compact)
            }
            Spacer(Modifier.width(10.dp))
            Buttons(narrow = false)
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun Tabs(app: AppState, compact: Boolean) {
    for (tab in listOf(MainTab.Home, MainTab.Prepare, MainTab.Preview, MainTab.Device, MainTab.Project)) {
        val sel = app.tab == tab
        val contentColor = if (sel) FrameColors.onSelected else FrameColors.text
        val iconTint = if (!FrameColors.isDark || sel) contentColor else null
        Row(Modifier.fillMaxHeight().background(if (sel) FrameColors.tabSelected else Color.Transparent)
            .clickable { app.tab = tab }.padding(horizontal = if (tab == MainTab.Home || compact) 14.dp else 28.dp),
            verticalAlignment = Alignment.CenterVertically) {
            OrcaIcon(TAB_ICONS[tab]!!, 22.dp, darkVariant = false, tint = iconTint)
            if (tab != MainTab.Home && !compact)
                Text(tr(tab.label), Modifier.padding(start = 10.dp), color = contentColor, fontSize = 14.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
        }
    }
    PluginPageTabs(app, compact)
}

/** SideButton + its dropdown half (MainFrame m_slice_btn / m_slice_option_btn). */
@Composable
fun SplitButton(label: String, enabled: Boolean, menu: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier, fill: Boolean = false, onClick: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val bg = if (enabled) FrameColors.sliceNormal else FrameColors.sliceDisabled
    val fg = if (enabled) FrameColors.onSelected else FrameColors.textDim
    Box(modifier) {
        Row((if (fill) Modifier.fillMaxWidth() else Modifier).height(32.dp).clip(RoundedCornerShape(16.dp)).background(bg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().clickable { open = true }.padding(horizontal = 8.dp), Alignment.Center) {
                OrcaIcon("sidebutton_dropdown", 14.dp, darkVariant = false, tint = fg)
            }
            Box(Modifier.fillMaxHeight().width(1.dp).background(fg.copy(alpha = 0.35f)))
            Box(Modifier.weight(1f, fill = fill).fillMaxHeight().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp), Alignment.Center) {
                Text(label, color = fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        DropdownMenu(open, { open = false }) {
            for ((l, f) in menu) DropdownMenuItem(text = { Text(l) }, onClick = { open = false; f() })
        }
    }
}
