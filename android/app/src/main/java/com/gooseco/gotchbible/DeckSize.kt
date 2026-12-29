package com.gooseco.gotchbible

/** How much of the deck a workout uses. A half or quarter deck is a random draw from the shuffled 52. */
enum class DeckSize(val cards: Int, val label: String) {
    FULL(52, "Full deck"),
    HALF(26, "Half deck"),
    QUARTER(13, "Quarter deck");

    companion object {
        fun of(cards: Int): DeckSize = entries.firstOrNull { it.cards == cards } ?: FULL
    }
}
