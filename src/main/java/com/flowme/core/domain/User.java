package com.flowme.core.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Пользователь бота.
 * <ul>
 *   <li>{@code tracks} — личная коллекция (избранное / «мои треки»)</li>
 *   <li>{@code playlists} — именованные плейлисты</li>
 * </ul>
 */
public class User {

    private final long id;
    private String displayName;
    private final List<Track> tracks = new ArrayList<>();
    private final List<Playlist> playlists = new ArrayList<>();

    public User(long id) {
        this(id, null);
    }

    public User(long id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public long id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /** Копия списка личных треков (массив треков). */
    public List<Track> tracks() {
        return Collections.unmodifiableList(tracks);
    }

    public List<Playlist> playlists() {
        return Collections.unmodifiableList(playlists);
    }

    /** Добавляет трек в личную коллекцию. @return false, если уже был */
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

    /**
     * Создаёт плейлист с уникальным (без учёта регистра) именем.
     * @return созданный плейлист
     * @throws IllegalArgumentException если имя пустое или уже занято
     */
    public Playlist addPlaylist(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Укажите название плейлиста");
        }
        String normalized = name.trim();
        boolean exists = playlists.stream()
                .anyMatch(p -> p.name().equalsIgnoreCase(normalized));
        if (exists) {
            throw new IllegalArgumentException("Плейлист «" + normalized + "» уже есть");
        }
        Playlist playlist = new Playlist(normalized);
        playlists.add(playlist);
        return playlist;
    }

    public Optional<Playlist> findPlaylist(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String n = name.trim();
        return playlists.stream()
                .filter(p -> p.name().equalsIgnoreCase(n))
                .findFirst();
    }

    /** Добавляет трек в плейлист по имени. */
    public boolean addTrackToPlaylist(String playlistName, Track track) {
        Playlist playlist = findPlaylist(playlistName)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Плейлист «" + playlistName + "» не найден"));
        return playlist.addTrack(track);
    }

    public String formatSummary() {
        String name = displayName != null && !displayName.isBlank() ? displayName : ("id=" + id);
        return "👤 " + name
                + "\nТреков в коллекции: " + tracks.size()
                + "\nПлейлистов: " + playlists.size();
    }

    private static String keyOf(Track t) {
        return (t.artist() + "|" + t.title()).toLowerCase(Locale.ROOT).trim();
    }
}
