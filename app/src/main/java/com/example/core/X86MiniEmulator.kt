package com.example.core

import java.util.Calendar
import java.util.Locale

data class CpuRegisters(
    val ax: Int = 0,
    val bx: Int = 0,
    val cx: Int = 0,
    val dx: Int = 0,
    val si: Int = 0,
    val di: Int = 0,
    val sp: Int = 0xFFFE,
    val bp: Int = 0,
    val cs: Int = 0x0000,
    val ds: Int = 0x0000,
    val es: Int = 0x0000,
    val ss: Int = 0x0000,
    val ip: Int = 0x0100,
    val zf: Boolean = false,
    val cf: Boolean = false,
    val sf: Boolean = false,
    val of: Boolean = false
)

data class VgaCell(
    val ch: Char = ' ',
    val attr: Int = 0x07 // Light gray on black
) {
    val fgIndex: Int get() = attr and 0x0F
    val bgIndex: Int get() = (attr ushr 4) and 0x0F
}

data class EmulatorSnapshot(
    val registers: CpuRegisters,
    val vgaRows: List<List<VgaCell>>,
    val cursorCol: Int,
    val cursorRow: Int,
    val nextInstruction: String,
    val executedCount: Long,
    val halted: Boolean,
    val waitingForKey: Boolean,
    val exitCode: Int?,
    val statusMessage: String,
    val recentTrace: List<String>
)

/**
 * Real pure-Kotlin 8086 16-bit Real-Mode CPU & 80x25 VGA Text-Mode Emulator.
 * Executes genuine x86 opcodes (.COM / small single-segment MZ .EXE binaries).
 */
class X86MiniEmulator {
    companion object {
        const val COLS = 56 // Fits cleanly on compact mobile & tablets while preserving classic DOS proportions
        const val ROWS = 20
        const val MEM_SIZE = 65536
        const val COM_LOAD_OFFSET = 0x0100
        const val VGA_SEGMENT = 0xB800
    }

    private val memory = ByteArray(MEM_SIZE)
    private val vgaBuffer = Array(ROWS * COLS) { VgaCell(' ', 0x0A) }
    private val keyQueue = ArrayDeque<Char>()
    private val traceLog = ArrayDeque<String>()

    private var regs = CpuRegisters()
    private var cursorCol = 0
    private var cursorRow = 0
    private var currentAttr = 0x0A // Classic phosphor green default
    private var halted = true
    private var waitingForKey = false
    private var exitCode: Int? = null
    private var executedCount = 0L
    private var statusMessage = "Idle — select a 16-bit DOS binary to load"
    private var programStart = COM_LOAD_OFFSET
    private var programEnd = COM_LOAD_OFFSET

    fun loadProgram(bytes: ByteArray, isMz: Boolean = false, title: String = "PROGRAM.COM") {
        memory.fill(0)
        vgaBuffer.fill(VgaCell(' ', 0x07))
        keyQueue.clear()
        traceLog.clear()
        cursorCol = 0
        cursorRow = 0
        currentAttr = 0x0A
        executedCount = 0L
        exitCode = null
        waitingForKey = false
        halted = false

        // Initialize DOS PSP (Program Segment Prefix) at 0000:0000
        memory[0] = 0xCD.toByte() // INT 20h
        memory[1] = 0x20.toByte()

        if (isMz && bytes.size >= 0x20 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x5A.toByte()) {
            val headerParas = readWordRaw(bytes, 0x08)
            val headerSize = (headerParas * 16).coerceAtMost(bytes.size)
            val initSp = readWordRaw(bytes, 0x10).takeIf { it != 0 } ?: 0xFFFE
            val initIp = readWordRaw(bytes, 0x14)
            val copyLen = minOf(bytes.size - headerSize, MEM_SIZE - COM_LOAD_OFFSET)
            if (copyLen > 0) {
                System.arraycopy(bytes, headerSize, memory, COM_LOAD_OFFSET, copyLen)
            }
            programStart = COM_LOAD_OFFSET
            programEnd = COM_LOAD_OFFSET + copyLen
            regs = CpuRegisters(
                ip = (COM_LOAD_OFFSET + initIp) and 0xFFFF,
                sp = initSp and 0xFFFF
            )
        } else {
            val copyLen = minOf(bytes.size, MEM_SIZE - COM_LOAD_OFFSET)
            if (copyLen > 0) {
                System.arraycopy(bytes, 0, memory, COM_LOAD_OFFSET, copyLen)
            }
            programStart = COM_LOAD_OFFSET
            programEnd = COM_LOAD_OFFSET + copyLen
            regs = CpuRegisters(ip = COM_LOAD_OFFSET, sp = 0xFFFE)
        }

        // Push 0x0000 return address so RET jumps to PSP INT 20h
        pushWord(0x0000)
        statusMessage = "Loaded $title (${bytes.size} bytes) @ 0000:${hex16(regs.ip)}"
    }

