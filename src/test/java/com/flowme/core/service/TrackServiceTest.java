package com.flowme.core.service;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.TrackNotFoundException;
import com.flowme.core.port.ExternalTrackSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TrackServiceTest {

    @TempDir
    Path tempDir;

    private Path memoryFile;
    private Path queueFile;
    private AtomicInteger apiCalls;

    @BeforeEach
    void setUp() throws Exception {
        memoryFile = tempDir.resolve("tracks_memory.txt");
        queueFile = tempDir.resolve("tracks_queue.txt");
        apiCalls = new AtomicInteger();
        Files.writeString(memoryFile, "Queen|Bohemian Rhapsody|355\n", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "", StandardCharsets.UTF_8);
    }

    private TrackService service() {
        ExternalTrackSource source = q -> {
            apiCalls.incrementAndGet();
            return Optional.of(new Track("Fake", q, Duration.ofSeconds(60)));
        };
        MusicStorageService storage = new MusicStorageService(
                memoryFile.toString(), queueFile.toString(), source);
        return new TrackService(storage);
    }

    @Test
    void lookupReturnsTrackFromMemoryWithoutCallingApi() {
        TrackService service = service();

        TrackLookupResult result = service.lookup("bohemian");

        assertTrue(result.isFound());
        assertEquals("Queen", result.track().artist());
        assertEquals("Bohemian Rhapsody", result.track().title());
        assertEquals(0, apiCalls.get());
    }

    @Test
    void lookupQueuesUnknownTrackWithoutCallingApi() throws Exception {
        TrackService service = service();

        TrackLookupResult result = service.lookup("never gonna give you up");

        assertFalse(result.isFound());
        assertNotNull(result.queueMessage());
        assertTrue(result.queueMessage().contains("очередь"));
        assertEquals(0, apiCalls.get());

        List<String> queue = Files.readAllLines(queueFile, StandardCharsets.UTF_8).stream()
                .filter(s -> !s.isBlank())
                .toList();
        assertEquals(List.of("never gonna give you up"), queue);
    }

    @Test
    void lookupDoesNotDuplicateQueueEntry() {
        TrackService service = service();

        TrackLookupResult first = service.lookup("rare track");
        TrackLookupResult second = service.lookup("Rare Track");

        assertFalse(first.isFound());
        assertFalse(second.isFound());
        assertTrue(first.queueMessage().contains("Добавил"));
        assertTrue(second.queueMessage().contains("уже стоит"));
        assertEquals(0, apiCalls.get());
    }

    @Test
    void lookupBlankThrows() {
        TrackService service = service();
        assertThrows(TrackNotFoundException.class, () -> service.lookup("   "));
        assertThrows(TrackNotFoundException.class, () -> service.lookup(null));
    }

    @Test
    void getTrackThrowsWhenNotInMemory() {
        TrackService service = service();
        assertThrows(TrackNotFoundException.class, () -> service.getTrack("missing"));
        assertEquals(0, apiCalls.get());
    }

    @Test
    void getSimilarReturnsOtherTracksFromMemory() throws Exception {
        Files.writeString(memoryFile, """
                Queen|Bohemian Rhapsody|355
                Nirvana|Smells Like Teen Spirit|301
                Radiohead|Karma Police|261
                """, StandardCharsets.UTF_8);

        TrackService service = service();
        List<Track> similar = service.getSimilar("queen");

        assertFalse(similar.isEmpty());
        assertTrue(similar.stream().noneMatch(t -> t.title().equals("Bohemian Rhapsody")));
        assertEquals(0, apiCalls.get());
    }

    @Test
    void getSimilarThrowsWhenBaseNotInMemory() {
        TrackService service = service();
        assertThrows(TrackNotFoundException.class, () -> service.getSimilar("no such track"));
    }
}
