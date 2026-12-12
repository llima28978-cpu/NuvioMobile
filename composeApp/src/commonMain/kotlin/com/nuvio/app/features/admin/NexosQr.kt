package com.nuvio.app.features.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/** Gerador de QR Code (modo byte, correção M, máscara 0). Sem dependências externas. */
internal object NexosQr {
    private val ECC = intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28)
    private val BLK = intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49)

    private fun raw(v: Int): Int {
        var r = (16 * v + 128) * v + 64
        if (v >= 2) {
            val n = v / 7 + 2
            r -= (25 * n - 10) * n - 55
            if (v >= 7) r -= 36
        }
        return r
    }

    private fun mul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun divisor(d: Int): IntArray {
        val r = IntArray(d)
        r[d - 1] = 1
        var root = 1
        repeat(d) {
            for (j in 0 until d) {
                r[j] = mul(r[j], root)
                if (j + 1 < d) r[j] = r[j] xor r[j + 1]
            }
            root = mul(root, 2)
        }
        return r
    }

    private fun remainder(data: IntArray, div: IntArray): IntArray {
        val r = IntArray(div.size)
        for (b in data) {
            val f = b xor r[0]
            for (i in 0 until r.size - 1) r[i] = r[i + 1]
            r[r.size - 1] = 0
            for (i in div.indices) r[i] = r[i] xor mul(div[i], f)
        }
        return r
    }

    fun encode(text: String): Array<BooleanArray> {
        val data = text.encodeToByteArray().map { it.toInt() and 0xFF }
        var v = 1
        var cap = 0
        var cc = 8
        while (true) {
            if (v > 40) error("texto grande demais")
            cap = raw(v) / 8 - ECC[v] * BLK[v]
            cc = if (v <= 9) 8 else 16
            if (4 + cc + 8 * data.size <= cap * 8) break
            v++
        }
        val bits = ArrayList<Int>()
        fun put(value: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((value ushr i) and 1) }
        put(4, 4)
        put(data.size, cc)
        for (b in data) put(b, 8)
        put(0, minOf(4, cap * 8 - bits.size))
        while (bits.size % 8 != 0) bits.add(0)
        val cw = ArrayList<Int>()
        var i0 = 0
        while (i0 < bits.size) {
            var s = 0
            for (j in 0 until 8) s = s or (bits[i0 + j] shl (7 - j))
            cw.add(s)
            i0 += 8
        }
        var pad = 0xEC
        while (cw.size < cap) { cw.add(pad); pad = pad xor 0xEC xor 0x11 }

        val nb = BLK[v]
        val el = ECC[v]
        val rc = raw(v) / 8
        val ns = nb - rc % nb
        val sl = rc / nb
        val div = divisor(el)
        val blocks = ArrayList<IntArray>()
        var k = 0
        for (i in 0 until nb) {
            val dl = sl - el + (if (i < ns) 0 else 1)
            val dat = cw.subList(k, k + dl).toIntArray()
            k += dl
            val e = remainder(dat, div)
            // todos os blocos ficam com sl + 1 bytes; nos curtos, a posição sl - el é um buraco (0)
            val block = IntArray(sl + 1)
            for (x in 0 until dl) block[x] = dat[x]
            for (x in 0 until el) block[sl + 1 - el + x] = e[x]
            blocks.add(block)
        }
        val out = ArrayList<Int>()
        for (i in 0..sl) {
            for (j in blocks.indices) {
                if (i != sl - el || j >= ns) out.add(blocks[j][i])
            }
        }

        val size = v * 4 + 17
        val mod = Array(size) { BooleanArray(size) }
        val fn = Array(size) { BooleanArray(size) }
        fun sf(x: Int, y: Int, d: Boolean) { mod[y][x] = d; fn[y][x] = true }
        for (i in 0 until size) { sf(6, i, i % 2 == 0); sf(i, 6, i % 2 == 0) }
        val centers = listOf(3 to 3, size - 4 to 3, 3 to size - 4)
        for ((cx, cy) in centers) {
            for (dy in -4..4) for (dx in -4..4) {
                val d = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) sf(x, y, d != 2 && d != 4)
            }
        }
        if (v > 1) {
            val n = v / 7 + 2
            val step = if (v == 32) 26 else (v * 4 + n * 2 + 1) / (n * 2 - 2) * 2
            val pos = ArrayList<Int>()
            var p = size - 7
            while (p > 6) { pos.add(p); p -= step }
            pos.add(6)
            pos.reverse()
            for (i in 0 until n) for (j in 0 until n) {
                if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) {
                    sf(pos[i] + dx, pos[j] + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
                }
            }
        }
        fun fmt(mask: Int) {
            val d = mask
            var r = d
            repeat(10) { r = (r shl 1) xor ((r ushr 9) * 0x537) }
            val b = ((d shl 10) or r) xor 0x5412
            fun g(i: Int) = ((b ushr i) and 1) == 1
            for (i in 0..5) sf(8, i, g(i))
            sf(8, 7, g(6)); sf(8, 8, g(7)); sf(7, 8, g(8))
            for (i in 9..14) sf(14 - i, 8, g(i))
            for (i in 0..7) sf(size - 1 - i, 8, g(i))
            for (i in 8..14) sf(8, size - 15 + i, g(i))
            sf(8, size - 8, true)
        }
        fmt(0)
        if (v >= 7) {
            var r = v
            repeat(12) { r = (r shl 1) xor ((r ushr 11) * 0x1F25) }
            val b = (v shl 12) or r
            for (i in 0 until 18) {
                val bit = ((b ushr i) and 1) == 1
                val a = size - 11 + i % 3
                val c = i / 3
                sf(a, c, bit); sf(c, a, bit)
            }
        }
        var idx = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) for (j in 0..1) {
                val x = right - j
                val up = ((right + 1) and 2) == 0
                val y = if (up) size - 1 - vert else vert
                if (!fn[y][x] && idx < out.size * 8) {
                    mod[y][x] = ((out[idx shr 3] ushr (7 - (idx and 7))) and 1) == 1
                    idx++
                }
            }
            right -= 2
        }
        for (y in 0 until size) for (x in 0 until size) {
            if (!fn[y][x] && (x + y) % 2 == 0) mod[y][x] = !mod[y][x]
        }
        fmt(0)
        return mod
    }
}

