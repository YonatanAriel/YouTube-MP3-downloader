package com.yonatanariel.melodl

import java.io.File

/** Reads an MP3's first audio frame header to get its real bitrate, and checks for cover art. */
object Mp3Inspector {
    private val mpeg1Layer3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)

    data class Info(val bitrateKbps: Int, val sampleRate: Int, val hasCoverArt: Boolean, val hasTitle: Boolean)

    fun inspect(file: File): Info = inspect(file.readBytes())

    fun inspect(bytes: ByteArray): Info {
        var pos = 0
        var hasCover = false
        var hasTitle = false
        if (bytes.size > 10 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            val size = ((bytes[6].toInt() and 0x7f) shl 21) or ((bytes[7].toInt() and 0x7f) shl 14) or
                ((bytes[8].toInt() and 0x7f) shl 7) or (bytes[9].toInt() and 0x7f)
            val tag = String(bytes, 0, minOf(10 + size, bytes.size), Charsets.ISO_8859_1)
            hasCover = "APIC" in tag
            hasTitle = "TIT2" in tag
            pos = 10 + size
        }
        while (pos + 4 < bytes.size) {
            val b1 = bytes[pos].toInt() and 0xff
            val b2 = bytes[pos + 1].toInt() and 0xff
            if (b1 == 0xff && (b2 and 0xe0) == 0xe0) {
                val version = (b2 shr 3) and 0x3 // 3 = MPEG1
                val layer = (b2 shr 1) and 0x3 // 1 = Layer III
                val b3 = bytes[pos + 2].toInt() and 0xff
                val bitrateIndex = b3 shr 4
                val srIndex = (b3 shr 2) and 0x3
                if (version == 3 && layer == 1 && bitrateIndex in 1..14 && srIndex < 3) {
                    val sr = intArrayOf(44100, 48000, 32000)[srIndex]
                    return Info(mpeg1Layer3[bitrateIndex], sr, hasCover, hasTitle)
                }
            }
            pos++
        }
        error("No MP3 frame found")
    }
}
