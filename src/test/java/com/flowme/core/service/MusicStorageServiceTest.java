package com.flowme.core.service;

import com.flowme.core.domain.Track;
import com.flowme.core.port.ExternalTrackSource;
import com.flowme.core.storage.Database;
import com.flowme.core.storage.JdbcLoadQueueStore;
import com.flowme.core.storage.JdbcTrackStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MusicStorageServiceTest {

    private JdbcTrackStore tracks;
    private JdbcLoadQueueStore queue;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        tracks = new JdbcTrackStore(db);
        queue = new JdbcLoadQueueStore(db);
    }

    private MusicStorageService service(ExternalTrackSource source) {
        return new MusicStorageService(tracks, queue, source);
    }

    private static Track queen() {
        return new Track("Queen", "Bohemian Rhapsody", Duration.ofSeconds(355));
    }

    @Test
    void addToQueueIgnoresDuplicatesCaseInsensitive() {
        MusicStorageService s = service(q -> Optional.empty());

        assertTrue(s.addToQueue("Queen Bohemian"));
        assertFalse(s.addToQueue("  queen bohemian "));
        assertEquals(1, s.listQueue().size());
    }

    @Test
    void foundTrackIsSavedAndRemovedFromQueue() {
        MusicStorageService s = service(q -> Optional.of(queen()));
        s.addToQueue("queen");

        assertEquals(1, s.processQueueOnStartup());

        assertTrue(s.findInMemory("bohemian").isPresent());
        assertTrue(s.listQueue().isEmpty());
    }

    @Test
    void trackAlreadyInMemorySkipsExternalSource() {
        AtomicInteger calls = new AtomicInteger();
        MusicStorageService s = service(q -> {
            calls.incrementAndGet();
            return Optional.empty();
        });
        tracks.saveIfAbsent(queen());
        s.addToQueue("queen");

        assertEquals(0, s.processQueueOnStartup());

        assertEquals(0, calls.get());
        assertTrue(s.listQueue().isEmpty());
    }

    @Test
    void notFoundStaysInQueueUntilAttemptsRunOut() {
        MusicStorageService s = service(q -> Optional.empty());
        s.addToQueue("unknown song");

        for (int i = 0; i < MusicStorageService.MAX_ATTEMPTS - 1; i++) {
            s.processQueueOnStartup();
            assertEquals(1, s.listQueue().size());
        }
        s.processQueueOnStartup();

        assertTrue(s.listQueue().isEmpty());
        assertTrue(s.getAllSavedTracks().isEmpty());
    }

    @Test
    void sourceErrorKeepsItemInQueueWithoutPenalty() {
        MusicStorageService s = service(q -> {
            throw new RuntimeException("API down");
        });
        s.addToQueue("queen");

        for (int i = 0; i < 5; i++) {
            s.processQueueOnStartup();
        }

        assertEquals(1, s.listQueue().size());
    }

    @Test
    void percentSignInQueryIsNotAWildcard() {
        tracks.saveIfAbsent(queen());

        assertTrue(service(q -> Optional.empty()).findInMemory("%").isEmpty());
    }

    @Test
    void sameTrackIsNotSavedTwice() {
        assertTrue(tracks.saveIfAbsent(queen()));
        assertFalse(tracks.saveIfAbsent(new Track("QUEEN", "bohemian rhapsody", Duration.ZERO)));

        assertEquals(1, tracks.findAll().size());
    }
}
