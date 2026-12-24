package com.cyberlap.btprint

import java.util.Base64

/**
 * Parser for the one-tap link: `iorderprint:base64,<standard base64 ESC/POS>`.
 *
 * Any web page can fire this link, so the input is untrusted. It works on the raw
 * URI string: query-style decoding would turn `+` into a space and corrupt the job.
 */
object PrintLink {
    const val MAX_BYTES = 256 * 1024
    private const val PREFIX = "iorderprint:base64,"
    // Room for every base64 character arriving percent-encoded (3 chars each).
    private const val MAX_URI_CHARS = PREFIX.length + (MAX_BYTES + 2) / 3 * 4 * 3

    sealed class Result {
        class Ok(val bytes: ByteArray) : Result()
        object Empty : Result()
        object Malformed : Result()
        object TooLarge : Result()
        object Blocked : Result()
    }

    fun parse(raw: String?): Result {
        if (raw.isNullOrEmpty()) return Result.Empty
        if (raw.length > MAX_URI_CHARS) return Result.TooLarge
        if (!raw.startsWith(PREFIX)) return Result.Malformed
        val data = percentDecode(raw.substring(PREFIX.length)) ?: return Result.Malformed
        if (data.isEmpty()) return Result.Empty
        if (data.length > (MAX_BYTES + 2) / 3 * 4) return Result.TooLarge
        // btoa() always pads, so anything else is a truncated or foreign payload.
        if (data.length % 4 != 0) return Result.Malformed
        val bytes = try {
            Base64.getDecoder().decode(data)
        } catch (_: IllegalArgumentException) {
            return Result.Malformed
        }
        return when {
            bytes.isEmpty() -> Result.Empty
            bytes.size > MAX_BYTES -> Result.TooLarge
            isBlocked(bytes) -> Result.Blocked
            else -> Result.Ok(bytes)
        }
    }

    // Commands a web page must not send: they open the cash drawer or rewrite printer settings.
    // A block list on purpose, so new receipt features (QR codes...) need no app update.
    private val BLOCKED = listOf(
        byteArrayOf(0x1B, 0x70),        // ESC p: drawer pulse
        byteArrayOf(0x10, 0x14),        // DLE DC4: real-time drawer pulse and power off
        byteArrayOf(0x1D, 0x28, 0x45),  // GS ( E: user setup (stored printer settings)
    )

    private fun isBlocked(bytes: ByteArray): Boolean = BLOCKED.any { command ->
        (0..bytes.size - command.size).any { i -> command.indices.all { bytes[i + it] == command[it] } }
    }

    /** Decodes `%XX` only; `+` stays `+`. Returns null on a broken escape. */
    private fun percentDecode(s: String): String? {
        if ('%' !in s) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] != '%') {
                out.append(s[i++])
                continue
            }
            if (i + 2 >= s.length) return null
            val hi = Character.digit(s[i + 1], 16)
            val lo = Character.digit(s[i + 2], 16)
            if (hi < 0 || lo < 0) return null
            out.append((hi * 16 + lo).toChar())
            i += 3
        }
        return out.toString()
    }
}
