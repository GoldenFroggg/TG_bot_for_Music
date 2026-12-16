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

    /** save + find сохраняют имя и порядок треков в коллекции. */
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

    /** Повторный save не дублирует уже сохранённые треки коллекции. */
    @Test
    void savingAgainDoesNotDuplicateTracks() {
        User user = new User(1, "Boris");
        user.addTrack(track("Queen", "Bohemian Rhapsody"));
        store.save(user);

        user.addTrack(track("Radiohead", "Karma Police"));
        store.save(user);

        assertEquals(2, store.find(1).orElseThrow().tracks().size());
    }

    /** find для неизвестного userId возвращает empty. */
    @Test
    void unknownUserIsEmpty() {
        assertTrue(store.find(999).isEmpty());
    }

    /** saveUser создаёт пользователя и позже обновляет displayName. */
    @Test
    void saveUserCreatesAndUpdatesDisplayName() {
        store.saveUser(10L, null);
        assertTrue(store.find(10L).isPresent());
        assertNull(store.find(10L).orElseThrow().displayName());

        store.saveUser(10L, "Ivan");
        assertEquals("Ivan", store.find(10L).orElseThrow().displayName());
    }

    /** addCollectionTrack идемпотентен: один и тот же трек не дублируется. */
    @Test
    void addCollectionTrackIsIdempotent() {
        Track t = track("Queen", "Bohemian Rhapsody");
        store.addCollectionTrack(5L, t);
        store.addCollectionTrack(5L, t);

        User loaded = store.find(5L).orElseThrow();
        assertEquals(1, loaded.tracks().size());
        assertEquals("Queen", loaded.tracks().get(0).artist());
    }

    /** createPlaylist + addPlaylistTrack сохраняются; дубликат трека в плейлисте игнорируется. */
    @Test
    void createPlaylistAndAddTrackPersists() {
        store.createPlaylist(7L, "Road");
        store.addPlaylistTrack(7L, "Road", track("Queen", "Bohemian Rhapsody"));
        store.addPlaylistTrack(7L, "road", track("Queen", "Bohemian Rhapsody")); // duplicate

        User loaded = store.find(7L).orElseThrow();
        assertEquals(1, loaded.playlists().size());
        assertEquals("Road", loaded.playlists().get(0).name());
        assertEquals(1, loaded.playlists().get(0).size());
    }

    /** Создание плейлиста с тем же именем в другом регистре не создаёт дубликат. */
    @Test
    void createPlaylistCaseInsensitiveNoDuplicate() {
        store.createPlaylist(3L, "Chill");
        store.createPlaylist(3L, "chill");

        User loaded = store.find(3L).orElseThrow();
        assertEquals(1, loaded.playlists().size());
    }

    /** Полный round-trip: коллекция + плейлист с несколькими треками читаются обратно. */
    @Test
    void saveRoundTripsPlaylistsWithTracks() {
        User user = new User(11L, "Katya");
        user.addTrack(track("Nirvana", "Lithium"));
        user.addPlaylist("Metal");
        user.addTrackToPlaylist("Metal", track("Slipknot", "Eyeless"));
        user.addTrackToPlaylist("Metal", track("Rammstein", "Du Hast"));

        store.save(user);
        User loaded = store.find(11L).orElseThrow();

        assertEquals(1, loaded.tracks().size());
        assertEquals(1, loaded.playlists().size());
        assertEquals(2, loaded.findPlaylist("metal").orElseThrow().size());
        assertTrue(loaded.findPlaylist("Metal").orElseThrow().tracks().stream()
                .anyMatch(t -> t.artist().equals("Slipknot")));
    }
}
