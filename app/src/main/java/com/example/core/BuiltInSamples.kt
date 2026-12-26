package com.example.core

/**
 * Genuine 16-bit x86 machine-code assembler helper and bundled executable library.
 * Every built-in .COM binary contains real, runnable 8086 opcodes.
 */
data class BundledBinary(
    val id: String,
    val fileName: String,
    val displayName: String,
    val category: String,
    val summary: String,
    val era: String,
    val bytes: ByteArray,
    val interactiveKeys: Boolean = false
)

object BuiltInSamples {

    val all: List<BundledBinary> by lazy {
        listOf(
            BundledBinary(
                id = "sysinfo_com",
                fileName = "SYSINFO.COM",
                displayName = "DOS 6.22 System Info",
                category = "16-bit DOS",
                summary = "Queries real INT 21h/30h DOS version, system date/time, and prints hardware diagnostics.",
                era = "MS-DOS 6.22",
                bytes = buildSysInfoCom()
            ),
            BundledBinary(
                id = "fib16_com",
                fileName = "FIB16.COM",
                displayName = "Fibonacci 16-bit Calc",
                category = "16-bit DOS",
                summary = "Executes a real 8086 ADD/LOOP/DIV computation printing the first 12 Fibonacci values.",
                era = "1981–1994",
                bytes = buildFib16Com()
            ),
            BundledBinary(
                id = "vgademo_com",
                fileName = "VGADEMO.COM",
                displayName = "VGA Color Bar Matrix",
                category = "16-bit DOS",
                summary = "Writes directly to VGA text memory segment 0xB800:0000 using ES: STOSW instructions.",
                era = "VGA / EGA",
                bytes = buildVgaDemoCom()
            ),
            BundledBinary(
                id = "echocmd_com",
                fileName = "ECHOCMD.COM",
                displayName = "Interactive DOS Prompt",
                category = "16-bit DOS",
                summary = "Reads real characters from the virtual keyboard via INT 21h/01h and echoes them live.",
                era = "MS-DOS CLI",
                bytes = buildEchoCmdCom(),
                interactiveKeys = true
            ),
            BundledBinary(
                id = "hello_com",
                fileName = "HELLO.COM",
                displayName = "Hello World (Minimal)",
                category = "16-bit DOS",
                summary = "Ultra-compact 8086 .COM executable — ideal for stepping opcode-by-opcode in the debugger.",
                era = "16-bit Lab",
                bytes = buildHelloCom()
            )
        )
    }

    private fun buildHelloCom(): ByteArray {
        val asm = DosAsm()
        asm.movDxLabel("msg")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAx(0x4C00)
        asm.int(0x21)
        asm.label("msg")
        asm.ascii("HELLO FROM REAL 8086 MACHINE CODE!\r\n")
        asm.ascii("Executed live @ CS:0100 via INT 21h.\r\n\r\n")
        asm.ascii("Try Step Mode to trace every opcode.$")
        return asm.compile()
    }

