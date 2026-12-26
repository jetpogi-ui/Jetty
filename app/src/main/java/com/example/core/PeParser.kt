package com.example.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log2

enum class ExecutableFormat(val label: String, val badge: String) {
    DOS_COM("16-bit DOS .COM", "DOS-16"),
    DOS_MZ("16-bit DOS MZ .EXE", "MZ-16"),
    WIN16_NE("16-bit Windows NE", "WIN16"),
    OS2_LE("LE/LX Linear Executable", "LE/LX"),
    PE32("32-bit Windows PE32", "PE32"),
    PE32_PLUS("64-bit Windows PE32+", "PE32+"),
    UNKNOWN("Unrecognized Binary", "RAW")
}

enum class RuntimeTier(val title: String) {
    BUILTIN_8086("Built-in 8086 Engine (Live)"),
    WINE_BOX64("Wine + Box64 Required"),
    WINE_WOW64("Wine WoW64 + Box64 Required"),
    WINE_ARM64("Wine ARM64 Native PE"),
    UNSUPPORTED("Inspection Only")
}

data class PeSection(
    val name: String,
    val virtualAddress: Long,
    val virtualSize: Long,
    val rawOffset: Long,
    val rawSize: Long,
    val characteristics: Long,
    val entropy: Double
) {
    val isExecutable: Boolean get() = (characteristics and 0x20000000L) != 0L
    val isWritable: Boolean get() = (characteristics and 0x80000000L) != 0L
    val isReadable: Boolean get() = (characteristics and 0x40000000L) != 0L
    val isProbablyPacked: Boolean get() = entropy >= 7.15 && rawSize > 256
    val permissionFlags: String
        get() = buildString {
            append(if (isReadable) 'R' else '-')
            append(if (isWritable) 'W' else '-')
            append(if (isExecutable) 'X' else '-')
        }
}

data class ImportedDll(
    val name: String,
    val category: String,
    val wineSupport: String,
    val isBlocker: Boolean = false
)

data class SecurityFlags(
    val hasAslr: Boolean = false,
    val hasHighEntropyVa: Boolean = false,
    val hasDepNx: Boolean = false,
    val hasCfg: Boolean = false,
    val hasNoSeh: Boolean = false,
    val hasAuthenticode: Boolean = false,
    val isDotNet: Boolean = false
)

data class CompatibilityRecommendation(
    val runtimeTier: RuntimeTier,
    val windowsTarget: String,
    val cpuTranslator: String,
    val graphicsWrapper: String,
    val audioBackend: String,
    val notes: List<String>,
    val launchScript: String
)

data class PeAnalysisReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val format: ExecutableFormat,
    val machineArch: String,
    val subsystem: String,
    val entryPointHex: String,
    val imageBaseHex: String,
    val minOsVersion: String,
    val compileTimestamp: String,
    val sectionCount: Int,
    val sections: List<PeSection>,
    val importedDlls: List<ImportedDll>,
    val security: SecurityFlags,
    val overallEntropy: Double,
    val isPackedWarning: Boolean,
    val compatibility: CompatibilityRecommendation,
    val rawSampleBytes: ByteArray
) {
    val canRunIn8086: Boolean
        get() = format == ExecutableFormat.DOS_COM ||
            (format == ExecutableFormat.DOS_MZ && fileSizeBytes <= 65536)
}

object PeParser {

