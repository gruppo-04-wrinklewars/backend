package com.wrinklewars.dto;

import com.wrinklewars.entities.GameMode;
import java.util.List;

public record DeckSummary(Object id, String name, GameMode mode, List<Long> cardIds) {}
