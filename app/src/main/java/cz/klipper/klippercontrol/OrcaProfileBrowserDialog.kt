package cz.klipper.klippercontrol

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import cz.klipper.klippercontrol.slicer.SlicerFilamentSlot
import cz.klipper.klippercontrol.slicer.profiles.OrcaGitHubProfileRepository
import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileEntry
import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileType
import cz.klipper.klippercontrol.slicer.profiles.OrcaVendorBundle
import cz.klipper.klippercontrol.slicer.profiles.ResolvedOrcaProfile
import kotlinx.coroutines.launch
import java.util.Locale

private data class ProfileBrowserStrings(
    val title: String,
    val savedTab: String,
    val processTab: String,
    val filamentTab: String,
    val machineTab: String,
    val searchHint: String,
    val showBaseTemplates: String,
    val sharedFilamentHint: String,
    val emptyListText: String,
    val inheritanceLabel: String,
    val targetSlotLabel: String,
    val applyBedLabel: String,
    val overwriteGcodeLabel: String,
    val saveOfflineBtn: String,
    val deleteSavedBtn: String,
    val applyBtn: String,
    val savedToast: String,
    val appliedToast: String,
    val resolvingText: String
)

@Composable
private fun rememberProfileBrowserStrings(): ProfileBrowserStrings {
    val isCzech = LocalStrings.current.tabPrinter == "Tiskárna"
    return remember(isCzech) {
        if (isCzech) {
            ProfileBrowserStrings(
                title = "OrcaSlicer Profily (GitHub)",
                savedTab = "Uložené",
                processTab = "Proces (Tisk)",
                filamentTab = "Filamenty",
                machineTab = "Tiskárna",
                searchHint = "Hledat profil (např. 0.20, PETG, Voron)...",
                showBaseTemplates = "Zobrazit i základní šablony (base)",
                sharedFilamentHint = "Výrobce nemá vlastní filamenty – zobrazena knihovna OrcaFilamentLibrary",
                emptyListText = "Žádné odpovídající profily.",
                inheritanceLabel = "Dědičnost",
                targetSlotLabel = "Cílový slot / hlava",
                applyBedLabel = "Převzít rozměry podložky",
                overwriteGcodeLabel = "Přepsat Start/End G-code (pozor na PRINT_START)",
                saveOfflineBtn = "Uložit offline",
                deleteSavedBtn = "Smazat",
                applyBtn = "Použít",
                savedToast = "Profil uložen offline",
                appliedToast = "Profil použit",
                resolvingText = "Stahuji a skládám dědičnost profilu..."
            )
        } else {
            ProfileBrowserStrings(
                title = "OrcaSlicer Profiles (GitHub)",
                savedTab = "Saved",
                processTab = "Process",
                filamentTab = "Filaments",
                machineTab = "Machine",
                searchHint = "Search profile (e.g. 0.20, PETG, Voron)...",
                showBaseTemplates = "Show base templates",
                sharedFilamentHint = "Vendor shares filaments via OrcaFilamentLibrary",
                emptyListText = "No matching profiles.",
                inheritanceLabel = "Inheritance",
                targetSlotLabel = "Target slot / head",
                applyBedLabel = "Apply bed dimensions",
                overwriteGcodeLabel = "Overwrite Start/End G-code (caution: PRINT_START)",
                saveOfflineBtn = "Save offline",
                deleteSavedBtn = "Delete",
                applyBtn = "Apply",
                savedToast = "Profile saved offline",
                appliedToast = "Profile applied",
                resolvingText = "Fetching and resolving inheritance..."
            )
        }
    }
}