    fun pushKey(ch: Char) {
        keyQueue.addLast(ch)
        if (waitingForKey) {
            waitingForKey = false
            statusMessage = "Running"
        }
    }

    fun step(maxSteps: Int = 1): EmulatorSnapshot {
        repeat(maxSteps) {
            if (halted || waitingForKey) return@repeat
            executeOne()
        }
        return snapshot()
    }

    private fun executeOne() {
        val startIp = regs.ip and 0xFFFF
        var esOverride = false
        var op = fetchByte()
        if (op == 0x26) { // ES: segment override prefix
            esOverride = true
            op = fetchByte()
        }

        val disasm = describeOpcode(startIp, op, esOverride)
        if (traceLog.size >= 14) traceLog.removeFirst()
        traceLog.addLast("${hex16(startIp)}: $disasm")
        executedCount++

        when (op) {
            0x90 -> { /* NOP */ }
            0xFC -> { /* CLD (clear direction flag, ascending default) */ }
            0xF4 -> {
                halted = true
                statusMessage = "HLT reached at ${hex16(startIp)}"
            }
            // MOV r8, imm8
            in 0xB0..0xB7 -> setReg8(op - 0xB0, fetchByte())
            // MOV r16, imm16
            in 0xB8..0xBF -> setReg16(op - 0xB8, fetchWord())
            // INC r16
            in 0x40..0x47 -> {
                val r = op - 0x40
                val res = (getReg16(r) + 1) and 0xFFFF
                setReg16(r, res)
                updateFlags16(res)
            }
            // DEC r16
            in 0x48..0x4F -> {
                val r = op - 0x48
                val res = (getReg16(r) - 1) and 0xFFFF
                setReg16(r, res)
                updateFlags16(res)
            }
            // PUSH r16
            in 0x50..0x57 -> pushWord(getReg16(op - 0x50))
            // POP r16
            in 0x58..0x5F -> setReg16(op - 0x58, popWord())
            // MOV r/m8, r8
            0x88 -> {
                val modrm = fetchByte()
                val val8 = getReg8((modrm ushr 3) and 7)
                writeRm8(modrm, val8, esOverride)
            }
            // MOV r/m16, r16
            0x89 -> {
                val modrm = fetchByte()
                val val16 = getReg16((modrm ushr 3) and 7)
                writeRm16(modrm, val16, esOverride)
            }
            // MOV r8, r/m8
            0x8A -> {
                val modrm = fetchByte()
                val v = readRm8(modrm, esOverride)
                setReg8((modrm ushr 3) and 7, v)
            }
            // MOV r16, r/m16
            0x8B -> {
                val modrm = fetchByte()
                val v = readRm16(modrm, esOverride)
                setReg16((modrm ushr 3) and 7, v)
            }
            // MOV Sreg, r/m16
            0x8E -> {
                val modrm = fetchByte()
                val sreg = (modrm ushr 3) and 3
                val v = readRm16(modrm, false)
                regs = when (sreg) {
                    0 -> regs.copy(es = v)
                    2 -> regs.copy(ss = v)
                    3 -> regs.copy(ds = v)
                    else -> regs
                }
            }
            // ADD AL, imm8 / AX, imm16
            0x04 -> {
                val r = add8(getReg8(0), fetchByte())
                setReg8(0, r)
            }
            0x05 -> {
                val r = add16(regs.ax, fetchWord())
                regs = regs.copy(ax = r)
            }
            // SUB AL, imm8 / AX, imm16
            0x2C -> {
                val r = sub8(getReg8(0), fetchByte())
                setReg8(0, r)
            }
            0x2D -> {
                val r = sub16(regs.ax, fetchWord())
                regs = regs.copy(ax = r)
            }
            // CMP AL, imm8 / AX, imm16
            0x3C -> sub8(getReg8(0), fetchByte())
            0x3D -> sub16(regs.ax, fetchWord())
            // ADD r/m16, r16 / r16, r/m16
            0x01 -> {
                val modrm = fetchByte()
                val res = add16(readRm16(modrm, esOverride), getReg16((modrm ushr 3) and 7))
                writeRm16(modrm, res, esOverride)
            }
            0x03 -> {
                val modrm = fetchByte()
                val dst = (modrm ushr 3) and 7
                setReg16(dst, add16(getReg16(dst), readRm16(modrm, esOverride)))
            }
            // SUB r/m16, r16 / r16, r/m16
            0x29 -> {
                val modrm = fetchByte()
                val res = sub16(readRm16(modrm, esOverride), getReg16((modrm ushr 3) and 7))
                writeRm16(modrm, res, esOverride)
            }
            0x2B -> {
                val modrm = fetchByte()
                val dst = (modrm ushr 3) and 7
                setReg16(dst, sub16(getReg16(dst), readRm16(modrm, esOverride)))
            }
            // XOR r/m16, r16 / r16, r/m16
            0x31 -> {
                val modrm = fetchByte()
                val res = (readRm16(modrm, esOverride) xor getReg16((modrm ushr 3) and 7)) and 0xFFFF
                regs = regs.copy(cf = false, of = false)
                updateFlags16(res)
                writeRm16(modrm, res, esOverride)
            }
            0x33 -> {
                val modrm = fetchByte()
                val dst = (modrm ushr 3) and 7
                val res = (getReg16(dst) xor readRm16(modrm, esOverride)) and 0xFFFF
                regs = regs.copy(cf = false, of = false)
                updateFlags16(res)
                setReg16(dst, res)
            }
            // CMP r/m16, r16 / r16, r/m16
            0x39 -> {
                val modrm = fetchByte()
                sub16(readRm16(modrm, esOverride), getReg16((modrm ushr 3) and 7))
            }
            0x3B -> {
                val modrm = fetchByte()
                sub16(getReg16((modrm ushr 3) and 7), readRm16(modrm, esOverride))
            }
            // ALU r/m8, imm8
            0x80 -> {
                val modrm = fetchByte()
                val imm = fetchByte()
                val opExt = (modrm ushr 3) and 7
                val lhs = readRm8(modrm, esOverride)
                val res = when (opExt) {
                    0 -> add8(lhs, imm)
                    1 -> (lhs or imm).also { updateFlags8(it) }
                    4 -> (lhs and imm).also { updateFlags8(it) }
                    5 -> sub8(lhs, imm)
                    6 -> (lhs xor imm).also { updateFlags8(it) }
                    7 -> { sub8(lhs, imm); lhs }
                    else -> lhs
                }
                if (opExt != 7) writeRm8(modrm, res, esOverride)
            }
            // ALU r/m16, imm16 / imm8 sign-ext
            0x81, 0x83 -> {
                val modrm = fetchByte()
                val imm = if (op == 0x81) fetchWord() else {
                    val b = fetchByte()
                    if (b >= 128) (b or 0xFF00) else b
                }
                val opExt = (modrm ushr 3) and 7
                val lhs = readRm16(modrm, esOverride)
                val res = when (opExt) {
                    0 -> add16(lhs, imm)
                    1 -> (lhs or imm).also { updateFlags16(it) }
                    4 -> (lhs and imm).also { updateFlags16(it) }
                    5 -> sub16(lhs, imm)
                    6 -> (lhs xor imm).also { updateFlags16(it) }
                    7 -> { sub16(lhs, imm); lhs }
                    else -> lhs
                }
                if (opExt != 7) writeRm16(modrm, res, esOverride)
            }
            // MUL / DIV r16
            0xF7 -> {
                val modrm = fetchByte()
                val opExt = (modrm ushr 3) and 7
                val operand = readRm16(modrm, esOverride)
                when (opExt) {
                    4 -> { // MUL r16
                        val prod = regs.ax.toLong() * operand.toLong()
                        regs = regs.copy(ax = (prod and 0xFFFF).toInt(), dx = ((prod ushr 16) and 0xFFFF).toInt())
                    }
                    6 -> { // DIV r16
                        if (operand != 0) {
                            val dividend = ((regs.dx.toLong() and 0xFFFF) shl 16) or (regs.ax.toLong() and 0xFFFF)
                            val q = (dividend / operand.toLong()).toInt() and 0xFFFF
                            val r = (dividend % operand.toLong()).toInt() and 0xFFFF
                            regs = regs.copy(ax = q, dx = r)
                        } else {
                            halted = true
                            statusMessage = "Divide by zero exception (#DE)"
                        }
                    }
                }
            }
            // STOSB / STOSW / LODSB
            0xAA -> {
                writeMem8(regs.es, regs.di, getReg8(0))
                regs = regs.copy(di = (regs.di + 1) and 0xFFFF)
            }
            0xAB -> {
                writeMem16(regs.es, regs.di, regs.ax)
                regs = regs.copy(di = (regs.di + 2) and 0xFFFF)
            }
            0xAC -> {
                setReg8(0, readMem8(regs.ds, regs.si))
                regs = regs.copy(si = (regs.si + 1) and 0xFFFF)
            }
            // LOOP rel8
            0xE2 -> {
                val rel = fetchByte().toByte().toInt()
                val nextCx = (regs.cx - 1) and 0xFFFF
                regs = regs.copy(cx = nextCx)
                if (nextCx != 0) {
                    regs = regs.copy(ip = (regs.ip + rel) and 0xFFFF)
                }
            }
            // CALL rel16
            0xE8 -> {
                val rel = fetchWord().toShort().toInt()
                pushWord(regs.ip)
                regs = regs.copy(ip = (regs.ip + rel) and 0xFFFF)
            }
            // RET
            0xC3 -> {
                val retIp = popWord()
                regs = regs.copy(ip = retIp)
            }
            // JMP rel16 / rel8
            0xE9 -> {
                val rel = fetchWord().toShort().toInt()
                regs = regs.copy(ip = (regs.ip + rel) and 0xFFFF)
            }
            0xEB -> {
                val rel = fetchByte().toByte().toInt()
                regs = regs.copy(ip = (regs.ip + rel) and 0xFFFF)
            }
            // Conditional Jumps
            0x72 -> jumpIf(regs.cf)
            0x73 -> jumpIf(!regs.cf)
            0x74 -> jumpIf(regs.zf)
            0x75 -> jumpIf(!regs.zf)
            0x76 -> jumpIf(regs.cf || regs.zf)
            0x77 -> jumpIf(!regs.cf && !regs.zf)
            0x78 -> jumpIf(regs.sf)
            0x79 -> jumpIf(!regs.sf)
            0x7C -> jumpIf(regs.sf != regs.of)
            0x7D -> jumpIf(regs.sf == regs.of)
            0x7E -> jumpIf(regs.zf || (regs.sf != regs.of))
            0x7F -> jumpIf(!regs.zf && (regs.sf == regs.of))
            // INT imm8
            0xCD -> handleInterrupt(fetchByte())
            else -> {
                // Unknown opcode stops gracefully with transparent diagnostic
                halted = true
                statusMessage = "Unsupported opcode 0x${op.toString(16).uppercase(Locale.ROOT)} @ ${hex16(startIp)}"
            }
        }
    }

