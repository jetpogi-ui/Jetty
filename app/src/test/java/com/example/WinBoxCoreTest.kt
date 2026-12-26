package com.example

import com.example.core.BuiltInSamples
import com.example.core.ExecutableFormat
import com.example.core.PeParser
import com.example.core.X86MiniEmulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WinBoxCoreTest {

    @Test
    fun bundledDosProgramsRunCleanly() {
        val emu = X86MiniEmulator()
        for (sample in BuiltInSamples.all) {
            emu.loadProgram(sample.bytes, isMz = false, title = sample.fileName)
            val snap = emu.step(5000)
            if (sample.interactiveKeys) {
                assertTrue("${sample.fileName} should wait for key input", snap.waitingForKey)
                emu.pushKey('A')
                emu.pushKey(0x1B.toChar()) // ESC exits
                val afterKey = emu.step(500)
                assertTrue("${sample.fileName} should halt cleanly on ESC", afterKey.halted)
                assertEquals(0, afterKey.exitCode)
            } else {
                assertTrue("${sample.fileName} should halt cleanly (status: ${snap.statusMessage})", snap.halted)
                assertEquals("${sample.fileName} exit code", 0, snap.exitCode)
            }
        }
    }

    @Test
    fun fib16OutputsRealFibonacciValues() {
        val fib = BuiltInSamples.all.first { it.id == "fib16_com" }
        val emu = X86MiniEmulator()
        emu.loadProgram(fib.bytes, isMz = false, title = fib.fileName)
        val snap = emu.step(5000)
        val screen = snap.vgaRows.joinToString("\n") { row -> row.map { it.ch }.joinToString("") }
        assertTrue("Expected Fibonacci sequence in VGA output, got:\n$screen", screen.contains("0 1 1 2 3 5 8 13 21 34 55 89 144"))
    }

    @Test
    fun sysInfoOutputsRealDosVersion() {
        val sysInfo = BuiltInSamples.all.first { it.id == "sysinfo_com" }
        val emu = X86MiniEmulator()
        emu.loadProgram(sysInfo.bytes, isMz = false, title = sysInfo.fileName)
        val snap = emu.step(5000)
        val screen = snap.vgaRows.joinToString("\n") { row -> row.map { it.ch }.joinToString("") }
        assertTrue("Expected MS-DOS 6.22 in VGA output, got:\n$screen", screen.contains("MS-DOS 6.22"))
    }

    @Test
    fun peParserReadsMinimalPe32PlusHeader() {
        val bytes = ByteArray(0x240)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        // MZ signature + e_lfanew = 0x80
        bytes[0] = 0x4D; bytes[1] = 0x5A
        buf.putInt(0x3C, 0x80)
        // PE\0\0 at 0x80
        bytes[0x80] = 0x50; bytes[0x81] = 0x45
        // Machine = x86_64 (0x8664), 1 section, optHeaderSize = 0xF0
        buf.putShort(0x84, 0x8664.toShort())
        buf.putShort(0x86, 1)
        buf.putShort(0x94, 0xF0)
        // Optional header magic = PE32+ (0x20B)
        buf.putShort(0x98, 0x020B)
        buf.putInt(0x98 + 16, 0x1000) // Entry point
        buf.putShort(0x98 + 40, 10)   // Major OS 10
        buf.putShort(0x98 + 68, 2)    // GUI subsystem
        buf.putShort(0x98 + 70, 0x0140) // ASLR + DEP
        buf.putInt(0x98 + 108, 16)    // Data dirs count
        // Section header at 0x188
        ".text".toByteArray().copyInto(bytes, 0x188)
        buf.putInt(0x188 + 8, 0x100)
        buf.putInt(0x188 + 12, 0x1000)
        buf.putInt(0x188 + 16, 0x40)
        buf.putInt(0x188 + 20, 0x200)
        buf.putInt(0x188 + 36, 0x60000020)

        val report = PeParser.parse("sample64.exe", bytes)
        assertEquals(ExecutableFormat.PE32_PLUS, report.format)
        assertTrue(report.machineArch.contains("x86_64"))
        assertTrue(report.security.hasAslr)
        assertTrue(report.security.hasDepNx)
        assertEquals("0x00001000", report.entryPointHex)
        assertEquals(1, report.sections.size)
        assertEquals(".text", report.sections.first().name)
    }
}
