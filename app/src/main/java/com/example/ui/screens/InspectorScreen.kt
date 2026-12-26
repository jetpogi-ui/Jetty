package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ImportedDll
import com.example.core.PeAnalysisReport
import com.example.core.PeSection
import com.example.core.RuntimeTier
import com.example.ui.components.EntropyMeterBar
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.badgeColorsForFormat
import com.example.ui.components.formatByteSize
import com.example.ui.theme.DeepAmberContainer
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepEmeraldContainer
import com.example.ui.theme.DeepErrorContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.VioletClr
import com.example.ui.theme.WineAmber
import com.example.viewmodel.WinBoxUiState
import java.util.Locale

private enum class InspectorTab(val label: String) {
    OVERVIEW("Overview"),
    SECTIONS("Sections"),
    IMPORTS("Imports"),
    HEX("Hex Dump")
}

@Composable
fun InspectorScreen(
    uiState: WinBoxUiState,
    onImportClick: () -> Unit,
    onRunInspected8086: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = uiState.inspectedReport
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(InspectorTab.OVERVIEW) }
    val (badgeAccent, badgeContainer) = badgeColorsForFormat(report.format.badge)
    val isLive8086 = report.compatibility.runtimeTier == RuntimeTier.BUILTIN_8086 && report.canRunIn8086

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Binary Summary Header
            item(key = "header") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, badgeAccent.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.fileName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${report.format.label} • ${formatByteSize(report.fileSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = report.format.badge,
                                accent = badgeAccent,
                                container = badgeContainer
                            )
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isLive8086) {
                                Button(
                                    onClick = onRunInspected8086,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LiveEmerald,
                                        contentColor = ObsidianBg
                                    ),
                                    modifier = Modifier.testTag("inspector_run_8086")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(stringResource(R.string.action_run_8086))
                                }
                            }
                            OutlinedButton(
                                onClick = onImportClick,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.testTag("inspector_import_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Open Other")
                            }
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "WinBox Launch Script", report.compatibility.launchScript)
                                    onFeedback("Launch script copied to clipboard")
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("inspector_copy_script")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(stringResource(R.string.action_copy_script), color = ElectricCyan)
                            }
                            OutlinedButton(
                                onClick = { shareReport(context, report) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.testTag("inspector_share_report")
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = stringResource(R.string.cd_share_config),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }

            // Honest Runtime Status Banner
            item(key = "runtime_banner") {
                val bannerAccent = if (isLive8086) LiveEmerald else WineAmber
                val bannerBg = if (isLive8086) DeepEmeraldContainer else DeepAmberContainer
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bannerBg,
                    border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = if (isLive8086) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                            contentDescription = null,
                            tint = bannerAccent,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isLive8086) "Built-in 8086 Engine (Live Execution)" else stringResource(R.string.honesty_banner_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = bannerAccent
                            )
                            Text(
                                text = if (isLive8086) stringResource(R.string.dos_banner_body) else stringResource(R.string.honesty_banner_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Sub-Navigation Filter Chips
            item(key = "tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InspectorTab.entries.forEach { tab ->
                        val label = when (tab) {
                            InspectorTab.SECTIONS -> "Sections (${report.sections.size})"
                            InspectorTab.IMPORTS -> "Imports (${report.importedDlls.size})"
                            else -> tab.label
                        }
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(label) },
                            modifier = Modifier.testTag("inspector_tab_${tab.name.lowercase(Locale.ROOT)}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepCyanContainer,
                                selectedLabelColor = ElectricCyan,
                                containerColor = ObsidianCard
                            )
                        )
                    }
                }
            }

            // Active Tab Content
            when (activeTab) {
                InspectorTab.OVERVIEW -> {
                    item(key = "headers_card") { OverviewHeadersCard(report) }
                    item(key = "security_card") { SecurityFlagsCard(report) }
                    item(key = "compat_card") { CompatibilityNotesCard(report) }
                    item(key = "script_card") { LaunchScriptCard(report.compatibility.launchScript) }
                }
                InspectorTab.SECTIONS -> {
                    if (report.sections.isEmpty()) {
                        item(key = "no_sections") {
                            EmptySubCard("No COFF/PE section table present in this binary format.")
                        }
                    } else {
                        items(report.sections, key = { "${it.name}_${it.virtualAddress}" }) { section ->
                            SectionCard(section)
                        }
                    }
                }
                InspectorTab.IMPORTS -> {
                    if (report.importedDlls.isEmpty()) {
                        item(key = "no_imports") {
                            EmptySubCard("No PE Import Directory DLLs found (typical for 16-bit DOS .COM/.MZ or statically linked binaries).")
                        }
                    } else {
                        items(report.importedDlls, key = { it.name }) { dll ->
                            ImportedDllCard(dll)
                        }
                    }
                }
                InspectorTab.HEX -> {
                    item(key = "hex_dump") {
                        HexDumpCard(uiState.inspectedHexLines, report.fileName)
                    }
                }
            }

            item(key = "spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun OverviewHeadersCard(report: PeAnalysisReport) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitleRow(
                title = "Binary Header Telemetry",
                subtitle = "Parsed directly from raw bytes",
                icon = Icons.Outlined.Layers
            )
            HeaderRow("Architecture", report.machineArch)
            HeaderRow("Subsystem", report.subsystem)
            HeaderRow("Target Windows", report.minOsVersion)
            HeaderRow("Entry Point", report.entryPointHex, mono = true)
            HeaderRow("Image Base", report.imageBaseHex, mono = true)
            HeaderRow("Compiled", report.compileTimestamp)
            EntropyMeterBar(entropy = report.overallEntropy)
            if (report.isPackedWarning) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DeepErrorContainer,
                    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(16.dp))
                        Text(
                            "High entropy detected — binary may be UPX-packed or compressed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ErrorCoral
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityFlagsCard(report: PeAnalysisReport) {
    val s = report.security
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitleRow(
                title = "Security & Runtime Flags",
                icon = Icons.Outlined.Shield
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlagChip("ASLR", s.hasAslr)
                FlagChip("DEP / NX", s.hasDepNx)
                FlagChip("High-Entropy VA", s.hasHighEntropyVa)
                FlagChip("CFG", s.hasCfg)
                FlagChip("Authenticode", s.hasAuthenticode)
                if (s.isDotNet) {
                    StatusPill("CLR / .NET", VioletClr, DeepVioletContainer, leadingDot = true)
                }
            }
        }
    }
}

