package com.flowme.core.service;

import com.flowme.core.domain.Track;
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

class MusicStorageServiceTest {

    @TempDir
    Path tempDir;

    private Path memoryFile;
    private Path queueFile;

    @BeforeEach
    void setUp() {
        memoryFile = tempDir.resolve("tracks_memory.txt");
        queueFile = tempDir.resolve("tracks_queue.txt");
    }

    private MusicStorageService storage(ExternalTrackSource source) {
        return new MusicStorageService(memoryFile.toString(), queueFile.toString(), source);
    }

    private MusicStorageService storageWithEmptySource() {
        return storage(q -> Optional.empty());
    }

    // ---- память ----

    @Test
    void loadsMemoryAndRemovesDuplicatesOnStartup() throws Exception {
        Files.writeString(memoryFile, """
                Queen|Bohemian Rhapsody|355
                Slipknot|Eyeless|242
                Slipknot|Eyeless|242
                Nirvana|Smells Like Teen Spirit|301
                """, StandardCharsets.UTF_8);
        Files.writeString(queueFile, "", StandardCharsets.UTF_8);

        MusicStorageService storage = storageWithEmptySource();

        assertEquals(3, storage.getAllSavedTracks().size());
        assertTrue(storage.findInMemory("eyeless").isPresent());
        assertTrue(storage.findInMemory("queen").isPresent());

        List<String> lines = Files.readAllLines(memoryFile, StandardCharsets.UTF_8).stream()
                .filter(s -> !s.isBlank())
                .toList();
        assertEquals(3, lines.size());
        assertEquals(1, lines.stream().filter(l -> l.contains("Eyeless")).count());
    }

    @Test
    void findInMemoryIsCaseInsensitiveSubstring() throws Exception {
        Files.writeString(memoryFile, "Pink Floyd|Wish You Were Here|334\n", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "", StandardCharsets.UTF_8);

        MusicStorageService storage = storageWithEmptySource();

        assertTrue(storage.findInMemory("WISH YOU").isPresent());
        assertTrue(storage.findInMemory("pink floyd").isPresent());
        assertTrue(storage.findInMemory("were here").isPresent());
        assertTrue(storage.findInMemory("unknown track xyz").isEmpty());
    }

    // ---- очередь ----

    @Test
    void addToQueueWritesUniqueQueriesOnly() {
        MusicStorageService storage = storageWithEmptySource();

        assertTrue(storage.addToQueue("never gonna give you up"));
        assertFalse(storage.addToQueue("Never Gonna Give You Up")); // дубль без учёта регистра
        assertTrue(storage.addToQueue("bohemian"));
        assertFalse(storage.addToQueue("  "));
        assertFalse(storage.addToQueue(null));

        List<String> queue = storage.listQueue();
        assertEquals(2, queue.size());
        assertEquals("never gonna give you up", queue.get(0));
        assertEquals("bohemian", queue.get(1));
    }

    @Test
    void processQueueLoadsFromExternalSourceAndClearsQueue() throws Exception {
        Files.writeString(memoryFile, "", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "eyeless\nunknown song\n", StandardCharsets.UTF_8);

        Track eyeless = new Track("Slipknot", "Eyeless", Duration.ofSeconds(242));
        AtomicInteger apiCalls = new AtomicInteger();

        ExternalTrackSource fakeApi = query -> {
            apiCalls.incrementAndGet();
            if (query.equalsIgnoreCase("eyeless")) {
                return Optional.of(eyeless);
            }
            return Optional.empty();
        };

        MusicStorageService storage = storage(fakeApi);
        int loaded = storage.processQueueOnStartup();

        assertEquals(1, loaded);
        assertEquals(2, apiCalls.get());
        assertTrue(storage.findInMemory("eyeless").isPresent());
        assertEquals("Slipknot", storage.findInMemory("eyeless").get().artist());

        // не найденный остаётся в очереди
        List<String> remaining = storage.listQueue();
        assertEquals(List.of("unknown song"), remaining);
    }

    @Test
    void processQueueSkipsItemsAlreadyInMemoryWithoutCallingApi() throws Exception {
        Files.writeString(memoryFile, "Slipknot|Eyeless|242\n", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "eyeless\n", StandardCharsets.UTF_8);

        AtomicInteger apiCalls = new AtomicInteger();
        ExternalTrackSource fakeApi = query -> {
            apiCalls.incrementAndGet();
            return Optional.empty();
        };

        MusicStorageService storage = storage(fakeApi);
        int loaded = storage.processQueueOnStartup();

        assertEquals(0, loaded);
        assertEquals(0, apiCalls.get()); // уже в памяти — API не трогаем
        assertTrue(storage.listQueue().isEmpty());
    }

    @Test
    void processQueueDoesNotDuplicateTracksInMemory() throws Exception {
        Files.writeString(memoryFile, "", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "track a\ntrack b\n", StandardCharsets.UTF_8);

        Track same = new Track("Artist", "Same Title", Duration.ofSeconds(100));
        ExternalTrackSource fakeApi = query -> Optional.of(same);

        MusicStorageService storage = storage(fakeApi);
        int loaded = storage.processQueueOnStartup();

        // второй раз та же пара artist|title — не дублируем
        assertEquals(1, loaded);
        assertEquals(1, storage.getAllSavedTracks().size());
        assertTrue(storage.listQueue().isEmpty());

        List<String> lines = Files.readAllLines(memoryFile, StandardCharsets.UTF_8).stream()
                .filter(s -> !s.isBlank())
                .toList();
        assertEquals(1, lines.size());
    }

    @Test
    void processQueueEmptyDoesNothing() throws Exception {
        Files.writeString(memoryFile, "", StandardCharsets.UTF_8);
        Files.writeString(queueFile, "", StandardCharsets.UTF_8);

        AtomicInteger apiCalls = new AtomicInteger();
        MusicStorageService storage = storage(q -> {
            apiCalls.incrementAndGet();
            return Optional.empty();
        });

        assertEquals(0, storage.processQueueOnStartup());
        assertEquals(0, apiCalls.get());
    }
}