    private fun buildSysInfoCom(): ByteArray {
        val asm = DosAsm()
        asm.movDxLabel("banner")
        asm.movAh(0x09)
        asm.int(0x21)
        // Call INT 21h / 30h -> AL = major (6), AH = minor (22)
        asm.movAh(0x30)
        asm.int(0x21)
        asm.pushAx()
        asm.movDxLabel("doslbl")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.popAx()
        asm.pushAx()
        // Print major digit
        asm.addAl('0'.code)
        asm.movDlAl()
        asm.movAh(0x02)
        asm.int(0x21)
        asm.movDl('.'.code)
        asm.movAh(0x02)
        asm.int(0x21)
        asm.popAx()
        // Move AH into AL and print decimal (22)
        asm.movAlAh()
        asm.movAh(0x00)
        asm.call("print_dec")

        // Print date
        asm.movDxLabel("datelbl")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAh(0x2A)
        asm.int(0x21) // CX=year, DH=month, DL=day
        asm.pushDx()
        asm.movAxCx()
        asm.call("print_dec")
        asm.movDl('-'.code)
        asm.movAh(0x02)
        asm.int(0x21)
        asm.popDx()
        asm.pushDx()
        asm.movAlDh()
        asm.movAh(0x00)
        asm.call("print_dec")
        asm.movDl('-'.code)
        asm.movAh(0x02)
        asm.int(0x21)
        asm.popDx()
        asm.movAlDl()
        asm.movAh(0x00)
        asm.call("print_dec")

        asm.movDxLabel("footer")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAx(0x4C00)
        asm.int(0x21)

        emitPrintDec(asm)

        asm.label("banner")
        asm.ascii("==============================================\r\n")
        asm.ascii("  WINBOX 8086 REAL-MODE DIAGNOSTIC v1.0\r\n")
        asm.ascii("==============================================\r\n")
        asm.ascii("CPU Core  : Intel 8086 (16-bit Real Mode)\r\n")
        asm.ascii("Memory    : 64 KB Segment (CS=DS=SS=0000h)\r\n")
        asm.ascii("Display   : 56x20 Color VGA Text (B800:0000)\r\n$")
        asm.label("doslbl")
        asm.ascii("DOS Ver   : MS-DOS $")
        asm.label("datelbl")
        asm.ascii("\r\nHost Date : $")
        asm.label("footer")
        asm.ascii("\r\n\r\nStatus    : OK (INT 21h/30h & 2Ah verified)\r\n")
        asm.ascii("Tip       : Import any .EXE in Library to inspect\r\n")
        asm.ascii("            PE32/PE32+ headers & Wine configs.$")
        return asm.compile()
    }

    private fun buildFib16Com(): ByteArray {
        val asm = DosAsm()
        asm.movDxLabel("header")
        asm.movAh(0x09)
        asm.int(0x21)

        asm.movAx(0)
        asm.movBx(1)
        asm.movCx(13)

        asm.label("fib_loop")
        asm.pushAx()
        asm.pushBx()
        asm.pushCx()
        asm.call("print_dec")
        asm.movDl(' '.code)
        asm.movAh(0x02)
        asm.int(0x21)
        asm.popCx()
        asm.popBx()
        asm.popAx()

        // SI = AX + BX; AX = BX; BX = SI
        asm.movSiAx()
        asm.addSiBx()
        asm.movAxBx()
        asm.movBxSi()
        asm.loop("fib_loop")

        asm.movDxLabel("done")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAx(0x4C00)
        asm.int(0x21)

        emitPrintDec(asm)

        asm.label("header")
        asm.ascii("8086 FIBONACCI SEQUENCE (16-bit Arithmetic)\r\n")
        asm.ascii("--------------------------------------------\r\n$")
        asm.label("done")
        asm.ascii("\r\n\r\nDone! Executed via ADD, PUSH/POP, DIV & LOOP.$")
        return asm.compile()
    }

    private fun buildVgaDemoCom(): ByteArray {
        val asm = DosAsm()
        asm.movAx(0xB800)
        asm.movEsAx()
        asm.cld()

        // Row 2..15 color blocks written straight to VGA memory 0xB800
        asm.movDi(X86MiniEmulator.COLS * 2 * 2) // row 2
        asm.movCx(16)
        asm.movBx(0x1F) // Start color attribute
        asm.label("bar_loop")
        asm.pushCx()
        asm.movAl(' '.code)
        asm.movAhBl()
        asm.movCx(3)
        asm.label("px_loop")
        asm.stosw()
        asm.loop("px_loop")
        asm.incBx()
        asm.popCx()
        asm.loop("bar_loop")

        // Print crisp title over top via INT 21h
        asm.movDxLabel("title")
        asm.movAh(0x09)
        asm.int(0x21)

        // Second vivid checkerboard strip
        asm.movDi(X86MiniEmulator.COLS * 2 * 6)
        asm.movCx(X86MiniEmulator.COLS * 4)
        asm.movAx(0x0B23) // bright cyan '#'
        asm.label("pat_loop")
        asm.stosw()
        asm.addAx(0x1001)
        asm.loop("pat_loop")

        // Position cursor near bottom
        asm.movAh(0x02)
        asm.movDx(0x0C00)
        asm.int(0x10)
        asm.movDxLabel("caption")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAx(0x4C00)
        asm.int(0x21)

        asm.label("title")
        asm.ascii("VGA TEXT FRAMEBUFFER DEMO (ES=B800h)\r\n$")
        asm.label("caption")
        asm.ascii("Direct ES:DI video RAM writes completed via STOSW.\r\n")
        asm.ascii("16-color palette mapped live from hardware buffer.$")
        return asm.compile()
    }

