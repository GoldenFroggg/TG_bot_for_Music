package com.flowme.core.storage;

import com.flowme.core.domain.Track;
import com.flowme.core.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class JdbcUserStoreTest {

    private JdbcUserStore store;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        store = new JdbcUserStore(db);
    }

    private static Track track(String artist, String title) {
        return new Track(artist, title, Duration.ofSeconds(200));
    }

    @Test
    void saveAndLoadKeepsNameAndTracksInOrder() {
        User user = new User(42, "Anna");
        user.addTrack(track("Queen", "Bohemian Rhapsody"));
        user.addTrack(track("Nirvana", "Smells Like Teen Spirit"));

        store.save(user);
        User loaded = store.find(42).orElseThrow();

        assertEquals("Anna", loaded.displayName());
        assertEquals(2, loaded.tracks().size());
        assertEquals("Queen", loaded.tracks().get(0).artist());
        assertEquals("Nirvana", loaded.tracks().get(1).artist());
    }

    @Test
    void savingAgainDoesNotDuplicateTracks() {
        User user = new User(1, "Boris");
        user.addTrack(track("Queen", "Bohemian Rhapsody"));
        store.save(user);

        user.addTrack(track("Radiohead", "Karma Police"));
        store.save(user);

        assertEquals(2, store.find(1).orElseThrow().tracks().size());
    }

    @Test
    void unknownUserIsEmpty() {
        assertTrue(store.find(999).isEmpty());
    }
}
