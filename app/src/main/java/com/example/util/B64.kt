package com.example.util

/**
 * Standard Base64 (RFC 4648, with padding), kept in plain Kotlin so the card
 * crypto and the password hashing can be unit tested without Android.
 */
internal object B64 {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i + 2 < bytes.size) {
            val n = ((bytes[i].toInt() and 0xFF) shl 16) or
                ((bytes[i + 1].toInt() and 0xFF) shl 8) or
                (bytes[i + 2].toInt() and 0xFF)
            out.append(ALPHABET[(n ushr 18) and 0x3F])
            out.append(ALPHABET[(n ushr 12) and 0x3F])
            out.append(ALPHABET[(n ushr 6) and 0x3F])
            out.append(ALPHABET[n and 0x3F])
            i += 3
        }
        when (bytes.size - i) {
            1 -> {
                val n = (bytes[i].toInt() and 0xFF) shl 16
                out.append(ALPHABET[(n ushr 18) and 0x3F])
                out.append(ALPHABET[(n ushr 12) and 0x3F])
                out.append("==")
            }
            2 -> {
                val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
                out.append(ALPHABET[(n ushr 18) and 0x3F])
                out.append(ALPHABET[(n ushr 12) and 0x3F])
                out.append(ALPHABET[(n ushr 6) and 0x3F])
                out.append("=")
            }
        }
        return out.toString()
    }

    /** Returns null when [text] is not valid Base64. */
    fun decode(text: String): ByteArray? {
        val clean = text.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        if (clean.length % 4 != 0) return null
        val out = java.io.ByteArrayOutputStream(clean.length / 4 * 3)
        var i = 0
        while (i < clean.length) {
            val c0 = index(clean[i])
            val c1 = index(clean[i + 1])
            val p2 = clean[i + 2]
            val p3 = clean[i + 3]
            if (c0 < 0 || c1 < 0) return null
            val c2 = if (p2 == '=') -1 else index(p2)
            val c3 = if (p3 == '=') -1 else index(p3)
            if (c2 < 0 && c3 >= 0) return null
            if ((c2 < 0 || c3 < 0) && i + 4 != clean.length) return null
            val n = (c0 shl 18) or (c1 shl 12) or
                ((if (c2 < 0) 0 else c2) shl 6) or
                (if (c3 < 0) 0 else c3)
            out.write((n ushr 16) and 0xFF)
            if (c2 >= 0) out.write((n ushr 8) and 0xFF)
            if (c3 >= 0) out.write(n and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    private fun index(c: Char): Int = when (c) {
        in 'A'..'Z' -> c - 'A'
        in 'a'..'z' -> c - 'a' + 26
        in '0'..'9' -> c - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }
}
