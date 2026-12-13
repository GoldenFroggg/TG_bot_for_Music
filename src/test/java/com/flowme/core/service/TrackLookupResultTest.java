package com.flowme.core.service;

import com.flowme.core.domain.Track;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class TrackLookupResultTest {

    @Test
    void foundResult() {
        Track track = new Track("A", "B", Duration.ofSeconds(10));
        TrackLookupResult result = TrackLookupResult.found(track);

        assertTrue(result.isFound());
        assertEquals(track, result.track());
        assertNull(result.queueMessage());
    }

    @Test
    void queuedResult() {
        TrackLookupResult result = TrackLookupResult.queued("в очереди");

        assertFalse(result.isFound());
        assertNull(result.track());
        assertEquals("в очереди", result.queueMessage());
    }
}