    fun parse(fileName: String, bytes: ByteArray): PeAnalysisReport {
        val overallEntropy = calculateEntropy(bytes, 0, minOf(bytes.size, 262_144))
        val sampleBytes = if (bytes.size > 4096) bytes.copyOfRange(0, 4096) else bytes.copyOf()
        val lowerName = fileName.lowercase(Locale.ROOT)

        // Check DOS MZ signature "MZ" (0x4D, 0x5A)
        val hasMz = bytes.size >= 2 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x5A.toByte()

        if (!hasMz) {
            val isCom = lowerName.endsWith(".com") ||
                (bytes.size in 1..65_280 && looksLike16BitCode(bytes))
            return if (isCom) {
                buildDosComReport(fileName, bytes, overallEntropy, sampleBytes)
            } else {
                buildUnknownReport(fileName, bytes, overallEntropy, sampleBytes)
            }
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val eLfanew = if (bytes.size >= 0x40) buf.getInt(0x3C) else 0

        if (eLfanew in 0x40..(bytes.size - 4)) {
            val sig0 = bytes[eLfanew].toInt() and 0xFF
            val sig1 = bytes[eLfanew + 1].toInt() and 0xFF
            val sig2 = bytes[eLfanew + 2].toInt() and 0xFF
            val sig3 = bytes[eLfanew + 3].toInt() and 0xFF

            // PE\0\0
            if (sig0 == 0x50 && sig1 == 0x45 && sig2 == 0 && sig3 == 0) {
                return parsePeFile(fileName, bytes, buf, eLfanew, overallEntropy, sampleBytes)
            }
            // NE (16-bit Windows 1.x-3.x)
            if (sig0 == 0x4E && sig1 == 0x45) {
                return buildLegacyReport(
                    fileName, bytes, ExecutableFormat.WIN16_NE,
                    "Intel 80286 / x86-16", "Windows 3.x GUI (16-bit)",
                    "Windows 3.1", overallEntropy, sampleBytes
                )
            }
            // LE or LX
            if (sig0 == 0x4C && (sig1 == 0x45 || sig1 == 0x58)) {
                return buildLegacyReport(
                    fileName, bytes, ExecutableFormat.OS2_LE,
                    "Intel i386 / Linear", "OS/2 or VxD Driver",
                    "DOS / Windows 95", overallEntropy, sampleBytes
                )
            }
        }

        // Pure 16-bit DOS MZ executable
        val ip = if (bytes.size >= 0x16) buf.getShort(0x14).toInt() and 0xFFFF else 0
        val cs = if (bytes.size >= 0x18) buf.getShort(0x16).toInt() and 0xFFFF else 0
        val sp = if (bytes.size >= 0x12) buf.getShort(0x10).toInt() and 0xFFFF else 0
        val headerParagraphs = if (bytes.size >= 0x0A) buf.getShort(0x08).toInt() and 0xFFFF else 2
        val headerSize = headerParagraphs * 16
        val sections = listOf(
            PeSection(
                name = "MZ_HDR",
                virtualAddress = 0,
                virtualSize = headerSize.toLong(),
                rawOffset = 0,
                rawSize = minOf(headerSize, bytes.size).toLong(),
                characteristics = 0x40000000L,
                entropy = calculateEntropy(bytes, 0, minOf(headerSize, bytes.size))
            ),
            PeSection(
                name = "LOAD_IMG",
                virtualAddress = 0,
                virtualSize = maxOf(0, bytes.size - headerSize).toLong(),
                rawOffset = minOf(headerSize, bytes.size).toLong(),
                rawSize = maxOf(0, bytes.size - headerSize).toLong(),
                characteristics = 0xE0000000L,
                entropy = calculateEntropy(bytes, minOf(headerSize, bytes.size), bytes.size)
            )
        )
        val compat = CompatibilityRecommendation(
            runtimeTier = RuntimeTier.BUILTIN_8086,
            windowsTarget = "MS-DOS 6.22",
            cpuTranslator = "Built-in 8086 Interpreter",
            graphicsWrapper = "80x25 VGA Text Mode",
            audioBackend = "PC Speaker (Silent)",
            notes = listOf(
                "Detected 16-bit DOS MZ header (CS:IP = ${hex16(cs)}:${hex16(ip)}, SP = ${hex16(sp)}).",
                if (bytes.size <= 65536) "Fits in a single 64KB real-mode segment — can attempt live 8086 execution."
                else "Multi-segment MZ binary (>64KB) — full DOSBox/FreeDOS recommended for complete DPMI support."
            ),
            launchScript = buildDosScript(fileName)
        )
        return PeAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            format = ExecutableFormat.DOS_MZ,
            machineArch = "Intel 8086 / x86-16",
            subsystem = "MS-DOS Real Mode",
            entryPointHex = "${hex16(cs)}:${hex16(ip)}",
            imageBaseHex = "0x1000:0000",
            minOsVersion = "MS-DOS 2.0+",
            compileTimestamp = "Legacy MZ (no COFF timestamp)",
            sectionCount = sections.size,
            sections = sections,
            importedDlls = emptyList(),
            security = SecurityFlags(),
            overallEntropy = overallEntropy,
            isPackedWarning = overallEntropy >= 7.2,
            compatibility = compat,
            rawSampleBytes = sampleBytes
        )
    }