    private fun handleInterrupt(intNum: Int) {
        when (intNum) {
            0x10 -> { // BIOS Video Services
                when ((regs.ax ushr 8) and 0xFF) {
                    0x00 -> { // Set mode / clear screen
                        vgaBuffer.fill(VgaCell(' ', 0x07))
                        cursorCol = 0; cursorRow = 0
                    }
                    0x02 -> { // Set cursor DH=row, DL=col
                        cursorRow = ((regs.dx ushr 8) and 0xFF).coerceIn(0, ROWS - 1)
                        cursorCol = (regs.dx and 0xFF).coerceIn(0, COLS - 1)
                    }
                    0x09 -> { // Write char AL with attribute BL
                        val ch = (regs.ax and 0xFF).toChar()
                        val attr = regs.bx and 0xFF
                        val count = regs.cx.coerceIn(1, COLS)
                        repeat(count) { putChar(ch, attr) }
                    }
                    0x0E -> { // Teletype output AL
                        putChar((regs.ax and 0xFF).toChar(), currentAttr)
                    }
                }
            }
            0x16 -> { // BIOS Keyboard
                when ((regs.ax ushr 8) and 0xFF) {
                    0x00 -> {
                        if (keyQueue.isEmpty()) {
                            // Rewind IP so INT 16h re-executes once key arrives
                            regs = regs.copy(ip = (regs.ip - 2) and 0xFFFF)
                            waitingForKey = true
                            statusMessage = "Waiting for keyboard input..."
                        } else {
                            val ch = keyQueue.removeFirst()
                            setReg8(0, ch.code and 0xFF)
                        }
                    }
                    0x01 -> {
                        val hasKey = keyQueue.isNotEmpty()
                        regs = regs.copy(zf = !hasKey)
                        if (hasKey) setReg8(0, keyQueue.first().code and 0xFF)
                    }
                }
            }
            0x20 -> {
                halted = true
                exitCode = 0
                statusMessage = "Terminated via INT 20h (code 0)"
            }
            0x21 -> { // MS-DOS Services
                when ((regs.ax ushr 8) and 0xFF) {
                    0x01 -> { // Read char with echo
                        if (keyQueue.isEmpty()) {
                            regs = regs.copy(ip = (regs.ip - 2) and 0xFFFF)
                            waitingForKey = true
                            statusMessage = "Waiting for DOS input..."
                        } else {
                            val ch = keyQueue.removeFirst()
                            setReg8(0, ch.code and 0xFF)
                            if (ch == '\r' || ch == '\n') {
                                putChar('\r', currentAttr)
                                putChar('\n', currentAttr)
                            } else {
                                putChar(ch, currentAttr)
                            }
                        }
                    }
                    0x02 -> putChar((regs.dx and 0xFF).toChar(), currentAttr)
                    0x09 -> { // Print '$'-terminated string at DS:DX
                        var ptr = regs.dx and 0xFFFF
                        var guard = 0
                        while (guard < 2048) {
                            val b = readMem8(regs.ds, ptr)
                            val ch = b.toChar()
                            if (ch == '$') break
                            putChar(ch, currentAttr)
                            ptr = (ptr + 1) and 0xFFFF
                            guard++
                        }
                    }
                    0x2A -> { // Get system date
                        val cal = Calendar.getInstance()
                        regs = regs.copy(
                            cx = cal.get(Calendar.YEAR),
                            dx = ((cal.get(Calendar.MONTH) + 1) shl 8) or cal.get(Calendar.DAY_OF_MONTH)
                        )
                    }
                    0x2C -> { // Get system time
                        val cal = Calendar.getInstance()
                        regs = regs.copy(
                            cx = (cal.get(Calendar.HOUR_OF_DAY) shl 8) or cal.get(Calendar.MINUTE),
                            dx = (cal.get(Calendar.SECOND) shl 8)
                        )
                    }
                    0x30 -> { // Get DOS version -> 6.22
                        regs = regs.copy(ax = (22 shl 8) or 6)
                    }
                    0x4C -> { // Exit with AL
                        halted = true
                        exitCode = regs.ax and 0xFF
                        statusMessage = "Exited cleanly (code ${regs.ax and 0xFF})"
                    }
                }
            }
            else -> {
                halted = true
                statusMessage = "Unhandled INT 0x${intNum.toString(16).uppercase(Locale.ROOT)}"
            }
        }
    }

