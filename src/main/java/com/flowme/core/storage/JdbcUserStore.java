package com.flowme.core.storage;

import com.flowme.core.domain.Playlist;
import com.flowme.core.domain.Track;
import com.flowme.core.domain.User;
import com.flowme.core.port.UserStore;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Optional;

/**
 * JDBC-реализация {@link UserStore}: пользователи, личная коллекция и плейлисты в H2/SQL.
 * Точечные операции идемпотентны (повторный вызов не дублирует строки).
 */
public class JdbcUserStore implements UserStore {

    private final Database db;

    public JdbcUserStore(Database db) {
        this.db = db;
    }

    @Override
    public Optional<User> find(long id) {
        try (Connection c = db.open()) {
            String name;
            try (PreparedStatement ps = c.prepareStatement("SELECT display_name FROM users WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    name = rs.getString(1);
                }
            }

            User user = new User(id, name);

            String tracksSql = "SELECT t.artist, t.title, t.length_sec FROM user_tracks ut "
                    + "JOIN tracks t ON t.id = ut.track_id WHERE ut.user_id = ? ORDER BY ut.id";
            try (PreparedStatement ps = c.prepareStatement(tracksSql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        user.addTrack(JdbcTrackStore.read(rs));
                    }
                }
            }

            String plSql = "SELECT id, name FROM playlists WHERE user_id = ? ORDER BY id";
            try (PreparedStatement ps = c.prepareStatement(plSql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long playlistId = rs.getLong("id");
                        String playlistName = rs.getString("name");
                        Playlist playlist = user.addPlaylist(playlistName);
                        loadPlaylistTracks(c, playlistId, playlist);
                    }
                }
            }

            return Optional.of(user);
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка чтения пользователя: " + e.getMessage(), e);
        }
    }

    private void loadPlaylistTracks(Connection c, long playlistId, Playlist playlist) throws SQLException {
        String sql = "SELECT t.artist, t.title, t.length_sec FROM playlist_tracks pt "
                + "JOIN tracks t ON t.id = pt.track_id WHERE pt.playlist_id = ? ORDER BY pt.id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, playlistId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    playlist.addTrack(JdbcTrackStore.read(rs));
                }
            }
        }
    }

    @Override
    public void saveUser(long id, String displayName) {
        try (Connection c = db.open()) {
            try (PreparedStatement ps = c.prepareStatement("UPDATE users SET display_name = ? WHERE id = ?")) {
                ps.setString(1, displayName);
                ps.setLong(2, id);
                if (ps.executeUpdate() > 0) {
                    return;
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO users (id, display_name) VALUES (?, ?)")) {
                ps.setLong(1, id);
                ps.setString(2, displayName);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка сохранения пользователя: " + e.getMessage(), e);
        }
    }

    @Override
    public void addCollectionTrack(long userId, Track track) {
        try (Connection c = db.open()) {
            c.setAutoCommit(false);
            try {
                ensureUser(c, userId);
                long trackId = JdbcTrackStore.findOrInsertId(c, track);
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO user_tracks (user_id, track_id) VALUES (?, ?)")) {
                    ps.setLong(1, userId);
                    ps.setLong(2, trackId);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    if (!Keys.isUniqueViolation(e)) {
                        throw e;
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка добавления трека в коллекцию: " + e.getMessage(), e);
        }
    }

    @Override
    public void createPlaylist(long userId, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        String trimmed = name.trim();
        String nameKey = trimmed.toLowerCase(Locale.ROOT);
        try (Connection c = db.open()) {
            c.setAutoCommit(false);
            try {
                ensureUser(c, userId);
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO playlists (user_id, name, name_key) VALUES (?, ?, ?)")) {
                    ps.setLong(1, userId);
                    ps.setString(2, trimmed);
                    ps.setString(3, nameKey);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    if (!Keys.isUniqueViolation(e)) {
                        throw e;
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка создания плейлиста: " + e.getMessage(), e);
        }
    }

    @Override
    public void addPlaylistTrack(long userId, String playlistName, Track track) {
        if (playlistName == null || playlistName.isBlank()) {
            return;
        }
        String trimmed = playlistName.trim();
        String nameKey = trimmed.toLowerCase(Locale.ROOT);
        try (Connection c = db.open()) {
            c.setAutoCommit(false);
            try {
                ensureUser(c, userId);
                long playlistId = findOrCreatePlaylistId(c, userId, trimmed, nameKey);
                long trackId = JdbcTrackStore.findOrInsertId(c, track);
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO playlist_tracks (playlist_id, track_id) VALUES (?, ?)")) {
                    ps.setLong(1, playlistId);
                    ps.setLong(2, trackId);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    if (!Keys.isUniqueViolation(e)) {
                        throw e;
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка добавления трека в плейлист: " + e.getMessage(), e);
        }
    }

    @Override
    public void save(User user) {
        try (Connection c = db.open()) {
            c.setAutoCommit(false);
            try {
                upsertUser(c, user);

                try (PreparedStatement ps = c.prepareStatement("DELETE FROM user_tracks WHERE user_id = ?")) {
                    ps.setLong(1, user.id());
                    ps.executeUpdate();
                }
                for (Track track : user.tracks()) {
                    long trackId = JdbcTrackStore.findOrInsertId(c, track);
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO user_tracks (user_id, track_id) VALUES (?, ?)")) {
                        ps.setLong(1, user.id());
                        ps.setLong(2, trackId);
                        ps.executeUpdate();
                    }
                }

                try (PreparedStatement ps = c.prepareStatement("DELETE FROM playlists WHERE user_id = ?")) {
                    ps.setLong(1, user.id());
                    ps.executeUpdate();
                }
                for (Playlist playlist : user.playlists()) {
                    long playlistId = insertPlaylist(c, user.id(), playlist.name());
                    for (Track track : playlist.tracks()) {
                        long trackId = JdbcTrackStore.findOrInsertId(c, track);
                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO playlist_tracks (playlist_id, track_id) VALUES (?, ?)")) {
                            ps.setLong(1, playlistId);
                            ps.setLong(2, trackId);
                            ps.executeUpdate();
                        }
                    }
                }

                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка сохранения пользователя: " + e.getMessage(), e);
        }
    }

    private void ensureUser(Connection c, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM users WHERE id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return;
                }
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO users (id, display_name) VALUES (?, NULL)")) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        }
    }

    private long findOrCreatePlaylistId(Connection c, long userId, String name, String nameKey)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM playlists WHERE user_id = ? AND name_key = ?")) {
            ps.setLong(1, userId);
            ps.setString(2, nameKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        }
        return insertPlaylist(c, userId, name);
    }

    private long insertPlaylist(Connection c, long userId, String name) throws SQLException {
        String nameKey = name.trim().toLowerCase(Locale.ROOT);
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO playlists (user_id, name, name_key) VALUES (?, ?, ?)",
                new String[]{"id"})) {
            ps.setLong(1, userId);
            ps.setString(2, name.trim());
            ps.setString(3, nameKey);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void upsertUser(Connection c, User user) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE users SET display_name = ? WHERE id = ?")) {
            ps.setString(1, user.displayName());
            ps.setLong(2, user.id());
            if (ps.executeUpdate() > 0) {
                return;
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO users (id, display_name) VALUES (?, ?)")) {
            ps.setLong(1, user.id());
            ps.setString(2, user.displayName());
            ps.executeUpdate();
        }
    }
}
