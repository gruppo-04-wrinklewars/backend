package com.wrinklewars.dto;

/**
 * API representation of a card in a player's collection.
 */
public record CollectionCardData(Integer cardId, long quantity,
    @io.swagger.v3.oas.annotations.media.Schema(description="Owned copies of an active elder excluding trade locks; not tradable quantity or guaranteed valid deck",minimum="0") long availableQuantityForDeck) {
}
