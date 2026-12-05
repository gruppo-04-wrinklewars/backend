package com.wrinklewars;

import com.wrinklewars.dto.ChallengeResponse;
import com.wrinklewars.entities.Challenge;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checks timestamp mapping for pending, running, completed and declined challenges, including name enrichment. */
class ChallengeResponseTimestampTest {
    private final Instant created = Instant.parse("2026-12-01T10:00:00Z");
    private final Instant accepted = created.plusSeconds(60);
    private Challenge challenge() {
        Challenge c = new Challenge(1, 2, 3L, 1, created.plusSeconds(259200));
        c.setId(10L); c.setCreatedAt(created); return c;
    }
    @Test void pendingContainsCreationWithoutAcceptance() {
        ChallengeResponse r = ChallengeResponse.from(challenge()).withNames("Mario", "Luca");
        assertEquals(created, r.createdAt()); assertNull(r.acceptedAt());
        assertEquals(created.plusSeconds(259200), r.expiresAt()); assertNull(r.completedAt());
        assertEquals("PENDING", r.status()); assertEquals("Mario", r.challengerName());
    }
    @Test void runningPreservesBothTimestampsAndPersistedStatus() {
        Challenge c = challenge(); c.setAcceptedAt(accepted);
        ChallengeResponse r = ChallengeResponse.from(c, true).withNames("Mario", "Luca");
        assertEquals(created, r.createdAt()); assertEquals(accepted, r.acceptedAt());
        assertEquals("IN_PROGRESS", r.status()); assertEquals("PENDING", c.getStatus());
        assertNull(r.completedAt()); assertEquals("Luca", r.opponentName());
    }
    @Test void completedRetainsExistingStatusMappingAndDates() {
        Challenge c = challenge(); c.setAcceptedAt(accepted); c.setCompletedAt(accepted.plusSeconds(90)); c.setStatus("COMPLETED");
        ChallengeResponse r = ChallengeResponse.from(c, false);
        assertEquals("ACCEPTED", r.status()); assertEquals(created, r.createdAt());
        assertEquals(accepted, r.acceptedAt()); assertEquals(c.getCompletedAt(), r.completedAt());
    }
    @Test void rejectedChallengeHasNoAcceptance() {
        Challenge c = challenge(); c.setStatus("DECLINED");
        ChallengeResponse r = ChallengeResponse.from(c);
        assertEquals("DECLINED", r.status()); assertEquals(created, r.createdAt()); assertNull(r.acceptedAt());
    }
}
