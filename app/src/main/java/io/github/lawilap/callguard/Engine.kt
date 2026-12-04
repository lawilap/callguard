package io.github.lawilap.callguard

// Pure decision logic. No Android imports, so it runs in plain JVM unit tests.

data class SpamInfo(val reports: Int, val last: String, val kind: String)

data class Config(
    val blockSpam: Boolean = true,
    val threshold: Int = 2,
    val blockStirFailed: Boolean = true,
    val blockHidden: Boolean = false,
)

data class Verdict(val block: Boolean, val reason: String)

/** Digits only, US country code stripped: "+1 (408) 555-1234" -> "4085551234". */
fun normalize(raw: String?): String {
    val d = raw.orEmpty().filter(Char::isDigit)
    return if (d.length == 11 && d[0] == '1') d.drop(1) else d
}

/** First match wins. */
fun decide(num: String, stirFailed: Boolean, spam: SpamInfo?, c: Config): Verdict {
    if (num.isEmpty()) return Verdict(c.blockHidden, "Hidden number")
    if (stirFailed && c.blockStirFailed) return Verdict(true, "Caller ID failed carrier verification (spoofed)")
    if (spam != null) {
        val what = "${spam.reports} FCC complaint${if (spam.reports == 1) "" else "s"}"
        if (c.blockSpam && spam.reports >= c.threshold) return Verdict(true, what)
        return Verdict(false, what)
    }
    return Verdict(false, "No complaints on file")
}

/**
 * One row of the FCC aggregate CSV: "800-733-2767","43","2026-01-21T00:00:00.000","Live Voice".
 * Returns null for the header and for junk (complainants type anything into that field).
 */
fun parseFccLine(line: String): Pair<Long, SpamInfo>? {
    val f = line.trim().removeSurrounding("\"").split("\",\"")
    if (f.size < 4) return null
    val num = normalize(f[0])
    if (num.length != 10 || num[0] < '2' || num.toSet().size < 3) return null
    val n = f[1].toIntOrNull() ?: return null
    return num.toLong() to SpamInfo(n, f[2].take(10), f[3])
}
