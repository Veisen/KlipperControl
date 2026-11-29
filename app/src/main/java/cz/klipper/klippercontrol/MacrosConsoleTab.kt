package cz.klipper.klippercontrol

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MacrosConsoleTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    isWide: Boolean
) {
    val s = LocalStrings.current
    var macroFilter by remember { mutableStateOf("") }
    var gcodeInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filteredMacros = remember(state.macros, macroFilter) {
        if (macroFilter.isBlank()) state.macros
        else state.macros.filter { it.contains(macroFilter.trim(), ignoreCase = true) }
    }

    LaunchedEffect(state.consoleLog.size) {
        if (state.consoleLog.isNotEmpty()) {
            listState.animateScrollToItem(state.consoleLog.lastIndex)
        }
    }

    val macrosCard: @Composable (Modifier) -> Unit = { cardModifier ->
        Card(modifier = cardModifier) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.gcodeAndMacros,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = macroFilter,
                    onValueChange = { macroFilter = it },
                    label = { Text(s.filterMacros) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredMacros.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Text(
                            s.noMacrosFound,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                                        onClick = { moonraker.sendGcode(macro) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = macro,
                                            maxLines = 1,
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
    }

    val consoleCard: @Composable (Modifier) -> Unit = { cardModifier ->
        Card(modifier = cardModifier) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        s.consoleTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { moonraker.clearConsole() }) {
                        Text(s.clearConsole)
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
                        items(state.consoleLog) { entry ->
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = gcodeInput,
                        onValueChange = { gcodeInput = it },
                        label = { Text(s.gcodeCommand) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val cmd = gcodeInput.trim()
                            if (cmd.isNotEmpty()) {
                                moonraker.sendGcode(cmd)
                                gcodeInput = ""
                            }
                        }
                    ) {
                        Text(s.send)
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            macrosCard(Modifier.weight(1f).fillMaxHeight())
            consoleCard(Modifier.weight(1.2f).fillMaxHeight())
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            consoleCard(Modifier.fillMaxWidth().weight(1.05f))
            macrosCard(Modifier.fillMaxWidth().weight(1f))
        }
    }
}