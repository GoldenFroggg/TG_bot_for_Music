package com.flowme.core.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    private static Track track(String artist, String title) {
        return new Track(artist, title, Duration.ofSeconds(180));
    }

    @Test
    void addTrackToCollectionWithoutDuplicates() {
        User user = new User(1L, "Alice");
        Track t = track("Queen", "Bohemian Rhapsody");

        assertTrue(user.addTrack(t));
        assertFalse(user.addTrack(t));
        assertFalse(user.addTrack(track("queen", "bohemian rhapsody")));
        assertEquals(1, user.tracks().size());
    }

    @Test
    void createPlaylistAndAddTrack() {
        User user = new User(42L);
        Playlist pl = user.addPlaylist("Road");

        assertEquals("Road", pl.name());
        assertEquals(1, user.playlists().size());

        assertTrue(user.addTrackToPlaylist("road", track("Nirvana", "Smells Like Teen Spirit")));
        assertFalse(user.addTrackToPlaylist("Road", track("Nirvana", "Smells Like Teen Spirit")));
        assertEquals(1, user.findPlaylist("Road").orElseThrow().size());
    }

    @Test
    void duplicatePlaylistNameThrows() {
        User user = new User(1L);
        user.addPlaylist("Chill");
        assertThrows(IllegalArgumentException.class, () -> user.addPlaylist("chill"));
    }

    @Test
    void addToMissingPlaylistThrows() {
        User user = new User(1L);
        assertThrows(IllegalArgumentException.class,
                () -> user.addTrackToPlaylist("NoSuch", track("A", "B")));
    }
}
