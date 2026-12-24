package com.example.minimalphone.domain.usecase

import com.example.minimalphone.domain.model.InstalledApp

/** Finds apps by name for the launcher's search bar. */
object AppSearch {
    private const val MIN_LETTERS_TO_OPEN = 3

    /** Best match first: the exact name, then names starting with the query, then any other match. */
    fun matches(apps: List<InstalledApp>, query: String): List<InstalledApp> {
        if (query.isBlank()) return emptyList()
        return apps.map { it to rank(it.label, query) }
            .filter { (_, rank) -> rank != Rank.NONE }
            .sortedBy { (_, rank) -> rank }
            .map { (app, _) -> app }
    }

    /**
     * The app that [query] clearly means, or null while that is uncertain. A trailing space after
     * part of a name, as in "what ", means more words are coming, so it is not an app name.
     */
    fun appToOpen(apps: List<InstalledApp>, query: String): InstalledApp? {
        if (query.trim().length < MIN_LETTERS_TO_OPEN) return null
        val ranked = apps.groupBy { rank(it.label, query) }
        ranked[Rank.EXACT]?.let { return it.singleOrNull() }
        if (query.last().isWhitespace()) return null
        return (ranked[Rank.NAME_START].orEmpty() + ranked[Rank.WORD_START].orEmpty()).singleOrNull()
    }

    private enum class Rank { EXACT, NAME_START, WORD_START, CONTAINS, NONE }

    private fun rank(label: String, query: String): Rank {
        val wanted = query.trim()
        // Ignoring spaces lets "whats app" find WhatsApp.
        val compactLabel = label.withoutSpaces()
        val compactWanted = wanted.withoutSpaces()
        return when {
            compactLabel.equals(compactWanted, ignoreCase = true) -> Rank.EXACT
            compactLabel.startsWith(compactWanted, ignoreCase = true) -> Rank.NAME_START
            label.contains(" $wanted", ignoreCase = true) -> Rank.WORD_START
            label.contains(wanted, ignoreCase = true) -> Rank.CONTAINS
            else -> Rank.NONE
        }
    }

    private fun String.withoutSpaces() = filterNot { it.isWhitespace() }
}
