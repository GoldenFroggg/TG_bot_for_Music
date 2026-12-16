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

    /** В очередь нельзя добавить один и тот же запрос дважды (без учёта регистра и пробелов). */
    @Test
    void addToQueueIgnoresDuplicatesCaseInsensitive() {
        MusicStorageService s = service(q -> Optional.empty());

        assertTrue(s.addToQueue("Queen Bohemian"));
        assertFalse(s.addToQueue("  queen bohemian "));
        assertEquals(1, s.listQueue().size());
    }

    /** Найденный во внешнем источнике трек сохраняется в память и убирается из очереди. */
    @Test
    void foundTrackIsSavedAndRemovedFromQueue() {
        MusicStorageService s = service(q -> Optional.of(queen()));
        s.addToQueue("queen");

        assertEquals(1, s.processQueueOnStartup());

        assertTrue(s.findInMemory("bohemian").isPresent());
        assertTrue(s.listQueue().isEmpty());
    }

    /** Если трек уже в памяти, внешний источник не вызывается, элемент просто снимается с очереди. */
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

    /** После исчерпания MAX_ATTEMPTS ненайденный трек удаляется из очереди. */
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

    /** Ошибка источника (исключение) не тратит попытки — элемент остаётся в очереди. */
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

    /** Символ % в запросе не трактуется как SQL-wildcard при поиске в памяти. */
    @Test
    void percentSignInQueryIsNotAWildcard() {
        tracks.saveIfAbsent(queen());

        assertTrue(service(q -> Optional.empty()).findInMemory("%").isEmpty());
    }

    /** Один и тот же трек (разный регистр) не сохраняется в store дважды. */
    @Test
    void sameTrackIsNotSavedTwice() {
        assertTrue(tracks.saveIfAbsent(queen()));
        assertFalse(tracks.saveIfAbsent(new Track("QUEEN", "bohemian rhapsody", Duration.ZERO)));

        assertEquals(1, tracks.findAll().size());
    }
}
