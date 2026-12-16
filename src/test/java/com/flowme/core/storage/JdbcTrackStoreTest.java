package com.flowme.core.storage;

import com.flowme.core.domain.Track;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JdbcTrackStoreTest {

    private JdbcTrackStore store;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        store = new JdbcTrackStore(db);
    }

    private static Track track(String artist, String title, int sec) {
        return new Track(artist, title, Duration.ofSeconds(sec));
    }

    /** saveIfAbsent вставляет трек один раз; повтор (даже с другим регистром) возвращает false. */
    @Test
    void saveIfAbsentInsertsOnce() {
        Track t = track("Queen", "Bohemian Rhapsody", 355);
        assertTrue(store.saveIfAbsent(t));
        assertFalse(store.saveIfAbsent(t));
        assertFalse(store.saveIfAbsent(track("queen", "bohemian rhapsody", 100)));

        List<Track> all = store.findAll();
        assertEquals(1, all.size());
        assertEquals(355, all.get(0).length().getSeconds());
    }

    /** Поиск по подстроке без учёта регистра; пустой/несуществующий запрос — empty. */
    @Test
    void findByQuerySubstringCaseInsensitive() {
        store.saveIfAbsent(track("Queen", "Bohemian Rhapsody", 355));
        store.saveIfAbsent(track("Nirvana", "Smells Like Teen Spirit", 301));

        Optional<Track> found = store.findByQuery("bohemian");
        assertTrue(found.isPresent());
        assertEquals("Queen", found.get().artist());

        assertTrue(store.findByQuery("NIRVANA smells").isPresent());
        assertTrue(store.findByQuery("no-such-track-xyz").isEmpty());
        assertTrue(store.findByQuery("   ").isEmpty());
    }

    /** findAll возвращает треки в порядке вставки. */
    @Test
    void findAllReturnsInInsertionOrder() {
        store.saveIfAbsent(track("A", "One", 10));
        store.saveIfAbsent(track("B", "Two", 20));
        store.saveIfAbsent(track("C", "Three", 30));

        List<Track> all = store.findAll();
        assertEquals(3, all.size());
        assertEquals("A", all.get(0).artist());
        assertEquals("C", all.get(2).artist());
    }
}
