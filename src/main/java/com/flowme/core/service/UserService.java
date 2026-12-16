package com.flowme.core.service;

import com.flowme.core.domain.Playlist;
import com.flowme.core.domain.Track;
import com.flowme.core.domain.User;
import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.exception.TrackNotFoundException;
import com.flowme.core.port.UserStore;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Работа с пользователями: коллекция треков и плейлисты.
 * Данные хранятся в БД (UserStore); загруженные пользователи кэшируются в памяти.
 */
public class UserService {

    private static final int MAX_PLAYLIST_NAME_LENGTH = 100;

    private final Map<Long, User> users = new ConcurrentHashMap<>();
    private final MusicStorageService trackStorage;
    private final UserStore userStore;

    public UserService(MusicStorageService trackStorage, UserStore userStore) {
        this.trackStorage = trackStorage;
        this.userStore = userStore;
    }

    /** Находит пользователя (в кэше или в БД) или создаёт нового. */
    public User getOrCreate(long userId) {
        return users.computeIfAbsent(userId, id -> {
            User loaded = userStore.find(id).orElse(null);
            if (loaded != null) {
                return loaded;
            }
            userStore.saveUser(id, null);
            return new User(id);
        });
    }

    public User getOrCreate(long userId, String displayName) {
        User user = getOrCreate(userId);
        if (displayName != null && !displayName.isBlank() && !displayName.equals(user.displayName())) {
            user.setDisplayName(displayName);
            userStore.saveUser(userId, displayName);
        }
        return user;
    }

    /** Добавляет трек из общей памяти в личную коллекцию пользователя. */
    public String addTrackToCollection(long userId, String trackQuery) {
        Track track = resolveTrack(trackQuery);
        User user = getOrCreate(userId);
        boolean added = user.addTrack(track);
        if (added) {
            userStore.addCollectionTrack(userId, track);
            return "Добавлено в вашу коллекцию:\n" + track.format();
        }
        return "Этот трек уже есть в вашей коллекции:\n" + track.format();
    }

    public String listUserTracks(long userId) {
        User user = getOrCreate(userId);
        List<Track> tracks = user.tracks();
        if (tracks.isEmpty()) {
            return "Ваша коллекция пуста. Добавьте трек: /fav <название>";
        }
        StringBuilder sb = new StringBuilder("Ваши треки (" + tracks.size() + "):\n");
        for (int i = 0; i < tracks.size(); i++) {
            sb.append(i + 1).append(". ").append(tracks.get(i).format()).append('\n');
        }
        return sb.toString().trim();
    }

    /** Создаёт плейлист у пользователя. */
    public String createPlaylist(long userId, String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidArgumentException("Укажите название: /playlist <название>");
        }
        if (name.trim().length() > MAX_PLAYLIST_NAME_LENGTH) {
            throw new InvalidArgumentException(
                    "Название плейлиста слишком длинное (до " + MAX_PLAYLIST_NAME_LENGTH + " символов)");
        }
        try {
            Playlist playlist = getOrCreate(userId).addPlaylist(name);
            userStore.createPlaylist(userId, playlist.name());
            return "Плейлист «" + playlist.name() + "» создан. Добавить трек: /addto "
                    + playlist.name() + " <трек>";
        } catch (IllegalArgumentException e) {
            throw new InvalidArgumentException(e.getMessage());
        }
    }

    public String listPlaylists(long userId) {
        User user = getOrCreate(userId);
        List<Playlist> playlists = user.playlists();
        if (playlists.isEmpty()) {
            return "У вас пока нет плейлистов. Создайте: /playlist <название>";
        }
        StringBuilder sb = new StringBuilder("Ваши плейлисты:\n");
        for (Playlist p : playlists) {
            sb.append("• ").append(p.name()).append(" (").append(p.size()).append(")\n");
        }
        return sb.toString().trim();
    }

    public String showPlaylist(long userId, String name) {
        User user = getOrCreate(userId);
        Playlist playlist = user.findPlaylist(name)
                .orElseThrow(() -> new InvalidArgumentException("Плейлист «" + name + "» не найден"));
        return playlist.format();
    }

    /**
     * Добавляет трек (из общей памяти) в плейлист пользователя.
     * Аргументы: {@code <название плейлиста> <запрос трека>}
     */
    public String addTrackToPlaylist(long userId, String playlistName, String trackQuery) {
        if (playlistName == null || playlistName.isBlank()) {
            throw new InvalidArgumentException("Укажите плейлист: /addto <плейлист> <трек>");
        }
        Track track = resolveTrack(trackQuery);
        User user = getOrCreate(userId);
        try {
            boolean added = user.addTrackToPlaylist(playlistName, track);
            if (added) {
                userStore.addPlaylistTrack(userId, playlistName, track);
                return "В плейлист «" + playlistName + "» добавлено:\n" + track.format();
            }
            return "Трек уже есть в плейлисте «" + playlistName + "»";
        } catch (IllegalArgumentException e) {
            throw new InvalidArgumentException(e.getMessage());
        }
    }

    private Track resolveTrack(String query) {
        if (query == null || query.isBlank()) {
            throw new InvalidArgumentException("Укажите название трека");
        }
        return trackStorage.findInMemory(query)
                .orElseThrow(() -> new TrackNotFoundException(query));
    }
}
