package com.cyberlap.btprint

/**
 * Pure serializer and sanitizer for per-MAC custom printer names.
 * Stored privately in Preferences DataStore under a separate key from `mac` and `name`.
 * Never logged to AppLog or SummaryEvents, and excluded from Android backups.
 */
object CustomPrinterNames {
    const val MAX_NAME_LENGTH = 80

    /**
     * Trims whitespace, collapses line breaks and tabs to single spaces, strips other ISO control
     * characters, and caps length. Returns null when blank so clearing the field restores the
     * printer's original Bluetooth name.
     */
    fun sanitize(raw: String?): String? {
        if (raw == null) return null
        val cleaned = raw
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(MAX_NAME_LENGTH)
            .trim()
        return cleaned.ifEmpty { null }
    }

    /**
     * Normalizes a rename draft before persisting: if the sanitized draft is blank or matches the
     * sanitized [originalName], returns `""` so no redundant custom override is saved (and any
     * existing override is cleared instead of shadowing future Bluetooth name changes).
     */
    fun resolveRenameDraft(draft: String?, originalName: String?): String {
        val cleanDraft = sanitize(draft) ?: return ""
        val cleanOriginal = sanitize(originalName)
        return if (cleanOriginal != null && cleanDraft == cleanOriginal) "" else cleanDraft
    }

    /** Returns an updated map with [rawName] applied to [mac]; blank/null removes the override. */
    fun withCustomName(current: Map<String, String>, mac: String, rawName: String?): Map<String, String> {
        val cleanMac = mac.trim()
        if (cleanMac.isEmpty()) return current
        val sanitized = sanitize(rawName)
        return if (sanitized == null) {
            current - cleanMac
        } else {
            current + (cleanMac to sanitized)
        }
    }

    /** Encodes a MAC -> customName map as sorted `MAC\tNAME` lines. */
    fun encode(map: Map<String, String>): String =
        map.entries
            .sortedBy { it.key }
            .mapNotNull { (mac, name) ->
                val cleanMac = mac.trim().filterNot { it.isISOControl() }
                val cleanName = sanitize(name) ?: return@mapNotNull null
                if (cleanMac.isEmpty()) return@mapNotNull null
                "$cleanMac\t$cleanName"
            }
            .joinToString("\n")

    /** Decodes a persisted string into a MAC -> customName map, ignoring any corrupt lines. */
    fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val mac = line.substring(0, tab).trim()
            val name = sanitize(line.substring(tab + 1)) ?: continue
            if (mac.isNotEmpty()) {
                result[mac] = name
            }
        }
        return result
    }
}
