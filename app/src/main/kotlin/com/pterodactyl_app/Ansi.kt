package com.pterodactyl_app

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

object Ansi {

    // Tangkap escape sequence warna: ESC[...m atau [...m (ESC kadang hilang di log panel)
    private val pattern = Regex("(?:\u001B\\[|\\[)([0-9;]*)m")

    // Palet 16 warna ANSI (8 normal + 8 bright), disetel terang untuk latar gelap
    private val palette = intArrayOf(
        0xFF78909C.toInt(), // 30 hitam  -> abu
        0xFFEF5350.toInt(), // 31 merah
        0xFF66BB6A.toInt(), // 32 hijau
        0xFFFFD54F.toInt(), // 33 kuning
        0xFF42A5F5.toInt(), // 34 biru
        0xFFAB47BC.toInt(), // 35 magenta
        0xFF26C6DA.toInt(), // 36 cyan
        0xFFECEFF1.toInt(), // 37 putih
        0xFFB0BEC5.toInt(), // 90 bright hitam -> abu terang
        0xFFFF5252.toInt(), // 91 bright merah
        0xFF69F0AE.toInt(), // 92 bright hijau
        0xFFFFF176.toInt(), // 93 bright kuning
        0xFF448AFF.toInt(), // 94 bright biru
        0xFFE040FB.toInt(), // 95 bright magenta
        0xFF18FFFF.toInt(), // 96 bright cyan
        0xFFFFFFFF.toInt()  // 97 bright putih
    )

    // Versi polos (dipakai bila suatu saat mau tanpa warna)
    fun clean(s: String): String = pattern.replace(s, "")

    // Versi berwarna: kembalikan CharSequence ber-span untuk TextView
    fun toSpanned(input: String, defaultColor: Int): CharSequence {
        val out = SpannableStringBuilder()
        var color = defaultColor
        var bold = false
        var last = 0
        for (m in pattern.findAll(input)) {
            if (m.range.first > last) {
                appendSeg(out, input.substring(last, m.range.first), color, bold)
            }
            last = m.range.last + 1
            val raw = m.groupValues[1]
            val codes = if (raw.isEmpty()) listOf(0)
                        else raw.split(";").mapNotNull { it.trim().toIntOrNull() }
            for (c in codes) {
                when (c) {
                    0 -> { color = defaultColor; bold = false }   // reset semua
                    39 -> color = defaultColor                     // warna teks default
                    1 -> bold = true                               // bold
                    22 -> bold = false                             // bold mati
                    in 30..37 -> color = palette[c - 30]
                    in 90..97 -> color = palette[c - 90 + 8]
                    else -> { } // kode background dll diabaikan dengan aman
                }
            }
        }
        if (last < input.length) appendSeg(out, input.substring(last), color, bold)
        return out
    }

    private fun appendSeg(sb: SpannableStringBuilder, text: String, color: Int, bold: Boolean) {
        val start = sb.length
        sb.append(text)
        sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}