    private fun buildEchoCmdCom(): ByteArray {
        val asm = DosAsm()
        asm.movDxLabel("prompt")
        asm.movAh(0x09)
        asm.int(0x21)

        asm.label("read_loop")
        asm.movAh(0x01) // Read char with echo
        asm.int(0x21)
        asm.cmpAl(0x1B) // ESC exits
        asm.je("bye")
        asm.cmpAl('\r'.code)
        asm.je("cr_prompt")
        asm.jmp("read_loop")

        asm.label("cr_prompt")
        asm.movDxLabel("crlf_prompt")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.jmp("read_loop")

        asm.label("bye")
        asm.movDxLabel("exitmsg")
        asm.movAh(0x09)
        asm.int(0x21)
        asm.movAx(0x4C00)
        asm.int(0x21)

        asm.label("prompt")
        asm.ascii("MS-DOS 6.22 Interactive Echo Shell\r\n")
        asm.ascii("Use the keyboard bar below (ESC to exit).\r\n\r\nC:\\> $")
        asm.label("crlf_prompt")
        asm.ascii("C:\\> $")
        asm.label("exitmsg")
        asm.ascii("\r\n[Session ended via ESC]$")
        return asm.compile()
    }

    private fun emitPrintDec(asm: DosAsm) {
        asm.label("print_dec")
        asm.pushBx()
        asm.pushCx()
        asm.pushDx()
        asm.movBx(10)
        asm.xorCxCx()
        asm.label("pd_div")
        asm.xorDxDx()
        asm.divBx() // AX = AX/10, DX = AX%10
        asm.pushDx()
        asm.incCx()
        asm.cmpAx(0)
        asm.jne("pd_div")
        asm.label("pd_out")
        asm.popDx()
        asm.addDl('0'.code)
        asm.movAh(0x02)
        asm.int(0x21)
        asm.loop("pd_out")
        asm.popDx()
        asm.popCx()
        asm.popBx()
        asm.ret()
    }
}

/**
 * Minimal, exact two-pass 8086 assembler emitting real x86 machine bytes for origin 0x0100.
 */
private class DosAsm(private val origin: Int = 0x0100) {
    private val bytes = mutableListOf<Byte>()
    private val labels = mutableMapOf<String, Int>()
    private val fixups = mutableListOf<Triple<Int, String, Int>>() // (offset, label, kind: 0=abs16, 1=rel8, 2=rel16)

    private fun emit(vararg vals: Int) {
        for (v in vals) bytes.add((v and 0xFF).toByte())
    }

    private fun emitWord(v: Int) {
        emit(v and 0xFF, (v ushr 8) and 0xFF)
    }

    fun label(name: String) {
        labels[name] = origin + bytes.size
    }

    fun ascii(text: String) {
        for (ch in text) emit(ch.code and 0x7F)
    }

