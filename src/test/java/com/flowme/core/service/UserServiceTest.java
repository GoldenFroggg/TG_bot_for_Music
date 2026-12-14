package com.flowme.core.service;

import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.exception.TrackNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest {

    @TempDir
    Path tempDir;

    private UserService users;

    @BeforeEach
    void setUp() throws Exception {
        Path memory = tempDir.resolve("tracks_memory.txt");
        Path queue = tempDir.resolve("tracks_queue.txt");
        Files.writeString(memory, """
                Queen|Bohemian Rhapsody|355
                Nirvana|Smells Like Teen Spirit|301
                """, StandardCharsets.UTF_8);
        Files.writeString(queue, "", StandardCharsets.UTF_8);
        MusicStorageService storage = new MusicStorageService(
                memory.toString(), queue.toString(), q -> Optional.empty());
        users = new UserService(storage);
    }

    @Test
    void createPlaylistAndList() {
        String created = users.createPlaylist(10L, "Drive");
        assertTrue(created.contains("Drive"));

        String list = users.listPlaylists(10L);
        assertTrue(list.contains("Drive"));
    }

    @Test
    void addTrackToPlaylistFromMemory() {
        users.createPlaylist(10L, "Drive");
        String msg = users.addTrackToPlaylist(10L, "Drive", "bohemian");
        assertTrue(msg.contains("добавлено") || msg.contains("Добавлено") || msg.contains("Queen"));

        String show = users.showPlaylist(10L, "Drive");
        assertTrue(show.contains("Queen"));
        assertTrue(show.contains("Bohemian"));
    }

    @Test
    void favAddsToPersonalCollection() {
        String msg = users.addTrackToCollection(7L, "nirvana");
        assertTrue(msg.contains("Nirvana"));

        String list = users.listUserTracks(7L);
        assertTrue(list.contains("Nirvana"));
    }

    @Test
    void unknownTrackThrows() {
        users.createPlaylist(1L, "X");
        assertThrows(TrackNotFoundException.class,
                () -> users.addTrackToPlaylist(1L, "X", "no such track xyz"));
    }

    @Test
    void emptyPlaylistNameThrows() {
        assertThrows(InvalidArgumentException.class, () -> users.createPlaylist(1L, "  "));
    }
}