    private fun putChar(ch: Char, attr: Int) {
        when (ch) {
            '\r' -> cursorCol = 0
            '\n' -> newline()
            '\b' -> {
                if (cursorCol > 0) {
                    cursorCol--
                    vgaBuffer[cursorRow * COLS + cursorCol] = VgaCell(' ', attr)
                }
            }
            else -> {
                if (cursorCol >= COLS) newline()
                vgaBuffer[cursorRow * COLS + cursorCol] = VgaCell(ch, attr)
                cursorCol++
            }
        }
    }

    private fun newline() {
        cursorCol = 0
        if (cursorRow < ROWS - 1) {
            cursorRow++
        } else {
            // Scroll up 1 row
            for (r in 1 until ROWS) {
                System.arraycopy(vgaBuffer, r * COLS, vgaBuffer, (r - 1) * COLS, COLS)
            }
            for (c in 0 until COLS) {
                vgaBuffer[(ROWS - 1) * COLS + c] = VgaCell(' ', 0x07)
            }
        }
    }

    private fun jumpIf(cond: Boolean) {
        val rel = fetchByte().toByte().toInt()
        if (cond) regs = regs.copy(ip = (regs.ip + rel) and 0xFFFF)
    }

    private fun fetchByte(): Int {
        val b = memory[regs.ip and 0xFFFF].toInt() and 0xFF
        regs = regs.copy(ip = (regs.ip + 1) and 0xFFFF)
        return b
    }