@Composable
internal fun NexosQrView(modules: Array<BooleanArray>, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f).background(Color.White)) {
        val n = modules.size + 8
        val cell = size.width / n
        for (y in modules.indices) for (x in modules.indices) {
            if (modules[y][x]) {
                drawRect(Color.Black, Offset((x + 4) * cell, (y + 4) * cell), Size(cell + 0.6f, cell + 0.6f))
            }
        }
    }
}

/** Monta o "Pix copia e cola" (BR Code estático). Valor opcional; txid só letras e números. */
internal object NexosPix {
    private fun f(id: String, v: String) = id + v.length.toString().padStart(2, '0') + v

    private fun crc(s: String): String {
        var c = 0xFFFF
        for (b in s.encodeToByteArray()) {
            c = c xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { c = if ((c and 0x8000) != 0) (c shl 1) xor 0x1021 else c shl 1; c = c and 0xFFFF }
        }
        return c.toString(16).uppercase().padStart(4, '0')
    }

    private fun clean(s: String, max: Int, fallback: String): String {
        val t = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' || it == ' ' }.trim().take(max)
        return t.ifBlank { fallback }
    }

    /** "9,90" ou "9.9" vira "9.90"; inválido vira null. */
    fun amount(raw: String): String? {
        val t = raw.trim().replace(',', '.')
        val v = t.toDoubleOrNull() ?: return null
        if (v <= 0.0 || v > 100000.0) return null
        val cents = kotlin.math.round(v * 100).toLong()
        return "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
    }

    fun payload(key: String, name: String, city: String, amount: String?, txid: String): String {
        val acct = f("00", "br.gov.bcb.pix") + f("01", key.trim())
        var p = f("00", "01") + f("26", acct) + f("52", "0000") + f("53", "986")
        if (amount != null) p += f("54", amount)
        p += f("58", "BR") + f("59", clean(name, 25, "NEXOS")) + f("60", clean(city, 15, "BRASIL"))
        p += f("62", f("05", txid.filter { it.isLetterOrDigit() }.take(25).ifBlank { "***" }))
        p += "6304"
        return p + crc(p)
    }
}
