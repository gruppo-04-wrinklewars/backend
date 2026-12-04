package com.wrinklewars.engine;

import java.util.*;

/** A daily slot is consumed by the first completed match against each distinct opponent. */
public final class RewardSlotPolicy {
    public static final int DAILY_LIMIT = 3;
    private RewardSlotPolicy() {}
    /**
     * Counts distinct previously encountered opponents for reward accounting.
     *
     * @param <T> opponent identifier type
     * @param previousOpponents opponents already faced in completed matches
     * @return distinct opponent count, capped at the daily limit
     */
    public static <T> int usedSlots(Collection<T> previousOpponents) {
        return Math.min(DAILY_LIMIT, new HashSet<>(previousOpponents).size());
    }
    /**
     * Determines whether an opponent is eligible under the daily reward-slot policy.
     *
     * @param <T> opponent identifier type
     * @param previousOpponents opponents already faced in completed matches
     * @param opponent proposed opponent identifier
     * @return true if an unused daily slot and a new opponent are available
     */
    public static <T> boolean eligible(Collection<T> previousOpponents, T opponent) {
        return !previousOpponents.contains(opponent) && usedSlots(previousOpponents) < DAILY_LIMIT;
    }
}