@Composable
private fun FlagChip(name: String, enabled: Boolean) {
    StatusPill(
        text = "$name: ${if (enabled) "ON" else "OFF"}",
        accent = if (enabled) LiveEmerald else Color(0xFF64748B),
        container = if (enabled) DeepEmeraldContainer else ObsidianBg
    )
}

@Composable
private fun CompatibilityNotesCard(report: PeAnalysisReport) {
    val c = report.compatibility
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitleRow(title = "Recommended Container Profile")
            HeaderRow("Windows Mode", c.windowsTarget)
            HeaderRow("CPU Engine", c.cpuTranslator)
            HeaderRow("Graphics", c.graphicsWrapper)
            HeaderRow("Audio", c.audioBackend)
            Spacer(modifier = Modifier.height(2.dp))
            c.notes.forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LaunchScriptCard(script: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitleRow(
                title = "Generated Wine / Box64 Script",
                subtitle = "Ready for Winlator, Mobox, or Termux-Box64",
                icon = Icons.Outlined.Code
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = script.trimEnd(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = ElectricCyan,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionCard(section: PeSection) {
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (section.isProbablyPacked) ErrorCoral.copy(alpha = 0.5f) else ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = section.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ElectricCyan
                )
                StatusPill(
                    text = section.permissionFlags,
                    accent = if (section.isExecutable) WineAmber else Color(0xFF94A3B8),
                    container = if (section.isExecutable) DeepAmberContainer else ObsidianBg
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "RVA: 0x${section.virtualAddress.toString(16).uppercase(Locale.ROOT)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Virt: ${formatByteSize(section.virtualSize)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Raw: ${formatByteSize(section.rawSize)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EntropyMeterBar(entropy = section.entropy)
        }
    }
}

@Composable
private fun ImportedDllCard(dll: ImportedDll) {
    val accent = when {
        dll.isBlocker -> ErrorCoral
        dll.category.contains("DirectX") || dll.category.contains("Vulkan") -> ElectricCyan
        dll.category.contains(".NET") -> VioletClr
        else -> LiveEmerald
    }
    val container = when {
        dll.isBlocker -> DeepErrorContainer
        dll.category.contains("DirectX") || dll.category.contains("Vulkan") -> DeepCyanContainer
        dll.category.contains(".NET") -> DeepVioletContainer
        else -> DeepEmeraldContainer
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dll.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = dll.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(text = dll.wineSupport, accent = accent, container = container)
        }
    }
}

@Composable
private fun HexDumpCard(lines: List<String>, fileName: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitleRow(
                title = "Hex & ASCII Preview",
                subtitle = "First ${lines.size * 8} bytes of $fileName",
                icon = Icons.Outlined.Code
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEach { line ->
                        Text(
                            text = line,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = if (line.startsWith("0000")) WineAmber else LiveEmerald,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySubCard(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun HeaderRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
            },
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareReport(context: Context, report: PeAnalysisReport) {
    val body = buildString {
        appendLine("WinBox Binary Analysis Report")
        appendLine("File: ${report.fileName} (${formatByteSize(report.fileSizeBytes)})")
        appendLine("Format: ${report.format.label}")
        appendLine("Architecture: ${report.machineArch}")
        appendLine("Subsystem: ${report.subsystem}")
        appendLine("Min OS: ${report.minOsVersion}")
        appendLine("Entry Point: ${report.entryPointHex}")
        appendLine("Entropy: ${String.format(Locale.US, "%.2f", report.overallEntropy)} / 8.00")
        appendLine("Imported DLLs: ${report.importedDlls.size}")
        appendLine()
        appendLine(report.compatibility.launchScript)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "WinBox Report: ${report.fileName}")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(intent, "Share Binary Report"))
}