    private fun fetchWord(): Int {
        val lo = fetchByte()
        val hi = fetchByte()
        return (hi shl 8) or lo
    }

    private fun pushWord(v: Int) {
        val nextSp = (regs.sp - 2) and 0xFFFF
        memory[nextSp] = (v and 0xFF).toByte()
        memory[(nextSp + 1) and 0xFFFF] = ((v ushr 8) and 0xFF).toByte()
        regs = regs.copy(sp = nextSp)
    }

    private fun popWord(): Int {
        val sp = regs.sp and 0xFFFF
        val lo = memory[sp].toInt() and 0xFF
        val hi = memory[(sp + 1) and 0xFFFF].toInt() and 0xFF
        regs = regs.copy(sp = (sp + 2) and 0xFFFF)
        return (hi shl 8) or lo
    }

    private fun readMem8(seg: Int, off: Int): Int {
        if (seg == VGA_SEGMENT) {
            val cellIdx = (off and 0xFFFF) / 2
            if (cellIdx in vgaBuffer.indices) {
                val cell = vgaBuffer[cellIdx]
                return if (off % 2 == 0) cell.ch.code and 0xFF else cell.attr
            }
            return 0
        }
        return memory[off and 0xFFFF].toInt() and 0xFF
    }

    private fun writeMem8(seg: Int, off: Int, value: Int) {
        if (seg == VGA_SEGMENT) {
            val cellIdx = (off and 0xFFFF) / 2
            if (cellIdx in vgaBuffer.indices) {
                val old = vgaBuffer[cellIdx]
                vgaBuffer[cellIdx] = if (off % 2 == 0) {
                    old.copy(ch = (value and 0xFF).toChar())
                } else {
                    old.copy(attr = value and 0xFF)
                }
            }
            return
        }
        memory[off and 0xFFFF] = (value and 0xFF).toByte()
    }

