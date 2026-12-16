package com.flowme.core.service;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.exception.TrackNotFoundException;
import com.flowme.core.storage.Database;
import com.flowme.core.storage.JdbcLoadQueueStore;
import com.flowme.core.storage.JdbcTrackStore;
import com.flowme.core.storage.JdbcUserStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest {

    private UserService users;
    private JdbcTrackStore tracks;
    private JdbcUserStore userStore;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        tracks = new JdbcTrackStore(db);
        JdbcLoadQueueStore queue = new JdbcLoadQueueStore(db);
        userStore = new JdbcUserStore(db);
        MusicStorageService storage = new MusicStorageService(tracks, queue, q -> Optional.empty());
        users = new UserService(storage, userStore);

        tracks.saveIfAbsent(new Track("Queen", "Bohemian Rhapsody", Duration.ofSeconds(355)));
        tracks.saveIfAbsent(new Track("Nirvana", "Smells Like Teen Spirit", Duration.ofSeconds(301)));
    }

    /** Создание плейлиста и его появление в списке. */
    @Test
    void createPlaylistAndList() {
        String created = users.createPlaylist(10L, "Drive");
        assertTrue(created.contains("Drive"));

        String list = users.listPlaylists(10L);
        assertTrue(list.contains("Drive"));
    }

    /** Добавление трека из памяти в плейлист и проверка через showPlaylist. */
    @Test
    void addTrackToPlaylistFromMemory() {
        users.createPlaylist(10L, "Drive");
        String msg = users.addTrackToPlaylist(10L, "Drive", "bohemian");
        assertTrue(msg.contains("добавлено") || msg.contains("Добавлено") || msg.contains("Queen"));

        String show = users.showPlaylist(10L, "Drive");
        assertTrue(show.contains("Queen"));
        assertTrue(show.contains("Bohemian"));
    }

    /** /fav добавляет трек в личную коллекцию пользователя. */
    @Test
    void favAddsToPersonalCollection() {
        String msg = users.addTrackToCollection(7L, "nirvana");
        assertTrue(msg.contains("Nirvana"));

        String list = users.listUserTracks(7L);
        assertTrue(list.contains("Nirvana"));
    }

    /** Коллекция и плейлисты сохраняются в БД и читаются без кэша UserService. */
    @Test
    void collectionAndPlaylistSurviveReloadFromDb() {
        users.getOrCreate(42L, "Anna");
        users.addTrackToCollection(42L, "queen");
        users.createPlaylist(42L, "Road");
        users.addTrackToPlaylist(42L, "Road", "nirvana");

        // Читаем напрямую из БД (без кэша UserService)
        var loaded = userStore.find(42L).orElseThrow();
        assertEquals("Anna", loaded.displayName());
        assertEquals(1, loaded.tracks().size());
        assertEquals(1, loaded.playlists().size());
        assertEquals(1, loaded.findPlaylist("Road").orElseThrow().size());
        assertEquals("Nirvana", loaded.findPlaylist("Road").orElseThrow().tracks().get(0).artist());
    }

    /** Добавление неизвестного трека в плейлист бросает TrackNotFoundException. */
    @Test
    void unknownTrackThrows() {
        users.createPlaylist(1L, "X");
        assertThrows(TrackNotFoundException.class,
                () -> users.addTrackToPlaylist(1L, "X", "no such track xyz"));
    }

    /** Пустое имя плейлиста — InvalidArgumentException. */
    @Test
    void emptyPlaylistNameThrows() {
        assertThrows(InvalidArgumentException.class, () -> users.createPlaylist(1L, "  "));
    }

    /** Дубликат имени плейлиста (разный регистр) запрещён. */
    @Test
    void duplicatePlaylistNameThrows() {
        users.createPlaylist(1L, "Chill");
        assertThrows(InvalidArgumentException.class, () -> users.createPlaylist(1L, "chill"));
    }

    /** Повторное добавление того же трека в избранное сообщает, что он уже там. */
    @Test
    void favDuplicateReportsAlreadyThere() {
        users.addTrackToCollection(3L, "queen");
        String second = users.addTrackToCollection(3L, "Bohemian");
        assertTrue(second.toLowerCase().contains("уже"));
    }
}