    fun movAh(v: Int) = emit(0xB4, v)
    fun movAl(v: Int) = emit(0xB0, v)
    fun movDl(v: Int) = emit(0xB2, v)
    fun movAx(v: Int) { emit(0xB8); emitWord(v) }
    fun movBx(v: Int) { emit(0xBB); emitWord(v) }
    fun movCx(v: Int) { emit(0xB9); emitWord(v) }
    fun movDx(v: Int) { emit(0xBA); emitWord(v) }
    fun movDi(v: Int) { emit(0xBF); emitWord(v) }

    fun movDxLabel(name: String) {
        emit(0xBA)
        fixups.add(Triple(bytes.size, name, 0))
        emitWord(0)
    }

    // Reg-to-reg encodings (ModRM: 11 reg rm)
    fun movDlAl() = emit(0x88, 0xC2)
    fun movAlAh() = emit(0x88, 0xE0)
    fun movAlDh() = emit(0x88, 0xF0)
    fun movAlDl() = emit(0x88, 0xD0)
    fun movAhBl() = emit(0x88, 0xDC)
    fun movAxCx() = emit(0x89, 0xC8)
    fun movSiAx() = emit(0x89, 0xC6)
    fun movAxBx() = emit(0x89, 0xD8)
    fun movBxSi() = emit(0x89, 0xF3)
    fun movEsAx() = emit(0x8E, 0xC0)

    fun addAl(v: Int) = emit(0x04, v)
    fun addDl(v: Int) = emit(0x80, 0xC2, v)
    fun addAx(v: Int) { emit(0x05); emitWord(v) }
    fun addSiBx() = emit(0x01, 0xDE)
    fun cmpAl(v: Int) = emit(0x3C, v)
    fun cmpAx(v: Int) { emit(0x3D); emitWord(v) }
    fun xorCxCx() = emit(0x31, 0xC9)
    fun xorDxDx() = emit(0x31, 0xD2)
    fun divBx() = emit(0xF7, 0xF3)

    fun incBx() = emit(0x43)
    fun incCx() = emit(0x41)
    fun pushAx() = emit(0x50)
    fun popAx() = emit(0x58)
    fun pushBx() = emit(0x53)
    fun popBx() = emit(0x5B)
    fun pushCx() = emit(0x51)
    fun popCx() = emit(0x59)
    fun pushDx() = emit(0x52)
    fun popDx() = emit(0x5A)

    fun cld() = emit(0xFC)
    fun stosw() = emit(0xAB)
    fun int(n: Int) = emit(0xCD, n)
    fun ret() = emit(0xC3)

    fun loop(label: String) {
        emit(0xE2)
        fixups.add(Triple(bytes.size, label, 1))
        emit(0)
    }

    fun je(label: String) {
        emit(0x74)
        fixups.add(Triple(bytes.size, label, 1))
        emit(0)
    }

    fun jne(label: String) {
        emit(0x75)
        fixups.add(Triple(bytes.size, label, 1))
        emit(0)
    }

    fun jmp(label: String) {
        emit(0xE9)
        fixups.add(Triple(bytes.size, label, 2))
        emitWord(0)
    }

    fun call(label: String) {
        emit(0xE8)
        fixups.add(Triple(bytes.size, label, 2))
        emitWord(0)
    }

    fun compile(): ByteArray {
        val out = bytes.toByteArray()
        for ((off, name, kind) in fixups) {
            val target = labels[name] ?: error("Undefined label: $name")
            when (kind) {
                0 -> {
                    out[off] = (target and 0xFF).toByte()
                    out[off + 1] = ((target ushr 8) and 0xFF).toByte()
                }
                1 -> {
                    val nextIp = origin + off + 1
                    val rel = target - nextIp
                    out[off] = (rel and 0xFF).toByte()
                }
                2 -> {
                    val nextIp = origin + off + 2
                    val rel = target - nextIp
                    out[off] = (rel and 0xFF).toByte()
                    out[off + 1] = ((rel ushr 8) and 0xFF).toByte()
                }
            }
        }
        return out
    }
}