    private fun readMem16(seg: Int, off: Int): Int {
        return readMem8(seg, off) or (readMem8(seg, (off + 1) and 0xFFFF) shl 8)
    }

    private fun writeMem16(seg: Int, off: Int, value: Int) {
        writeMem8(seg, off, value and 0xFF)
        writeMem8(seg, (off + 1) and 0xFFFF, (value ushr 8) and 0xFF)
    }

    private fun resolveEa(modrm: Int): Int {
        val mod = (modrm ushr 6) and 3
        val rm = modrm and 7
        val base = when (rm) {
            0 -> regs.bx + regs.si
            1 -> regs.bx + regs.di
            2 -> regs.bp + regs.si
            3 -> regs.bp + regs.di
            4 -> regs.si
            5 -> regs.di
            6 -> if (mod == 0) fetchWord() else regs.bp
            else -> regs.bx
        }
        val disp = when (mod) {
            1 -> fetchByte().toByte().toInt()
            2 -> fetchWord().toShort().toInt()
            else -> 0
        }
        return (base + disp) and 0xFFFF
    }

    private fun readRm8(modrm: Int, esOverride: Boolean): Int {
        val mod = (modrm ushr 6) and 3
        return if (mod == 3) getReg8(modrm and 7)
        else readMem8(if (esOverride) regs.es else regs.ds, resolveEa(modrm))
    }

    private fun writeRm8(modrm: Int, v: Int, esOverride: Boolean) {
        val mod = (modrm ushr 6) and 3
        if (mod == 3) setReg8(modrm and 7, v)
        else writeMem8(if (esOverride) regs.es else regs.ds, resolveEa(modrm), v)
    }

