package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.PeAnalysisReport
import com.example.core.PeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class WinBoxRepository(
    private val context: Context,
    private val dao: WinBoxDao
) {
    val importedBinaries: Flow<List<ImportedBinaryEntity>> = dao.observeImportedBinaries()
    val containers: Flow<List<ContainerProfileEntity>> = dao.observeContainers()

    private val binariesDir: File
        get() = File(context.filesDir, "binaries").apply { if (!exists()) mkdirs() }

    suspend fun ensureDefaultContainers() = withContext(Dispatchers.IO) {
        if (dao.countContainers() == 0) {
            dao.insertContainer(
                ContainerProfileEntity(
                    name = "MS-DOS 6.22 Live",
                    windowsVersion = "MS-DOS 6.22",
                    cpuEngine = "Built-in 8086 CPU",
                    graphicsBackend = "VGA Text (56x20)",
                    audioBackend = "Silent / PC Speaker",
                    resolution = "640x400",
                    dpi = 96,
                    envVars = "MEM=64K\nDOSVER=6.22\nMODE=REAL",
                    isDefault = true
                )
            )
            dao.insertContainer(
                ContainerProfileEntity(
                    name = "Windows XP Legacy",
                    windowsVersion = "Windows XP",
                    cpuEngine = "Box86 / Wine WoW64",
                    graphicsBackend = "WineD3D (DirectDraw/DX9)",
                    audioBackend = "ALSA",
                    resolution = "1024x768",
                    dpi = 96,
                    envVars = "WINEARCH=win32\nBOX86_DYNAREC=1\nWINEDLLOVERRIDES=ddraw=n,b"
                )
            )
            dao.insertContainer(
                ContainerProfileEntity(
                    name = "Windows 7 DX11",
                    windowsVersion = "Windows 7",
                    cpuEngine = "Box64 (Dynarec)",
                    graphicsBackend = "DXVK 2.4 (Vulkan)",
                    audioBackend = "PulseAudio",
                    resolution = "1280x720",
                    dpi = 96,
                    envVars = "WINEARCH=win64\nBOX64_DYNAREC=1\nDXVK_HUD=fps"
                )
            )
            dao.insertContainer(
                ContainerProfileEntity(
                    name = "Windows 10/11 Modern",
                    windowsVersion = "Windows 10/11",
                    cpuEngine = "Box64 / FEX-Emu",
                    graphicsBackend = "VKD3D-Proton (DX12)",
                    audioBackend = "PulseAudio / FAudio",
                    resolution = "1280x720",
                    dpi = 120,
                    envVars = "WINEARCH=win64\nWINEESYNC=1\nDXVK_ASYNC=1\nVKD3D_CONFIG=dxr"
                )
            )
        }
    }

    suspend fun importFromUri(uri: Uri): Result<Pair<ImportedBinaryEntity, Pair<ByteArray, PeAnalysisReport>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val resolvedName = queryDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.exe"
                val safeName = resolvedName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val maxReadBytes = 24 * 1024 * 1024 // Cap at 24MB in-memory for safe mobile PE parsing
                val bytes = resolver.openInputStream(uri)?.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (total < maxReadBytes) {
                        val read = stream.read(buf, 0, minOf(buf.size, maxReadBytes - total))
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                    out.toByteArray()
                } ?: error("Unable to open selected file")

                if (bytes.isEmpty()) error("Selected file is empty")

                val targetFile = File(binariesDir, "${System.currentTimeMillis()}_$safeName")
                targetFile.writeBytes(bytes)

                val report = PeParser.parse(resolvedName, bytes)
                val entity = ImportedBinaryEntity(
                    fileName = resolvedName,
                    localPath = targetFile.absolutePath,
                    fileSizeBytes = bytes.size.toLong(),
                    formatBadge = report.format.badge,
                    machineArch = report.machineArch,
                    subsystem = report.subsystem,
                    runtimeTier = report.compatibility.runtimeTier.title,
                    minOsVersion = report.minOsVersion,
                    entropy = report.overallEntropy,
                    isPacked = report.isPackedWarning,
                    canRun8086 = report.canRunIn8086,
                    dllCount = report.importedDlls.size
                )
                val id = dao.insertBinary(entity)
                entity.copy(id = id) to (bytes to report)
            }
        }

    suspend fun loadBinaryBytes(entity: ImportedBinaryEntity): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val f = File(entity.localPath)
                if (!f.exists()) error("File no longer exists on device storage")
                f.readBytes()
            }
        }

    suspend fun deleteBinary(entity: ImportedBinaryEntity) = withContext(Dispatchers.IO) {
        runCatching { File(entity.localPath).delete() }
        dao.deleteBinaryById(entity.id)
    }

    suspend fun saveContainer(profile: ContainerProfileEntity) = withContext(Dispatchers.IO) {
        if (profile.id == 0L) {
            dao.insertContainer(profile)
        } else {
            dao.updateContainer(profile)
        }
    }

    suspend fun deleteContainer(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteContainerById(id)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
