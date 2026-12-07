package com.wrinklewars.dto;

import com.wrinklewars.entities.GameMode;
import java.util.List;

/**
 * API representation of a deck summary.
 */
public record DeckSummary(Long id, String name, GameMode mode,
    @io.swagger.v3.oas.annotations.media.Schema(description="Global card model IDs, repeated per copy; order is not significant") List<Long> cardIds) {}
