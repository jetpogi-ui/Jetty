package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.BundledBinary
import com.example.data.ImportedBinaryEntity
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.badgeColorsForFormat
import com.example.ui.components.formatByteSize
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepEmeraldContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.viewmodel.LibraryFilter
import com.example.viewmodel.WinBoxUiState
import java.util.Locale

@Composable
fun LibraryScreen(
    uiState: WinBoxUiState,
    importedBinaries: List<ImportedBinaryEntity>,
    onImportClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (LibraryFilter) -> Unit,
    onRunBundled: (BundledBinary) -> Unit,
    onInspectBundled: (BundledBinary) -> Unit,
    onRunImported: (ImportedBinaryEntity) -> Unit,
    onInspectImported: (ImportedBinaryEntity) -> Unit,
    onDeleteImported: (ImportedBinaryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val q = uiState.searchQuery.trim().lowercase(Locale.ROOT)
    val filteredImported = remember(importedBinaries, q, uiState.activeFilter) {
        importedBinaries.filter { item ->
            val matchQuery = q.isEmpty() ||
                item.fileName.lowercase(Locale.ROOT).contains(q) ||
                item.machineArch.lowercase(Locale.ROOT).contains(q)
            val matchFilter = when (uiState.activeFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.DOS_16 -> item.formatBadge.contains("DOS") || item.formatBadge.contains("MZ")
                LibraryFilter.WIN_32 -> item.formatBadge == "PE32" || item.formatBadge == "WIN16"
                LibraryFilter.WIN_64 -> item.formatBadge == "PE32+"
            }
            matchQuery && matchFilter
        }
    }

    val filteredBundled = remember(uiState.bundledBinaries, q, uiState.activeFilter) {
        if (uiState.activeFilter == LibraryFilter.WIN_32 || uiState.activeFilter == LibraryFilter.WIN_64) {
            emptyList()
        } else {
            uiState.bundledBinaries.filter { b ->
                q.isEmpty() ||
                    b.fileName.lowercase(Locale.ROOT).contains(q) ||
                    b.displayName.lowercase(Locale.ROOT).contains(q) ||
                    b.summary.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Workstation Banner
            item(key = "hero") {
                WinBoxHeroCard(
                    isImporting = uiState.isImporting,
                    importedCount = importedBinaries.size,
                    bundledCount = uiState.bundledBinaries.size,
                    onImportClick = onImportClick
                )
            }

            // Search + Filter Chips
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                        placeholder = {
                            Text("Search .exe, .com, architecture...")
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.testTag("clear_search_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ObsidianCard,
                            unfocusedContainerColor = ObsidianCard,
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = ObsidianBorder
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            val selected = uiState.activeFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterSelect(filter) },
                                label = {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                modifier = Modifier.testTag("filter_${filter.name.lowercase(Locale.ROOT)}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepCyanContainer,
                                    selectedLabelColor = ElectricCyan,
                                    containerColor = ObsidianCard
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ObsidianBorder,
                                    selectedBorderColor = ElectricCyan.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                }
            }

            // Imported User Binaries
            if (filteredImported.isNotEmpty()) {
                item(key = "imported_header") {
                    SectionTitleRow(
                        title = "Imported Executables",
                        subtitle = "Stored locally • Parsed with real PE/MZ header scanner",
                        icon = Icons.Outlined.Science
                    )
                }
                items(filteredImported, key = { "imp_${it.id}" }) { entity ->
                    ImportedBinaryCard(
                        entity = entity,
                        onRun = { onRunImported(entity) },
                        onInspect = { onInspectImported(entity) },
                        onDelete = { onDeleteImported(entity) }
                    )
                }
            } else if (uiState.activeFilter == LibraryFilter.WIN_32 || uiState.activeFilter == LibraryFilter.WIN_64) {
                item(key = "empty_imported_filter") {
                    EmptyImportCard(onImportClick = onImportClick)
                }
            }

            // Bundled 8086 Live Programs
            if (filteredBundled.isNotEmpty()) {
                item(key = "bundled_header") {
                    SectionTitleRow(
                        title = "Live 8086 Programs",
                        subtitle = "Real compiled x86 machine code ready to execute",
                        icon = Icons.Outlined.Memory
                    )
                }
                items(filteredBundled, key = { it.id }) { binary ->
                    BundledBinaryCard(
                        binary = binary,
                        onRun = { onRunBundled(binary) },
                        onInspect = { onInspectBundled(binary) }
                    )
                }
            }

            // Prompt to import first real .EXE if none yet
            if (importedBinaries.isEmpty() && uiState.activeFilter == LibraryFilter.ALL) {
                item(key = "import_hint_card") {
                    EmptyImportCard(onImportClick = onImportClick)
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun WinBoxHeroCard(
    isImporting: Boolean,
    importedCount: Int,
    bundledCount: Int,
    onImportClick: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_winbox_hero)
    } else null

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_winbox_hero,
                contentDescription = stringResource(R.string.cd_app_hero),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Dark directional scrim for high text contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to ObsidianBg.copy(alpha = 0.96f),
                            0.55f to ObsidianBg.copy(alpha = 0.85f),
                            1.0f to ObsidianBg.copy(alpha = 0.35f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = stringResource(R.string.hero_badge),
                        accent = LiveEmerald,
                        container = DeepEmeraldContainer.copy(alpha = 0.9f),
                        leadingDot = true
                    )
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.84f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onImportClick,
                        enabled = !isImporting,
                        modifier = Modifier.testTag("import_exe_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBg
                        )
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBg
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = stringResource(R.string.cd_import_exe),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_import_exe),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    StatusPill(
                        text = "$bundledCount DOS • $importedCount IMP",
                        accent = ElectricCyan,
                        container = ObsidianBg.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BundledBinaryCard(
    binary: BundledBinary,
    onRun: () -> Unit,
    onInspect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bundled_card_${binary.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepEmeraldContainer,
                    border = BorderStroke(1.dp, LiveEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = LiveEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = binary.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(
                            text = "LIVE 8086",
                            accent = LiveEmerald,
                            container = DeepEmeraldContainer,
                            leadingDot = true
                        )
                    }
                    Text(
                        text = binary.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Text(
                        text = binary.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = formatByteSize(binary.bytes.size.toLong()),
                    accent = Color(0xFF94A3B8),
                    container = ObsidianBg
                )
                StatusPill(
                    text = binary.era,
                    accent = Color(0xFF94A3B8),
                    container = ObsidianBg
                )
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onInspect,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("inspect_${binary.id}")
                ) {
                    Icon(Icons.Outlined.Troubleshoot, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(stringResource(R.string.action_inspect))
                }
                Button(
                    onClick = onRun,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveEmerald,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("run_${binary.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_run))
                }
            }
        }
    }
}

@Composable
private fun ImportedBinaryCard(
    entity: ImportedBinaryEntity,
    onRun: () -> Unit,
    onInspect: () -> Unit,
    onDelete: () -> Unit
) {
    val (accent, container) = badgeColorsForFormat(entity.formatBadge)
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("imported_card_${entity.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = entity.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(text = entity.formatBadge, accent = accent, container = container)
                    }
                    Text(
                        text = "${entity.machineArch} • ${entity.subsystem}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_imported_${entity.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = formatByteSize(entity.fileSizeBytes),
                    accent = Color(0xFF94A3B8),
                    container = ObsidianBg
                )
                StatusPill(
                    text = "${entity.dllCount} DLLs",
                    accent = Color(0xFF94A3B8),
                    container = ObsidianBg
                )
                Spacer(modifier = Modifier.weight(1f))
                if (entity.canRun8086) {
                    Button(
                        onClick = onRun,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveEmerald,
                            contentColor = ObsidianBg
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("run_imported_${entity.id}")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_run_8086))
                    }
                }
                OutlinedButton(
                    onClick = onInspect,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("inspect_imported_${entity.id}")
                ) {
                    Text(stringResource(R.string.action_inspect), color = ElectricCyan)
                }
            }
        }
    }
}

@Composable
private fun EmptyImportCard(onImportClick: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_binary)
    } else null

    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_empty_binary,
                contentDescription = stringResource(R.string.cd_empty_binary),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Analyze any Windows .EXE or .DLL",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Pick a real file via Android's zero-permission picker to inspect headers, entropy, DLL imports, hex bytes, and export Wine/Box64 launch scripts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("empty_import_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose File", color = ElectricCyan)
                }
            }
        }
    }
}