@Composable
fun OrcaProfileBrowserDialog(
    repository: OrcaGitHubProfileRepository,
    slots: List<SlicerFilamentSlot>,
    initialCategory: OrcaProfileType = OrcaProfileType.PROCESS,
    onApplyProcess: (ResolvedOrcaProfile) -> Unit,
    onApplyFilament: (slotIndex: Int, ResolvedOrcaProfile) -> Unit,
    onApplyMachine: (ResolvedOrcaProfile, applyBedDimensions: Boolean, applyGcodeTemplates: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val ui = rememberProfileBrowserStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var vendors by remember { mutableStateOf(OrcaGitHubProfileRepository.CURATED_VENDORS) }
    var selectedVendor by remember { mutableStateOf("Voron") }
    var useSavedView by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var searchQuery by remember { mutableStateOf("") }
    var showBaseTemplates by remember { mutableStateOf(false) }

    var currentBundle by remember { mutableStateOf<OrcaVendorBundle?>(null) }
    var filamentLibBundle by remember { mutableStateOf<OrcaVendorBundle?>(null) }
    var savedProfiles by remember { mutableStateOf<List<ResolvedOrcaProfile>>(emptyList()) }

    var isLoadingBundle by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var selectedEntry by remember { mutableStateOf<OrcaProfileEntry?>(null) }
    var resolvedProfile by remember { mutableStateOf<ResolvedOrcaProfile?>(null) }

    var targetSlotIndex by remember(slots) { mutableIntStateOf(slots.firstOrNull()?.slotIndex ?: 0) }
    var applyBedDimensions by remember { mutableStateOf(true) }
    var applyGcodeTemplates by remember { mutableStateOf(false) }

    fun reloadSaved() {
        savedProfiles = repository.listSavedProfiles()
    }

    fun loadVendorData(vendor: String, forceRefresh: Boolean) {
        scope.launch {
            isLoadingBundle = true
            errorMsg = null
            val res = repository.fetchVendorBundle(vendor, forceRefresh = forceRefresh)
            res.onSuccess { bundle ->
                currentBundle = bundle
                if (bundle.filaments.isEmpty() && vendor != OrcaGitHubProfileRepository.FILAMENT_LIBRARY_VENDOR) {
                    repository.fetchFilamentLibrary(forceRefresh = forceRefresh).onSuccess { lib ->
                        filamentLibBundle = lib
                    }
                }
            }.onFailure { err ->
                errorMsg = err.message ?: s.errorPrefix
            }
            isLoadingBundle = false
        }
    }

    LaunchedEffect(Unit) {
        reloadSaved()
        val fetchedVendors = repository.fetchVendors(forceRefresh = false)
        if (fetchedVendors.isNotEmpty()) {
            val priority = listOf("Voron", "Custom", "Anycubic", "BBL", "Snapmaker", "Prusa", "Creality", "Qidi", "Elegoo", "Sovol", "OrcaFilamentLibrary")
            val ordered = (priority.filter { it in fetchedVendors } + fetchedVendors.filter { it !in priority }).distinct()
            vendors = ordered
        }
        loadVendorData(selectedVendor, forceRefresh = false)
    }

    val usingSharedFilamentLib = !useSavedView &&
        selectedCategory == OrcaProfileType.FILAMENT &&
        (currentBundle?.filaments?.isEmpty() == true) &&
        filamentLibBundle != null

    val visibleEntries: List<OrcaProfileEntry> = remember(
        useSavedView,
        selectedCategory,
        currentBundle,
        filamentLibBundle,
        searchQuery,
        showBaseTemplates
    ) {
        if (useSavedView) {
            emptyList()
        } else {
            val rawList = when {
                usingSharedFilamentLib -> filamentLibBundle?.filaments.orEmpty()
                else -> currentBundle?.entriesFor(selectedCategory).orEmpty()
            }
            val q = searchQuery.trim().lowercase(Locale.US)
            rawList.filter { entry ->
                (showBaseTemplates || !entry.isLikelyBaseTemplate) &&
                    (q.isEmpty() || entry.name.lowercase(Locale.US).contains(q))
            }
        }
    }

    val visibleSaved: List<ResolvedOrcaProfile> = remember(
        useSavedView,
        savedProfiles,
        selectedCategory,
        searchQuery
    ) {
        if (!useSavedView) {
            emptyList()
        } else {
            val q = searchQuery.trim().lowercase(Locale.US)
            savedProfiles.filter { prof ->
                prof.type == selectedCategory &&
                    (q.isEmpty() || prof.name.lowercase(Locale.US).contains(q) || prof.vendor.lowercase(Locale.US).contains(q))
            }
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ui.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = {
                            if (useSavedView) {
                                reloadSaved()
                            } else {
                                scope.launch {
                                    repository.fetchVendors(forceRefresh = true)
                                    loadVendorData(selectedVendor, forceRefresh = true)
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.close)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Vendor chips
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = useSavedView,
                            onClick = {
                                useSavedView = true
                                reloadSaved()
                                resolvedProfile = null
                                selectedEntry = null
                            },
                            label = { Text("${ui.savedTab} (${savedProfiles.size})") }
                        )
                        vendors.forEach { vendor ->
                            FilterChip(
                                selected = !useSavedView && selectedVendor == vendor,
                                onClick = {
                                    useSavedView = false
                                    selectedVendor = vendor
                                    resolvedProfile = null
                                    selectedEntry = null
                                    loadVendorData(vendor, forceRefresh = false)
                                },
                                label = { Text(vendor) }
                            )
                        }
                    }

                    // Category chips
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            OrcaProfileType.PROCESS to ui.processTab,
                            OrcaProfileType.FILAMENT to ui.filamentTab,
                            OrcaProfileType.MACHINE to ui.machineTab
                        ).forEach { (type, label) ->
                            FilterChip(
                                selected = selectedCategory == type,
                                onClick = {
                                    selectedCategory = type
                                    resolvedProfile = null
                                    selectedEntry = null
                                    if (type == OrcaProfileType.FILAMENT &&
                                        currentBundle?.filaments?.isEmpty() == true &&
                                        filamentLibBundle == null
                                    ) {
                                        scope.launch {
                                            repository.fetchFilamentLibrary(false).onSuccess {
                                                filamentLibBundle = it
                                            }
                                        }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    // Search
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(ui.searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!useSavedView) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ui.showBaseTemplates,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = showBaseTemplates,
                                onCheckedChange = { showBaseTemplates = it }
                            )
                        }
                    }

                    if (usingSharedFilamentLib) {
                        Text(
                            text = ui.sharedFilamentHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isLoadingBundle || isResolving) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (isResolving) {
                            Text(
                                text = ui.resolvingText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // List of entries or saved profiles
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (useSavedView) {
                        if (visibleSaved.isEmpty()) {
                            item {
                                Text(
                                    text = ui.emptyListText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            items(visibleSaved, key = { "${it.type.name}_${it.vendor}_${it.name}" }) { prof ->
                                val isSelected = resolvedProfile?.name == prof.name && resolvedProfile?.vendor == prof.vendor
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { resolvedProfile = prof },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prof.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = "${prof.vendor} • ${prof.inheritanceChain.size}× inherits",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (visibleEntries.isEmpty() && !isLoadingBundle) {
                            item {
                                Text(
                                    text = ui.emptyListText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            items(visibleEntries, key = { "${it.vendor}_${it.subPath}" }) { entry ->
                                val isSelected = selectedEntry?.subPath == entry.subPath && selectedEntry?.vendor == entry.vendor
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedEntry = entry
                                            resolvedProfile = null
                                            errorMsg = null
                                            scope.launch {
                                                isResolving = true
                                                val res = repository.resolveProfile(entry.vendor, entry, forceRefresh = false)
                                                isResolving = false
                                                res.onSuccess { resolved ->
                                                    resolvedProfile = resolved
                                                }.onFailure { err ->
                                                    errorMsg = err.message ?: s.errorPrefix
                                                }
                                            }
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = "${entry.vendor} • ${entry.subPath}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Resolved profile detail & Apply bar
                resolvedProfile?.let { prof ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        tonalElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = prof.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${ui.inheritanceLabel}: ${prof.inheritanceChain.joinToString(" → ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            when (prof.type) {
                                OrcaProfileType.PROCESS -> {
                                    val p = prof.toProcessSummary()
                                    val details = buildList {
                                        p.layerHeight?.let { add("Vrstva: ${String.format(Locale.US, "%.2f", it)} mm") }
                                        p.wallLoops?.let { add("Stěny: $it") }
                                        p.sparseInfillDensity?.let { add("Výplň: ${(it * 100).toInt()}% ${p.sparseInfillPattern.orEmpty()}".trim()) }
                                        p.printSpeed?.let { add("Rychlost: ${it.toInt()} mm/s") }
                                        p.travelSpeed?.let { add("Přejezd: ${it.toInt()} mm/s") }
                                        if (p.enableSupport == true) add("Podpory: ${p.supportType ?: "normal"}")
                                    }.joinToString(" • ")
                                    Text(details, style = MaterialTheme.typography.bodySmall)
                                }

                                OrcaProfileType.FILAMENT -> {
                                    val f = prof.toFilamentSummary()
                                    val details = buildList {
                                        add(f.filamentType)
                                        f.nozzleTemp?.let { add("Tryska: ${it}°C") }
                                        f.bedTemp?.let { add("Podl.: ${it}°C") }
                                        f.flowRatio?.let { add("Flow: ${String.format(Locale.US, "%.2f", it)}") }
                                        f.maxVolumetricSpeed?.let { add("Max průtok: ${it.toInt()} mm³/s") }
                                        if (f.fanMinSpeed != null || f.fanMaxSpeed != null) {
                                            add("Fan: ${f.fanMinSpeed ?: 0}-${f.fanMaxSpeed ?: 100}%")
                                        }
                                    }.joinToString(" • ")
                                    Text(details, style = MaterialTheme.typography.bodySmall)

                                    if (slots.isNotEmpty()) {
                                        Text(
                                            text = ui.targetSlotLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            slots.forEach { slot ->
                                                FilterChip(
                                                    selected = targetSlotIndex == slot.slotIndex,
                                                    onClick = { targetSlotIndex = slot.slotIndex },
                                                    leadingIcon = {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(10.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(slot.colorHex or 0xFF000000L))
                                                        )
                                                    },
                                                    label = { Text("${slot.toolCommand} (${slot.material})", fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                    }
                                }

                                OrcaProfileType.MACHINE -> {
                                    val m = prof.toMachineSummary()
                                    Text(
                                        text = "${m.bedWidth.toInt()}×${m.bedDepth.toInt()}×${m.maxPrintHeight.toInt()} mm • Tryska ${m.nozzleDiameter} mm",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(ui.applyBedLabel, style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = applyBedDimensions, onCheckedChange = { applyBedDimensions = it })
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ui.overwriteGcodeLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(checked = applyGcodeTemplates, onCheckedChange = { applyGcodeTemplates = it })
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (useSavedView) {
                                    OutlinedButton(
                                        onClick = {
                                            repository.deleteSavedProfile(prof)
                                            reloadSaved()
                                            resolvedProfile = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(ui.deleteSavedBtn, maxLines = 1)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            repository.saveResolvedProfile(prof)
                                            reloadSaved()
                                            Toast.makeText(context, ui.savedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(ui.saveOfflineBtn, maxLines = 1)
                                    }
                                }

                                Button(
                                    onClick = {
                                        when (prof.type) {
                                            OrcaProfileType.PROCESS -> onApplyProcess(prof)
                                            OrcaProfileType.FILAMENT -> onApplyFilament(targetSlotIndex, prof)
                                            OrcaProfileType.MACHINE -> onApplyMachine(prof, applyBedDimensions, applyGcodeTemplates)
                                        }
                                        Toast.makeText(context, "${ui.appliedToast}: ${prof.name}", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(ui.applyBtn, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
