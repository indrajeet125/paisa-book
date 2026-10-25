package com.example.expensetracker.domain.model

/**
 * Tags on an entry ("#trip", "office"): kept lower-case, without "#", without spaces inside
 * (spaces become "-"), each once, at most 30 characters. Stored as ",trip,office," so a database
 * search for one tag is a plain text match.
 */
object Tags {
    private const val MAX_LENGTH = 30

    /** "#Trip,  office #trip" → ["trip", "office"]. Commas, spaces and "#" all separate tags. */
    fun fromInput(text: String): List<String> =
        text.split(',', ' ', '#').mapNotNull { normalize(it) }.distinct()

    fun normalize(tag: String): String? =
        tag.trim().trimStart('#').lowercase().replace(Regex("\\s+"), "-").take(MAX_LENGTH).ifEmpty { null }

    fun join(tags: List<String>): String {
        val clean = tags.mapNotNull { normalize(it) }.distinct()
        return if (clean.isEmpty()) "" else clean.joinToString(",", prefix = ",", postfix = ",")
    }

    fun parse(stored: String): List<String> = stored.split(',').filter { it.isNotBlank() }

    /** "#trip #office" for display. */
    fun display(tags: List<String>): String = tags.joinToString(" ") { "#$it" }
}