    private fun parsePeFile(
        fileName: String,
        bytes: ByteArray,
        buf: ByteBuffer,
        peOffset: Int,
        overallEntropy: Double,
        sampleBytes: ByteArray
    ): PeAnalysisReport {
        val coffOffset = peOffset + 4
        if (coffOffset + 20 > bytes.size) {
            return buildUnknownReport(fileName, bytes, overallEntropy, sampleBytes)
        }

        val machine = buf.getShort(coffOffset).toInt() and 0xFFFF
        val numSections = buf.getShort(coffOffset + 2).toInt() and 0xFFFF
        val timestampRaw = buf.getInt(coffOffset + 4).toLong() and 0xFFFFFFFFL
        val optHeaderSize = buf.getShort(coffOffset + 16).toInt() and 0xFFFF

        val optOffset = coffOffset + 20
        val optMagic = if (optOffset + 2 <= bytes.size) buf.getShort(optOffset).toInt() and 0xFFFF else 0
        val isPe64 = optMagic == 0x20B
        val format = when (optMagic) {
            0x10B -> ExecutableFormat.PE32
            0x20B -> ExecutableFormat.PE32_PLUS
            else -> ExecutableFormat.PE32
        }

        val machineName = when (machine) {
            0x014C -> "x86 (i386, 32-bit)"
            0x8664 -> "x86_64 (AMD64, 64-bit)"
            0xAA64 -> "ARM64 (AArch64)"
            0x01C0 -> "ARM (32-bit)"
            0x01C4 -> "ARMv7 Thumb-2"
            0x0200 -> "Intel IA-64 (Itanium)"
            else -> "Unknown (0x${machine.toString(16).uppercase(Locale.ROOT)})"
        }

        val entryRva = if (optOffset + 20 <= bytes.size) buf.getInt(optOffset + 16).toLong() and 0xFFFFFFFFL else 0L
        val imageBase = if (isPe64 && optOffset + 32 <= bytes.size) {
            buf.getLong(optOffset + 24)
        } else if (!isPe64 && optOffset + 32 <= bytes.size) {
            buf.getInt(optOffset + 28).toLong() and 0xFFFFFFFFL
        } else 0L

        val majorOs = if (optOffset + 42 <= bytes.size) buf.getShort(optOffset + 40).toInt() and 0xFFFF else 0
        val minorOs = if (optOffset + 44 <= bytes.size) buf.getShort(optOffset + 42).toInt() and 0xFFFF else 0
        val subsystemCode = if (optOffset + 70 <= bytes.size) buf.getShort(optOffset + 68).toInt() and 0xFFFF else 0
        val dllChars = if (optOffset + 72 <= bytes.size) buf.getShort(optOffset + 70).toInt() and 0xFFFF else 0

        val subsystemName = when (subsystemCode) {
            1 -> "Native (Kernel / Driver)"
            2 -> "Windows GUI"
            3 -> "Windows Console (CUI)"
            5 -> "OS/2 Console"
            7 -> "POSIX Console"
            9 -> "Windows CE GUI"
            10 -> "EFI Application"
            16 -> "Windows Boot App"
            else -> "Subsystem #$subsystemCode"
        }

        val dataDirOffset = optOffset + if (isPe64) 112 else 96
        val numDataDirs = if (isPe64 && optOffset + 112 <= bytes.size) {
            buf.getInt(optOffset + 108)
        } else if (!isPe64 && optOffset + 96 <= bytes.size) {
            buf.getInt(optOffset + 92)
        } else 0

        val safeDirs = numDataDirs.coerceIn(0, 16)
        val importRva = readDirRva(bytes, buf, dataDirOffset, safeDirs, 1)
        val certSize = readDirSize(bytes, buf, dataDirOffset, safeDirs, 4)
        val clrRva = readDirRva(bytes, buf, dataDirOffset, safeDirs, 14)

        val security = SecurityFlags(
            hasAslr = (dllChars and 0x0040) != 0,
            hasHighEntropyVa = (dllChars and 0x0020) != 0,
            hasDepNx = (dllChars and 0x0100) != 0,
            hasNoSeh = (dllChars and 0x0400) != 0,
            hasCfg = (dllChars and 0x4000) != 0,
            hasAuthenticode = certSize > 0,
            isDotNet = clrRva > 0
        )

        // Parse Section Table
        val sectionTableOffset = optOffset + optHeaderSize
        val sections = mutableListOf<PeSection>()
        val safeSectionCount = numSections.coerceIn(0, 64)
        for (i in 0 until safeSectionCount) {
            val sOff = sectionTableOffset + i * 40
            if (sOff + 40 > bytes.size) break
            val nameBytes = bytes.copyOfRange(sOff, sOff + 8)
            val name = nameBytes.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.US_ASCII)
                .ifBlank { "SEC_$i" }
            val vSize = buf.getInt(sOff + 8).toLong() and 0xFFFFFFFFL
            val vAddr = buf.getInt(sOff + 12).toLong() and 0xFFFFFFFFL
            val rSize = buf.getInt(sOff + 16).toLong() and 0xFFFFFFFFL
            val rOff = buf.getInt(sOff + 20).toLong() and 0xFFFFFFFFL
            val chars = buf.getInt(sOff + 36).toLong() and 0xFFFFFFFFL
            val end = minOf(bytes.size, (rOff + rSize).toInt().coerceAtLeast(0))
            val start = rOff.toInt().coerceIn(0, bytes.size)
            val entropy = if (end > start) calculateEntropy(bytes, start, minOf(end, start + 131_072)) else 0.0
            sections.add(
                PeSection(
                    name = name,
                    virtualAddress = vAddr,
                    virtualSize = vSize,
                    rawOffset = rOff,
                    rawSize = rSize,
                    characteristics = chars,
                    entropy = entropy
                )
            )
        }

