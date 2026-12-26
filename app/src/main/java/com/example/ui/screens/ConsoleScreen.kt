package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.CpuRegisters
import com.example.core.EmulatorSnapshot
import com.example.core.X86MiniEmulator
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrtBezel
import com.example.ui.theme.CrtScreenBg
import com.example.ui.theme.DeepAmberContainer
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepEmeraldContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.VgaPalette
import com.example.ui.theme.WineAmber
import com.example.viewmodel.WinBoxUiState
import java.util.Locale

@Composable
fun ConsoleScreen(
    uiState: WinBoxUiState,
    onToggleRun: () -> Unit,
    onStep: () -> Unit,
    onReset: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onSendKey: (Char) -> Unit,
    onSendText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.emulatorSnapshot
    var inputBuffer by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active Program Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.activeProgramTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = snap.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val (badgeText, accent, bg) = when {
                    uiState.emulatorRunning -> Triple("RUNNING", LiveEmerald, DeepEmeraldContainer)
                    snap.waitingForKey -> Triple("KEY WAIT", WineAmber, DeepAmberContainer)
                    snap.halted -> Triple("HALTED", ElectricCyan, DeepCyanContainer)
                    else -> Triple("PAUSED", WineAmber, DeepAmberContainer)
                }
                StatusPill(text = badgeText, accent = accent, container = bg, leadingDot = true)
            }

            // Authentic VGA CRT Display
            VgaCrtMonitor(
                snapshot = snap,
                modifier = Modifier.fillMaxWidth()
            )

            // Execution Control Bar
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onToggleRun,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.emulatorRunning) WineAmber else LiveEmerald,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("emu_run_pause_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.emulatorRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.cd_run_program),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.emulatorRunning) stringResource(R.string.action_pause)
                                else if (snap.halted) "Re-Run" else stringResource(R.string.action_run)
                            )
                        }
                        FilledTonalButton(
                            onClick = onStep,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("emu_step_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = stringResource(R.string.cd_step_instruction),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_step))
                        }
                        OutlinedButton(
                            onClick = onReset,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.testTag("emu_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.cd_reset_vm),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Speed: ${uiState.speedInstructionsPerTick} ops/tick",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(126.dp)
                        )
                        Slider(
                            value = uiState.speedInstructionsPerTick.toFloat(),
                            onValueChange = { onSpeedChange(it.toInt()) },
                            valueRange = 1f..120f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan
                            )
                        )
                    }
                }
            }

            // Virtual DOS Keyboard Input
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (snap.waitingForKey) WineAmber.copy(alpha = 0.7f) else ObsidianBorder
                ),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitleRow(
                        title = "Virtual DOS Keyboard",
                        subtitle = if (snap.waitingForKey) "Program is awaiting key input (INT 21h/01h)" else "Inject ASCII keys into the keyboard buffer",
                        icon = Icons.Outlined.Keyboard
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputBuffer,
                            onValueChange = { inputBuffer = it },
                            placeholder = { Text("Type text for DOS...") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dos_keyboard_input"),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = ObsidianBorder
                            )
                        )
                        Button(
                            onClick = {
                                if (inputBuffer.isNotEmpty()) {
                                    onSendText(inputBuffer + "\r")
                                    inputBuffer = ""
                                } else {
                                    onSendKey('\r')
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier.testTag("dos_send_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send input to DOS",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSendKey('\r') },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("ENTER", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { onSendKey(' ') },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("SPACE", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { onSendKey('\b') },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("BKSP", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { onSendKey(0x1B.toChar()) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("ESC", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }

            // Live 8086 CPU Registers & Flags
            RegistersPanel(
                registers = snap.registers,
                nextInstruction = snap.nextInstruction,
                executedCount = snap.executedCount
            )

            // Recent Opcode Execution Trace
            if (snap.recentTrace.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SectionTitleRow(
                            title = "Live Instruction Trace",
                            subtitle = "Last decoded 8086 opcodes",
                            icon = Icons.Outlined.Memory
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                snap.recentTrace.take(8).forEachIndexed { idx, line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp
                                        ),
                                        color = if (idx == 0) LiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun VgaCrtMonitor(
    snapshot: EmulatorSnapshot,
    modifier: Modifier = Modifier
) {
    val blinkTransition = rememberInfiniteTransition(label = "crt_cursor")
    val cursorAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "cursor_alpha"
    )
    val showCursor = cursorAlpha > 0.45f && !snapshot.halted

    val vgaAnnotated: AnnotatedString = remember(snapshot.vgaRows, snapshot.cursorCol, snapshot.cursorRow, showCursor) {
        buildAnnotatedString {
            snapshot.vgaRows.forEachIndexed { r, row ->
                row.forEachIndexed { c, cell ->
                    val isCursor = showCursor && r == snapshot.cursorRow && c == snapshot.cursorCol
                    val fg = VgaPalette[if (isCursor) 0 else cell.fgIndex]
                    val bg = if (isCursor) LiveEmerald else VgaPalette[cell.bgIndex]
                    pushStyle(
                        SpanStyle(
                            color = fg,
                            background = if (bg == VgaPalette[0]) Color.Transparent else bg
                        )
                    )
                    append(if (isCursor && cell.ch == ' ') '_' else cell.ch)
                    pop()
                }
                if (r < snapshot.vgaRows.lastIndex) append('\n')
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CrtBezel)
            .border(1.5.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CrtScreenBg)
                .drawWithContent {
                    drawContent()
                    // Subtle CRT scanlines
                    val step = 6f
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.16f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += step
                    }
                }
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = vgaAnnotated,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                lineHeight = 13.5.sp,
                softWrap = false,
                modifier = Modifier.testTag("vga_screen_text")
            )
        }
    }
}

@Composable
private fun RegistersPanel(
    registers: CpuRegisters,
    nextInstruction: String,
    executedCount: Long
) {
    fun h16(v: Int): String = (v and 0xFFFF).toString(16).uppercase(Locale.ROOT).padStart(4, '0')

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("8086 Registers & Flags", style = MaterialTheme.typography.titleMedium)
                StatusPill(
                    text = "$executedCount OPS",
                    accent = ElectricCyan,
                    container = DeepCyanContainer
                )
            }
            val pairs = listOf(
                listOf("AX" to h16(registers.ax), "BX" to h16(registers.bx), "CX" to h16(registers.cx), "DX" to h16(registers.dx)),
                listOf("SI" to h16(registers.si), "DI" to h16(registers.di), "SP" to h16(registers.sp), "BP" to h16(registers.bp)),
                listOf("CS" to h16(registers.cs), "DS" to h16(registers.ds), "ES" to h16(registers.es), "IP" to h16(registers.ip))
            )
            pairs.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { (reg, value) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianBorder.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = reg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlagBadge("ZF", registers.zf)
                FlagBadge("CF", registers.cf)
                FlagBadge("SF", registers.sf)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "NEXT: $nextInstruction",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = WineAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FlagBadge(label: String, active: Boolean) {
    StatusPill(
        text = "$label:${if (active) 1 else 0}",
        accent = if (active) LiveEmerald else Color(0xFF64748B),
        container = if (active) DeepEmeraldContainer else ObsidianBg
    )
}
