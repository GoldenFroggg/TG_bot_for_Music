package com.flowme.core.service;

import com.flowme.core.domain.Track;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class TrackLookupResultTest {

    /** Успешный результат: isFound=true, есть трек, сообщения об очереди нет. */
    @Test
    void foundResult() {
        Track track = new Track("A", "B", Duration.ofSeconds(10));
        TrackLookupResult result = TrackLookupResult.found(track);

        assertTrue(result.isFound());
        assertEquals(track, result.track());
        assertNull(result.queueMessage());
    }

    /** Результат «в очереди»: isFound=false, трека нет, есть текст сообщения. */
    @Test
    void queuedResult() {
        TrackLookupResult result = TrackLookupResult.queued("в очереди");

        assertFalse(result.isFound());
        assertNull(result.track());
        assertEquals("в очереди", result.queueMessage());
    }
}
