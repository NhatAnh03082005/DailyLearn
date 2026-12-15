package com.example.dailylearn.feature.account.reader

/** Splits plain text documents into reader pages, preferring paragraph and word boundaries. */
internal object TextPages {
    const val PAGE_CHARACTERS = 1_800

    fun paginate(text: String, pageCharacters: Int = PAGE_CHARACTERS): List<String> {
        val normalized = text.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()
        val pages = mutableListOf<String>()
        var start = 0
        while (start < normalized.length) {
            var end = minOf(start + pageCharacters, normalized.length)
            if (end < normalized.length) {
                val paragraph = normalized.lastIndexOf("\n\n", end).takeIf { it > start + pageCharacters / 2 }
                val space = normalized.lastIndexOf(' ', end).takeIf { it > start + pageCharacters / 2 }
                end = paragraph ?: space ?: end
            }
            pages += normalized.substring(start, end).trim()
            start = end
            while (start < normalized.length && normalized[start].isWhitespace()) start++
        }
        return pages
    }
}

internal data class SearchHit(val pageNumber: Int, val snippet: String, val matchCount: Int)

/** Searches page texts case-insensitively and returns one hit per page with a short snippet. */
internal object PageTextSearch {
    private const val SNIPPET_RADIUS = 48

    fun search(pages: List<String>, query: String): List<SearchHit> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        return pages.mapIndexedNotNull { index, text ->
            var count = 0
            var first = -1
            var from = 0
            while (true) {
                val found = text.indexOf(needle, from, ignoreCase = true)
                if (found < 0) break
                if (first < 0) first = found
                count++
                from = found + needle.length
            }
            if (count == 0) null else SearchHit(index + 1, snippet(text, first, needle.length), count)
        }
    }

    fun snippet(text: String, start: Int, length: Int): String {
        val from = (start - SNIPPET_RADIUS).coerceAtLeast(0)
        val to = (start + length + SNIPPET_RADIUS).coerceAtMost(text.length)
        val body = text.substring(from, to).replace(Regex("\\s+"), " ").trim()
        return (if (from > 0) "…" else "") + body + (if (to < text.length) "…" else "")
    }
}