    private fun readRm16(modrm: Int, esOverride: Boolean): Int {
        val mod = (modrm ushr 6) and 3
        return if (mod == 3) getReg16(modrm and 7)
        else readMem16(if (esOverride) regs.es else regs.ds, resolveEa(modrm))
    }

    private fun writeRm16(modrm: Int, v: Int, esOverride: Boolean) {
        val mod = (modrm ushr 6) and 3
        if (mod == 3) setReg16(modrm and 7, v)
        else writeMem16(if (esOverride) regs.es else regs.ds, resolveEa(modrm), v)
    }

    private fun getReg8(idx: Int): Int = when (idx) {
        0 -> regs.ax and 0xFF
        1 -> regs.cx and 0xFF
        2 -> regs.dx and 0xFF
        3 -> regs.bx and 0xFF
        4 -> (regs.ax ushr 8) and 0xFF
        5 -> (regs.cx ushr 8) and 0xFF
        6 -> (regs.dx ushr 8) and 0xFF
        else -> (regs.bx ushr 8) and 0xFF
    }

    private fun setReg8(idx: Int, v: Int) {
        val b = v and 0xFF
        regs = when (idx) {
            0 -> regs.copy(ax = (regs.ax and 0xFF00) or b)
            1 -> regs.copy(cx = (regs.cx and 0xFF00) or b)
            2 -> regs.copy(dx = (regs.dx and 0xFF00) or b)
            3 -> regs.copy(bx = (regs.bx and 0xFF00) or b)
            4 -> regs.copy(ax = (regs.ax and 0x00FF) or (b shl 8))
            5 -> regs.copy(cx = (regs.cx and 0x00FF) or (b shl 8))
            6 -> regs.copy(dx = (regs.dx and 0x00FF) or (b shl 8))
            else -> regs.copy(bx = (regs.bx and 0x00FF) or (b shl 8))
        }
    }

    private fun getReg16(idx: Int): Int = when (idx) {
        0 -> regs.ax
        1 -> regs.cx
        2 -> regs.dx
        3 -> regs.bx
        4 -> regs.sp
        5 -> regs.bp
        6 -> regs.si
        else -> regs.di
    }

    private fun setReg16(idx: Int, v: Int) {
        val w = v and 0xFFFF
        regs = when (idx) {
            0 -> regs.copy(ax = w)
            1 -> regs.copy(cx = w)
            2 -> regs.copy(dx = w)
            3 -> regs.copy(bx = w)
            4 -> regs.copy(sp = w)
            5 -> regs.copy(bp = w)
            6 -> regs.copy(si = w)
            else -> regs.copy(di = w)
        }
    }

    private fun add8(a: Int, b: Int): Int {
        val r = a + b
        regs = regs.copy(cf = r > 0xFF, zf = (r and 0xFF) == 0, sf = (r and 0x80) != 0)
        return r and 0xFF
    }

    private fun sub8(a: Int, b: Int): Int {
        val r = a - b
        regs = regs.copy(cf = a < b, zf = (r and 0xFF) == 0, sf = (r and 0x80) != 0)
        return r and 0xFF
    }

    private fun add16(a: Int, b: Int): Int {
        val r = a + b
        regs = regs.copy(cf = r > 0xFFFF, zf = (r and 0xFFFF) == 0, sf = (r and 0x8000) != 0)
        return r and 0xFFFF
    }

    private fun sub16(a: Int, b: Int): Int {
        val r = a - b
        regs = regs.copy(cf = a < b, zf = (r and 0xFFFF) == 0, sf = (r and 0x8000) != 0)
        return r and 0xFFFF
    }

    private fun updateFlags8(v: Int) {
        regs = regs.copy(zf = (v and 0xFF) == 0, sf = (v and 0x80) != 0)
    }

    private fun updateFlags16(v: Int) {
        regs = regs.copy(zf = (v and 0xFFFF) == 0, sf = (v and 0x8000) != 0)
    }

