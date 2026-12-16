package com.flowme.core.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class PlaylistTest {

    private static Track track(String artist, String title) {
        return new Track(artist, title, Duration.ofSeconds(180));
    }

    /** Пустое или null-имя плейлиста должно вызывать исключение. */
    @Test
    void blankNameThrows() {
        assertThrows(IllegalArgumentException.class, () -> new Playlist("  "));
        assertThrows(IllegalArgumentException.class, () -> new Playlist(null));
    }

    /** Один и тот же трек (без учёта регистра) не добавляется дважды. */
    @Test
    void addTrackWithoutDuplicates() {
        Playlist pl = new Playlist("Road");
        assertTrue(pl.addTrack(track("Queen", "Bohemian Rhapsody")));
        assertFalse(pl.addTrack(track("queen", "bohemian rhapsody")));
        assertEquals(1, pl.size());
    }

    /** format() включает название плейлиста и данные треков. */
    @Test
    void formatContainsNameAndTracks() {
        Playlist pl = new Playlist("Drive");
        pl.addTrack(track("Nirvana", "Lithium"));
        String text = pl.format();
        assertTrue(text.contains("Drive"));
        assertTrue(text.contains("Nirvana"));
        assertTrue(text.contains("Lithium"));
    }
}
