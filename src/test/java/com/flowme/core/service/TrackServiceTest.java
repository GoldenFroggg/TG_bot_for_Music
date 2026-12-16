package com.flowme.core.service;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.TrackNotFoundException;
import com.flowme.core.port.ExternalTrackSource;
import com.flowme.core.storage.Database;
import com.flowme.core.storage.JdbcLoadQueueStore;
import com.flowme.core.storage.JdbcTrackStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TrackServiceTest {

    private JdbcTrackStore tracks;
    private JdbcLoadQueueStore queue;
    private AtomicInteger apiCalls;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        tracks = new JdbcTrackStore(db);
        queue = new JdbcLoadQueueStore(db);
        apiCalls = new AtomicInteger();
        tracks.saveIfAbsent(new Track("Queen", "Bohemian Rhapsody", Duration.ofSeconds(355)));
    }

    private TrackService service() {
        ExternalTrackSource source = q -> {
            apiCalls.incrementAndGet();
            return Optional.of(new Track("Fake", q, Duration.ofSeconds(60)));
        };
        MusicStorageService storage = new MusicStorageService(tracks, queue, source);
        return new TrackService(storage);
    }

    /** Трек из памяти находится без обращения к внешнему API. */
    @Test
    void lookupReturnsTrackFromMemoryWithoutCallingApi() {
        TrackService svc = service();

        TrackLookupResult result = svc.lookup("bohemian");

        assertTrue(result.isFound());
        assertEquals("Queen", result.track().artist());
        assertEquals("Bohemian Rhapsody", result.track().title());
        assertEquals(0, apiCalls.get());
    }

    /** Неизвестный трек ставится в очередь, API не вызывается. */
    @Test
    void lookupQueuesUnknownTrackWithoutCallingApi() {
        TrackService svc = service();

        TrackLookupResult result = svc.lookup("never gonna give you up");

        assertFalse(result.isFound());
        assertNotNull(result.queueMessage());
        assertTrue(result.queueMessage().contains("очередь"));
        assertEquals(0, apiCalls.get());
        assertEquals(1, queue.pending().size());
        assertEquals("never gonna give you up", queue.pending().get(0).query());
    }

    /** Повторный lookup того же запроса не дублирует запись в очереди. */
    @Test
    void lookupDoesNotDuplicateQueueEntry() {
        TrackService svc = service();
        svc.lookup("rare song");
        TrackLookupResult second = svc.lookup("Rare Song");

        assertFalse(second.isFound());
        assertTrue(second.queueMessage().contains("уже"));
        assertEquals(1, queue.pending().size());
    }

    /** Пустой запрос приводит к TrackNotFoundException. */
    @Test
    void emptyQueryThrows() {
        assertThrows(TrackNotFoundException.class, () -> service().lookup("  "));
    }

    /** getTrack возвращает трек из памяти по подстроке. */
    @Test
    void getTrackReturnsFromMemory() {
        Track t = service().getTrack("queen");
        assertEquals("Queen", t.artist());
    }

    /** getTrack для отсутствующего трека бросает исключение. */
    @Test
    void getTrackThrowsWhenMissing() {
        assertThrows(TrackNotFoundException.class, () -> service().getTrack("missing"));
    }

    /** getSimilar возвращает другие сохранённые треки, не включая сам исходный. */
    @Test
    void getSimilarReturnsOtherSavedTracks() {
        tracks.saveIfAbsent(new Track("Nirvana", "Lithium", Duration.ofSeconds(200)));
        List<Track> similar = service().getSimilar("bohemian");
        assertFalse(similar.isEmpty());
        assertTrue(similar.stream().noneMatch(t ->
                t.artist().equals("Queen") && t.title().equals("Bohemian Rhapsody")));
    }
}