    private fun readWordRaw(bytes: ByteArray, offset: Int): Int {
        if (offset + 1 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun describeOpcode(ip: Int, op: Int, esOverride: Boolean): String {
        val r8Names = arrayOf("AL", "CL", "DL", "BL", "AH", "CH", "DH", "BH")
        val r16Names = arrayOf("AX", "CX", "DX", "BX", "SP", "BP", "SI", "DI")
        val prefix = if (esOverride) "ES: " else ""
        val next = (ip + if (esOverride) 2 else 1) and 0xFFFF
        val b1 = memory[next].toInt() and 0xFF
        val b2 = memory[(next + 1) and 0xFFFF].toInt() and 0xFF
        val w = (b2 shl 8) or b1
        return prefix + when (op) {
            0x90 -> "NOP"
            0xFC -> "CLD"
            0xF4 -> "HLT"
            in 0xB0..0xB7 -> "MOV ${r8Names[op - 0xB0]}, 0x${b1.toString(16).uppercase(Locale.ROOT).padStart(2, '0')}"
            in 0xB8..0xBF -> "MOV ${r16Names[op - 0xB8]}, 0x${hex16(w)}"
            in 0x40..0x47 -> "INC ${r16Names[op - 0x40]}"
            in 0x48..0x4F -> "DEC ${r16Names[op - 0x48]}"
            in 0x50..0x57 -> "PUSH ${r16Names[op - 0x50]}"
            in 0x58..0x5F -> "POP ${r16Names[op - 0x58]}"
            0xCD -> "INT 0x${b1.toString(16).uppercase(Locale.ROOT).padStart(2, '0')}"
            0xE2 -> "LOOP ${hex16((next + 1 + b1.toByte().toInt()) and 0xFFFF)}"
            0xE8 -> "CALL ${hex16((next + 2 + w.toShort().toInt()) and 0xFFFF)}"
            0xC3 -> "RET"
            0xE9 -> "JMP ${hex16((next + 2 + w.toShort().toInt()) and 0xFFFF)}"
            0xEB -> "JMP ${hex16((next + 1 + b1.toByte().toInt()) and 0xFFFF)}"
            0x74 -> "JZ ${hex16((next + 1 + b1.toByte().toInt()) and 0xFFFF)}"
            0x75 -> "JNZ ${hex16((next + 1 + b1.toByte().toInt()) and 0xFFFF)}"
            0xAA -> "STOSB"
            0xAB -> "STOSW"
            0xAC -> "LODSB"
            0x8E -> "MOV SREG, r16"
            0x89, 0x8B -> "MOV r16, r/m16"
            0x88, 0x8A -> "MOV r8, r/m8"
            0x01, 0x03 -> "ADD r16, r/m16"
            0x29, 0x2B -> "SUB r16, r/m16"
            0x31, 0x33 -> "XOR r16, r/m16"
            0x39, 0x3B -> "CMP r16, r/m16"
            0x3C -> "CMP AL, 0x${b1.toString(16).uppercase(Locale.ROOT)}"
            0x3D -> "CMP AX, 0x${hex16(w)}"
            0x04 -> "ADD AL, 0x${b1.toString(16).uppercase(Locale.ROOT)}"
            0x05 -> "ADD AX, 0x${hex16(w)}"
            0x2C -> "SUB AL, 0x${b1.toString(16).uppercase(Locale.ROOT)}"
            0xF7 -> "MUL/DIV r16"
            else -> "DB 0x${op.toString(16).uppercase(Locale.ROOT).padStart(2, '0')}"
        }
    }

    fun snapshot(): EmulatorSnapshot {
        val rows = List(ROWS) { r ->
            val start = r * COLS
            vgaBuffer.copyOfRange(start, start + COLS).toList()
        }
        val nextIp = regs.ip and 0xFFFF
        val nextOp = memory[nextIp].toInt() and 0xFF
        val nextInstr = if (halted) "HALTED" else describeOpcode(nextIp, nextOp, nextOp == 0x26)
        return EmulatorSnapshot(
            registers = regs,
            vgaRows = rows,
            cursorCol = cursorCol,
            cursorRow = cursorRow,
            nextInstruction = nextInstr,
            executedCount = executedCount,
            halted = halted,
            waitingForKey = waitingForKey,
            exitCode = exitCode,
            statusMessage = statusMessage,
            recentTrace = traceLog.toList().asReversed()
        )
    }

    fun hex16(value: Int): String =
        (value and 0xFFFF).toString(16).uppercase(Locale.ROOT).padStart(4, '0')
}
