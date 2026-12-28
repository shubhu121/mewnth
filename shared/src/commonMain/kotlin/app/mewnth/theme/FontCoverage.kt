package app.mewnth.theme

/** Reads which characters a TrueType or OpenType font has, from its cmap table. */
class FontCoverage(private val font: ByteArray) {
    private val ranges: List<IntRange> = readRanges()

    fun hasAll(text: String): Boolean = text.all { char ->
        char.isWhitespace() || char.isSurrogate() || ranges.any { char.code in it }
    }

    private fun readRanges(): List<IntRange> {
        val cmap = (0 until u16(4)).map { 12 + it * 16 }
            .firstOrNull { font.decodeToString(it, it + 4) == "cmap" }
            ?.let { u32(it + 8) } ?: return emptyList()
        val tables = (0 until u16(cmap + 2)).map { cmap + u32(cmap + 4 + it * 8 + 4) }.distinct()
        return tables.flatMap { table ->
            when (u16(table)) {
                4 -> segments(table)
                12 -> (0 until u32(table + 12)).map { group ->
                    val at = table + 16 + group * 12
                    u32(at)..u32(at + 4)
                }
                else -> emptyList()
            }
        }
    }

    private fun segments(table: Int): List<IntRange> {
        val bytes = u16(table + 6)
        return (0 until bytes / 2).map { segment ->
            u16(table + 16 + bytes + segment * 2)..u16(table + 14 + segment * 2)
        }.filter { it.first != 0xFFFF }
    }

    private fun u16(at: Int): Int = (font[at].toInt() and 0xFF shl 8) or (font[at + 1].toInt() and 0xFF)

    private fun u32(at: Int): Int = (u16(at) shl 16) or u16(at + 2)
}
