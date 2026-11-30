package cz.klipper.klippercontrol

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DesktopMacrosConsoleTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val f = rememberDesktopPrinterToolsStrings()
    var macroFilter by remember { mutableStateOf("") }
    var showHiddenMacros by remember { mutableStateOf(false) }
    var selectedMacroForParams by remember { mutableStateOf<MacroInfo?>(null) }

    var gcodeInput by remember { mutableStateOf("") }
    var hideTempStatus by remember { mutableStateOf(true) }
    val commandHistory = remember { mutableStateListOf<String>() }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    val allMacroInfos = remember(state.macroInfos, state.macros) {
        if (state.macroInfos.isNotEmpty()) state.macroInfos
        else state.macros.map { MacroInfo(name = it, isHidden = it.startsWith("_")) }
    }

    val filteredMacros = remember(allMacroInfos, macroFilter, showHiddenMacros) {
        allMacroInfos.filter { m ->
            (showHiddenMacros || !m.isHidden) &&
                (macroFilter.isBlank() || m.name.contains(macroFilter.trim(), ignoreCase = true))
        }
    }

    val visibleConsole = remember(state.consoleLog, hideTempStatus) {
        if (!hideTempStatus) state.consoleLog
        else state.consoleLog.filterNot { entry ->
            !entry.isCommand && (entry.text == "ok" || entry.text.startsWith("B:") || entry.text.startsWith("T:"))
        }
    }

    val autocompleteSuggestions = remember(gcodeInput, state.gcodeHelp, allMacroInfos) {
        val token = gcodeInput.trim().substringBefore(" ")
        if (token.isBlank()) emptyList()
        else {
            val pool = (state.gcodeHelp.keys + allMacroInfos.filter { !it.isHidden }.map { it.name })
                .distinct()
                .sorted()
            pool.filter { it.startsWith(token, ignoreCase = true) || it.contains(token, ignoreCase = true) }
                .take(8)
        }
    }

    val activeHelpHint = remember(gcodeInput, state.gcodeHelp) {
        val cmdKey = gcodeInput.trim().substringBefore(" ").uppercase()
        if (cmdKey.isBlank()) null else state.gcodeHelp[cmdKey]
    }

    fun submitGcode(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty()) return
        moonraker.sendGcode(cmd)
        commandHistory.remove(cmd)
        commandHistory.add(0, cmd)
        if (commandHistory.size > 20) commandHistory.removeAt(commandHistory.lastIndex)
        historyCursor = -1
        gcodeInput = ""
    }

    LaunchedEffect(visibleConsole.size) {
        if (visibleConsole.isNotEmpty()) {
            listState.animateScrollToItem(visibleConsole.lastIndex)
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Makra
        Card(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.gcodeAndMacros, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilterChip(
                        selected = showHiddenMacros,
                        onClick = { showHiddenMacros = !showHiddenMacros },
                        label = { Text(f.hiddenMacros, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.height(30.dp)
                    )
                }
                OutlinedTextField(
                    value = macroFilter,
                    onValueChange = { macroFilter = it },
                    label = { Text(s.filterMacros) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredMacros.isEmpty()) {
                    Text(
                        s.noMacrosFound,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredMacros.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                row.forEach { macro ->
                                    FilledTonalButton(
                                        onClick = {
                                            if (macro.params.isNotEmpty()) selectedMacroForParams = macro
                                            else moonraker.sendGcode(macro.name)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        val label = if (macro.params.isNotEmpty()) "${macro.name} (${macro.params.size})" else macro.name
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Konzole
        Card(modifier = Modifier.weight(1.2f).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.consoleTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = hideTempStatus,
                            onClick = { hideTempStatus = !hideTempStatus },
                            label = { Text(f.consoleHideTemps, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(30.dp)
                        )
                        TextButton(onClick = { moonraker.clearConsole() }) {
                            Text(s.clearConsole)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0E1116))
                        .padding(8.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(visibleConsole) { entry ->
                            Text(
                                text = entry.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = when {
                                    entry.isCommand -> Color(0xFF60A5FA)
                                    entry.text.startsWith("!!") -> Color(0xFFEF4444)
                                    else -> Color(0xFFD1D5DB)
                                }
                            )
                        }
                    }
                }

                if (autocompleteSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        autocompleteSuggestions.forEach { sugg ->
                            AssistChip(
                                onClick = { gcodeInput = "$sugg " },
                                label = { Text(sugg, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                } else if (commandHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${f.consoleHistory}:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        commandHistory.take(8).forEach { hist ->
                            AssistChip(
                                onClick = { gcodeInput = hist },
                                label = { Text(hist, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }

                activeHelpHint?.takeIf { it.isNotBlank() }?.let { hint ->
                    Text(
                        hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = gcodeInput,
                        onValueChange = {
                            gcodeInput = it
                            historyCursor = -1
                        },
                        label = { Text(s.gcodeCommand) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key) {
                                Key.Enter, Key.NumPadEnter -> {
                                    submitGcode(gcodeInput)
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (commandHistory.isNotEmpty()) {
                                        val next = (historyCursor + 1).coerceAtMost(commandHistory.lastIndex)
                                        historyCursor = next
                                        gcodeInput = commandHistory[next]
                                        true
                                    } else false
                                }
                                Key.DirectionDown -> {
                                    if (historyCursor > 0) {
                                        historyCursor--
                                        gcodeInput = commandHistory[historyCursor]
                                        true
                                    } else if (historyCursor == 0) {
                                        historyCursor = -1
                                        gcodeInput = ""
                                        true
                                    } else false
                                }
                                else -> false
                            }
                        }
                    )
                    Button(onClick = { submitGcode(gcodeInput) }) {
                        Text(s.send)
                    }
                }
            }
        }
    }

    selectedMacroForParams?.let { macro ->
        DesktopMacroParamsDialog(
            macro = macro,
            onDismiss = { selectedMacroForParams = null },
            onExecute = { cmd ->
                submitGcode(cmd)
                selectedMacroForParams = null
            }
        )
    }
}
