package com.example.dailylearn.feature.flashcard.domain

import java.util.UUID

internal data class CardConflict(val local: StudyCard, val remote: StudyCard)
internal data class DeckMerge(val deck: Deck, val conflicts: List<CardConflict>)

private fun StudyCard.sameText(other: StudyCard) = question == other.question && answer == other.answer
private fun StudyCard.withProgressOf(other: StudyCard) = copy(streak = other.streak, dueAtMillis = other.dueAtMillis)
private fun StudyCard.sameProgress(other: StudyCard) = streak == other.streak && dueAtMillis == other.dueAtMillis

/** F-TK04: unites two edited copies of a deck. A card edited on both devices is kept in both versions. */
internal fun mergeDecks(base: Deck?, local: Deck, remote: Deck): DeckMerge {
    val before = base?.cards.orEmpty().associateBy { it.id }
    val theirs = remote.cards.associateBy { it.id }
    val ours = local.cards.mapTo(mutableSetOf()) { it.id }
    val conflicts = mutableListOf<CardConflict>()
    val cards = local.cards.flatMap { card ->
        val old = before[card.id]
        val other = theirs[card.id]
        when {
            // Deleted on the other device: an unchanged copy goes, an edited one stays.
            other == null -> if (card == old) emptyList() else listOf(card)
            else -> {
                val progress = when {
                    old != null && card.sameProgress(old) -> other
                    old != null && other.sameProgress(old) -> card
                    // Reviewed on both devices: keep the earlier date so nothing is reviewed too late.
                    else -> minOf(card, other, compareBy { it.dueAtMillis ?: Long.MAX_VALUE })
                }
                when {
                    card.sameText(other) || old != null && other.sameText(old) -> listOf(card.withProgressOf(progress))
                    old != null && card.sameText(old) -> listOf(other.withProgressOf(progress))
                    else -> {
                        val copyId = UUID.nameUUIDFromBytes("${other.id}\n${other.question}\n${other.answer}".toByteArray())
                        val copy = other.copy(id = copyId.toString())
                        conflicts += CardConflict(card, copy)
                        listOf(card, copy)
                    }
                }
            }
        }
    }
    val added = remote.cards.filter { it.id !in ours && it != before[it.id] }
    fun text(select: (Deck) -> String) = if (base != null && select(local) == select(base)) select(remote) else select(local)
    return DeckMerge(
        local.copy(title = text { it.title }, topic = text { it.topic }, cards = (cards + added).distinctBy { it.id }),
        conflicts,
    )
}

/** Keeps the review in progress on this device, without cards that no longer exist. */
internal fun Review.keepOnly(cards: List<StudyCard>): Review? {
    val ids = cards.mapTo(mutableSetOf()) { it.id }
    return copy(remaining = remaining.filter { it in ids }, rated = rated.filterTo(mutableSetOf()) { it in ids })
        .takeIf { it.remaining.isNotEmpty() }
}