        // Parse Import Directory DLL Names
        val importedDlls = parseImports(bytes, buf, importRva, sections)
        val isPacked = sections.any {
            it.isProbablyPacked || it.name.uppercase(Locale.ROOT).startsWith("UPX")
        }

        val minOsLabel = mapWindowsVersion(majorOs, minorOs)
        val timestampStr = formatTimestamp(timestampRaw)
        val compat = buildPeCompatibility(
            fileName = fileName,
            machine = machine,
            isPe64 = isPe64,
            majorOs = majorOs,
            minorOs = minorOs,
            subsystemCode = subsystemCode,
            security = security,
            dlls = importedDlls,
            isPacked = isPacked
        )

        return PeAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            format = format,
            machineArch = machineName,
            subsystem = subsystemName,
            entryPointHex = "0x${entryRva.toString(16).uppercase(Locale.ROOT).padStart(8, '0')}",
            imageBaseHex = "0x${java.lang.Long.toHexString(imageBase).uppercase(Locale.ROOT)}",
            minOsVersion = minOsLabel,
            compileTimestamp = timestampStr,
            sectionCount = sections.size,
            sections = sections,
            importedDlls = importedDlls,
            security = security,
            overallEntropy = overallEntropy,
            isPackedWarning = isPacked,
            compatibility = compat,
            rawSampleBytes = sampleBytes
        )
    }

    private fun parseImports(
        bytes: ByteArray,
        buf: ByteBuffer,
        importRva: Long,
        sections: List<PeSection>
    ): List<ImportedDll> {
        if (importRva == 0L) return emptyList()
        val importOffset = rvaToOffset(importRva, sections) ?: return emptyList()
        val result = mutableListOf<ImportedDll>()
        var cursor = importOffset
        var count = 0
        while (cursor + 20 <= bytes.size && count < 48) {
            val origFirstThunk = buf.getInt(cursor).toLong() and 0xFFFFFFFFL
            val timeDate = buf.getInt(cursor + 4).toLong() and 0xFFFFFFFFL
            val forwarder = buf.getInt(cursor + 8).toLong() and 0xFFFFFFFFL
            val nameRva = buf.getInt(cursor + 12).toLong() and 0xFFFFFFFFL
            val firstThunk = buf.getInt(cursor + 16).toLong() and 0xFFFFFFFFL
            if (origFirstThunk == 0L && timeDate == 0L && forwarder == 0L && nameRva == 0L && firstThunk == 0L) {
                break
            }
            val nameOff = rvaToOffset(nameRva, sections)
            if (nameOff != null && nameOff in 0 until bytes.size) {
                val dllName = readAsciiZ(bytes, nameOff, 96)
                if (dllName.isNotBlank()) {
                    result.add(classifyDll(dllName))
                }
            }
            cursor += 20
            count++
        }
        return result.distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    private fun classifyDll(name: String): ImportedDll {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower == "mscoree.dll" -> ImportedDll(name, ".NET CLR Runtime", "Requires Wine Mono")
            lower.startsWith("d3d12") -> ImportedDll(name, "DirectX 12", "VKD3D-Proton")
            lower.startsWith("d3d11") || lower.startsWith("d3d10") || lower.startsWith("dxgi") ->
                ImportedDll(name, "DirectX 10/11", "DXVK 2.4 (Vulkan)")
            lower.startsWith("d3d9") || lower.startsWith("d3d8") || lower == "ddraw.dll" ->
                ImportedDll(name, "DirectX 8/9 / DirectDraw", "DXVK or WineD3D")
            lower == "vulkan-1.dll" -> ImportedDll(name, "Vulkan Graphics", "Native Turnip / Wrapper")
            lower == "opengl32.dll" -> ImportedDll(name, "OpenGL", "Zink / VirGL")
            lower.startsWith("vcruntime") || lower.startsWith("msvcp") || lower.startsWith("msvcr") ->
                ImportedDll(name, "Visual C++ Runtime", "Install vcredist override")
            lower.startsWith("api-ms-win-") -> ImportedDll(name, "Universal CRT", "Wine 9+ built-in")
            lower.contains("easyanticheat") || lower.contains("battleye") || lower == "vgk.sys" ->
                ImportedDll(name, "Kernel Anti-Cheat", "Blocked in Wine", isBlocker = true)
            lower in setOf("kernel32.dll", "kernelbase.dll", "ntdll.dll", "user32.dll", "gdi32.dll", "advapi32.dll", "shell32.dll", "ole32.dll", "comctl32.dll", "ws2_32.dll") ->
                ImportedDll(name, "Core Win32 API", "Wine Built-in")
            lower.startsWith("xinput") || lower.startsWith("dinput") ->
                ImportedDll(name, "Game Input", "Wine XInput/SDL")
            lower.startsWith("xaudio") || lower.startsWith("dsound") || lower == "winmm.dll" ->
                ImportedDll(name, "Audio Subsystem", "FAudio / PulseAudio")
            else -> ImportedDll(name, "Application / System DLL", "Bundled or Wine")
        }
    }

    private fun buildPeCompatibility(
        fileName: String,
        machine: Int,
        isPe64: Boolean,
        majorOs: Int,
        minorOs: Int,
        subsystemCode: Int,
        security: SecurityFlags,
        dlls: List<ImportedDll>,
        isPacked: Boolean
    ): CompatibilityRecommendation {
        val tier = when (machine) {
            0xAA64 -> RuntimeTier.WINE_ARM64
            0x8664 -> RuntimeTier.WINE_BOX64
            0x014C -> RuntimeTier.WINE_WOW64
            else -> RuntimeTier.UNSUPPORTED
        }
        val winTarget = when {
            majorOs >= 10 -> "Windows 10/11"
            majorOs == 6 && minorOs >= 2 -> "Windows 8.1"
            majorOs == 6 && minorOs == 1 -> "Windows 7"
            majorOs == 5 -> "Windows XP"
            majorOs == 4 -> "Windows 98"
            else -> "Windows 10"
        }
        val cpuEngine = when (machine) {
            0xAA64 -> "Native ARM64 (No JIT needed)"
            0x8664 -> "Box64 (Dynarec) / FEX-Emu"
            0x014C -> "Box86 / Wine WoW64 + Box64"
            else -> "Unsupported ISA"
        }
        val lowerDlls = dlls.map { it.name.lowercase(Locale.ROOT) }
        val graphics = when {
            lowerDlls.any { it.startsWith("d3d12") } -> "VKD3D-Proton (DX12 → Vulkan)"
            lowerDlls.any { it.startsWith("d3d11") || it.startsWith("d3d10") || it.startsWith("dxgi") } -> "DXVK 2.4 (DX11 → Vulkan)"
            lowerDlls.any { it.startsWith("d3d9") || it == "ddraw.dll" } -> "DXVK / WineD3D (Legacy DX)"
            lowerDlls.any { it == "opengl32.dll" } -> "Zink / Turnip OpenGL"
            subsystemCode == 3 -> "Terminal / Wine Console"
            else -> "WineD3D GDI"
        }

        val notes = mutableListOf<String>()
        if (security.isDotNet) notes.add("Contains .NET CLR header — install Wine Mono inside the container.")
        if (dlls.any { it.category == "Visual C++ Runtime" }) notes.add("Imports MSVC runtime DLLs — bundle vcruntime/vcredist in System32.")
        if (dlls.any { it.isBlocker }) notes.add("Kernel anti-cheat detected — typically blocked under Wine/Android.")
        if (isPacked) notes.add("High entropy section (>7.15) suggests UPX/compression or obfuscation.")
        if (subsystemCode == 1) notes.add("Kernel driver / native subsystem cannot run in standard Wine user space.")
        if (notes.isEmpty()) {
            notes.add(
                if (isPe64) "Standard PE32+ executable compatible with Wine 9+ WoW64 & Box64."
                else "Standard PE32 32-bit executable compatible with Wine WoW64 / Box86."
            )
        }

        val dxvkOverride = if (graphics.contains("DXVK") || graphics.contains("VKD3D")) {
            "export WINEDLLOVERRIDES=\"d3d9,d3d10core,d3d11,dxgi=n,b\"\nexport DXVK_HUD=fps\n"
        } else ""
        val script = buildString {
            append("#!/usr/bin/env sh\n")
            append("# WinBox generated launch profile for $fileName\n")
            append("# Target: $winTarget | Engine: $cpuEngine\n")
            append("export WINEPREFIX=\"\$HOME/.wine-winbox\"\n")
            append("export WINEARCH=${if (isPe64) "win64" else "win32"}\n")
            append("export BOX64_DYNAREC=1\n")
            append("export BOX64_DYNAREC_STRONGMEM=1\n")
            append(dxvkOverride)
            append("wine \"Z:\\\\path\\\\to\\\\$fileName\"\n")
        }

        return CompatibilityRecommendation(
            runtimeTier = tier,
            windowsTarget = winTarget,
            cpuTranslator = cpuEngine,
            graphicsWrapper = graphics,
            audioBackend = if (lowerDlls.any { it.startsWith("xaudio") || it == "dsound.dll" }) "FAudio / PulseAudio" else "ALSA / PulseAudio",
            notes = notes,
            launchScript = script
        )
    }

    private fun buildDosComReport(
        fileName: String,
        bytes: ByteArray,
        overallEntropy: Double,
        sampleBytes: ByteArray
    ): PeAnalysisReport {
        val section = PeSection(
            name = "CS:0100",
            virtualAddress = 0x0100L,
            virtualSize = bytes.size.toLong(),
            rawOffset = 0,
            rawSize = bytes.size.toLong(),
            characteristics = 0xE0000020L,
            entropy = overallEntropy
        )
        return PeAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            format = ExecutableFormat.DOS_COM,
            machineArch = "Intel 8086 (16-bit Real Mode)",
            subsystem = "MS-DOS Flat .COM",
            entryPointHex = "0000:0100",
            imageBaseHex = "CS:0100",
            minOsVersion = "MS-DOS 1.0+",
            compileTimestamp = "Raw flat binary",
            sectionCount = 1,
            sections = listOf(section),
            importedDlls = emptyList(),
            security = SecurityFlags(),
            overallEntropy = overallEntropy,
            isPackedWarning = false,
            compatibility = CompatibilityRecommendation(
                runtimeTier = RuntimeTier.BUILTIN_8086,
                windowsTarget = "MS-DOS 6.22",
                cpuTranslator = "Built-in 8086 CPU (Live)",
                graphicsWrapper = "80x25 VGA Text Buffer",
                audioBackend = "Silent / PC Speaker",
                notes = listOf("Ready for immediate live execution inside WinBox's built-in 8086 emulator."),
                launchScript = buildDosScript(fileName)
            ),
            rawSampleBytes = sampleBytes
        )
    }

    private fun buildLegacyReport(
        fileName: String,
        bytes: ByteArray,
        format: ExecutableFormat,
        arch: String,
        subsystem: String,
        targetOs: String,
        overallEntropy: Double,
        sampleBytes: ByteArray
    ): PeAnalysisReport {
        return PeAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            format = format,
            machineArch = arch,
            subsystem = subsystem,
            entryPointHex = "Segmented",
            imageBaseHex = "Relocatable",
            minOsVersion = targetOs,
            compileTimestamp = "Legacy header",
            sectionCount = 0,
            sections = emptyList(),
            importedDlls = emptyList(),
            security = SecurityFlags(),
            overallEntropy = overallEntropy,
            isPackedWarning = false,
            compatibility = CompatibilityRecommendation(
                runtimeTier = RuntimeTier.WINE_WOW64,
                windowsTarget = targetOs,
                cpuTranslator = "WineVDM / DOSBox-X (Win3.1)",
                graphicsWrapper = "GDI / VGA",
                audioBackend = "ALSA / PulseAudio",
                notes = listOf("16-bit $format executable requires Win16 translation layer (WineVDM / DOSBox-X)."),
                launchScript = "# Launch $fileName via DOSBox-X or WineVDM\nwinevdm \"$fileName\"\n"
            ),
            rawSampleBytes = sampleBytes
        )
    }

    private fun buildUnknownReport(
        fileName: String,
        bytes: ByteArray,
        overallEntropy: Double,
        sampleBytes: ByteArray
    ): PeAnalysisReport {
        return PeAnalysisReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            format = ExecutableFormat.UNKNOWN,
            machineArch = "Unknown",
            subsystem = "Raw Data",
            entryPointHex = "N/A",
            imageBaseHex = "N/A",
            minOsVersion = "Unknown",
            compileTimestamp = "N/A",
            sectionCount = 0,
            sections = emptyList(),
            importedDlls = emptyList(),
            security = SecurityFlags(),
            overallEntropy = overallEntropy,
            isPackedWarning = overallEntropy >= 7.5,
            compatibility = CompatibilityRecommendation(
                runtimeTier = RuntimeTier.UNSUPPORTED,
                windowsTarget = "Unknown",
                cpuTranslator = "None",
                graphicsWrapper = "None",
                audioBackend = "None",
                notes = listOf("File does not start with an MZ/PE signature and does not use a .COM extension."),
                launchScript = "# Unrecognized binary format: $fileName"
            ),
            rawSampleBytes = sampleBytes
        )
    }

    private fun buildDosScript(fileName: String): String =
        "# WinBox DOS launch config for $fileName\n" +
            "dosbox -c \"mount c .\" -c \"c:\" -c \"$fileName\"\n"

    private fun readDirRva(bytes: ByteArray, buf: ByteBuffer, base: Int, count: Int, index: Int): Long {
        if (index >= count) return 0L
        val off = base + index * 8
        return if (off + 8 <= bytes.size) buf.getInt(off).toLong() and 0xFFFFFFFFL else 0L
    }

    private fun readDirSize(bytes: ByteArray, buf: ByteBuffer, base: Int, count: Int, index: Int): Long {
        if (index >= count) return 0L
        val off = base + index * 8 + 4
        return if (off + 4 <= bytes.size) buf.getInt(off).toLong() and 0xFFFFFFFFL else 0L
    }

    private fun rvaToOffset(rva: Long, sections: List<PeSection>): Int? {
        for (s in sections) {
            val size = maxOf(s.virtualSize, s.rawSize)
            if (rva >= s.virtualAddress && rva < s.virtualAddress + size) {
                val delta = rva - s.virtualAddress
                if (delta < s.rawSize) return (s.rawOffset + delta).toInt()
            }
        }
        return null
    }

    private fun readAsciiZ(bytes: ByteArray, offset: Int, maxLen: Int): String {
        val sb = StringBuilder()
        var i = offset
        while (i < bytes.size && i < offset + maxLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) break
            if (b in 32..126) sb.append(b.toChar()) else break
            i++
        }
        return sb.toString()
    }

    private fun mapWindowsVersion(major: Int, minor: Int): String = when {
        major == 10 -> "Windows 10 / 11 (NT 10.0)"
        major == 6 && minor == 3 -> "Windows 8.1 (NT 6.3)"
        major == 6 && minor == 2 -> "Windows 8 (NT 6.2)"
        major == 6 && minor == 1 -> "Windows 7 (NT 6.1)"
        major == 6 && minor == 0 -> "Windows Vista (NT 6.0)"
        major == 5 && minor >= 1 -> "Windows XP (NT 5.$minor)"
        major == 5 && minor == 0 -> "Windows 2000 (NT 5.0)"
        major == 4 -> "Windows 95/98/NT4 ($major.$minor)"
        major == 3 -> "Windows NT 3.$minor"
        major == 0 -> "Unspecified"
        else -> "Windows NT $major.$minor"
    }

    private fun formatTimestamp(epochSeconds: Long): String {
        if (epochSeconds == 0L) return "Reproducible / Zeroed"
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
            sdf.format(Date(epochSeconds * 1000L))
        } catch (_: Exception) {
            "0x${epochSeconds.toString(16)}"
        }
    }

    fun calculateEntropy(bytes: ByteArray, start: Int, end: Int): Double {
        if (end <= start) return 0.0
        val counts = IntArray(256)
        val total = end - start
        for (i in start until end) {
            counts[bytes[i].toInt() and 0xFF]++
        }
        var entropy = 0.0
        for (c in counts) {
            if (c > 0) {
                val p = c.toDouble() / total
                entropy -= p * log2(p)
            }
        }
        return entropy
    }

    private fun looksLike16BitCode(bytes: ByteArray): Boolean {
        val first = bytes.firstOrNull()?.toInt()?.and(0xFF) ?: return false
        return first in setOf(0xB4, 0xB8, 0xB9, 0xBA, 0xBB, 0xBE, 0xBF, 0xEB, 0xE9, 0x90, 0xFA, 0xFC, 0x50, 0x55)
    }

    fun formatHexDump(bytes: ByteArray, maxBytes: Int = 512): List<String> {
        val limit = minOf(bytes.size, maxBytes)
        val lines = mutableListOf<String>()
        var offset = 0
        while (offset < limit) {
            val hexPart = StringBuilder()
            val asciiPart = StringBuilder()
            for (i in 0 until 8) {
                if (offset + i < limit) {
                    val b = bytes[offset + i].toInt() and 0xFF
                    hexPart.append(b.toString(16).uppercase(Locale.ROOT).padStart(2, '0')).append(' ')
                    asciiPart.append(if (b in 32..126) b.toChar() else '.')
                } else {
                    hexPart.append("   ")
                    asciiPart.append(' ')
                }
            }
            lines.add("${offset.toString(16).uppercase(Locale.ROOT).padStart(4, '0')}  $hexPart $asciiPart")
            offset += 8
        }
        return lines
    }

    private fun hex16(value: Int): String =
        value.toString(16).uppercase(Locale.ROOT).padStart(4, '0')
}
