package com.flowme.core.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Именованный плейлист пользователя. */
public class Playlist {

    private final String name;
    private final List<Track> tracks = new ArrayList<>();

    public Playlist(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Название плейлиста не может быть пустым");
        }
        this.name = name.trim();
    }

    public String name() {
        return name;
    }

    public List<Track> tracks() {
        return Collections.unmodifiableList(tracks);
    }

    public boolean addTrack(Track track) {
        Objects.requireNonNull(track, "track");
        String key = keyOf(track);
        boolean exists = tracks.stream().anyMatch(t -> keyOf(t).equals(key));
        if (exists) {
            return false;
        }
        tracks.add(track);
        return true;
    }

    public int size() {
        return tracks.size();
    }

    public String format() {
        if (tracks.isEmpty()) {
            return "📂 " + name + " (пусто)";
        }
        StringBuilder sb = new StringBuilder("📂 ").append(name).append(" (").append(tracks.size()).append("):\n");
        for (int i = 0; i < tracks.size(); i++) {
            sb.append(i + 1).append(". ").append(tracks.get(i).format()).append('\n');
        }
        return sb.toString().trim();
    }

    private static String keyOf(Track t) {
        return (t.artist() + "|" + t.title()).toLowerCase(Locale.ROOT).trim();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Playlist that)) return false;
        return name.equalsIgnoreCase(that.name);
    }

    @Override
    public int hashCode() {
        return name.toLowerCase(Locale.ROOT).hashCode();
    }
}
