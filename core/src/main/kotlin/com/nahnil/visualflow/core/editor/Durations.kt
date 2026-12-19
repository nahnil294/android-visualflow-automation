package com.nahnil.visualflow.core.editor

private const val MAX_SECONDS = 24L * 60L * 60L
private val SECONDS_PATTERN = Regex("""(\d*)(?:\.(\d{0,3}))?""")

/**
 * Parses a duration typed in seconds into milliseconds. Accepts "2", "0.5", "0,5" (comma, as
 * on Vietnamese keyboards), ".25" and "1." (still being typed), up to 3 decimals.
 * Returns null for empty, zero, negative, non-numeric or longer-than-24-hours input.
 */
fun parseSecondsToMs(text: String): Long? {
    val normalized = text.trim().replace(',', '.')
    val match = SECONDS_PATTERN.matchEntire(normalized) ?: return null
    val whole = match.groupValues[1]
    val fraction = match.groupValues[2]
    if (whole.isEmpty() && fraction.isEmpty()) return null
    val seconds = whole.ifEmpty { "0" }.toLongOrNull() ?: return null
    if (seconds > MAX_SECONDS) return null
    val millis = seconds * 1000L + fraction.padEnd(3, '0').toLong()
    if (millis <= 0L || millis > MAX_SECONDS * 1000L) return null
    return millis
}

/** The shortest exact text for [ms] in seconds: 500 -> "0.5", 2000 -> "2", 1250 -> "1.25". */
fun formatMsAsSeconds(ms: Long): String {
    if (ms <= 0L) return "0"
    val seconds = ms / 1000L
    val rest = ms % 1000L
    if (rest == 0L) return seconds.toString()
    return seconds.toString() + "." + rest.toString().padStart(3, '0').trimEnd('0')
}
