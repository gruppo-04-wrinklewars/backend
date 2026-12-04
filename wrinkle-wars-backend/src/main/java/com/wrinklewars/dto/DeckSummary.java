package com.wrinklewars.dto;

import com.wrinklewars.entities.GameMode;
import java.util.List;

/**
 * API representation of a deck summary.
 */
public record DeckSummary(Object id, String name, GameMode mode, List<Long> cardIds) {}
