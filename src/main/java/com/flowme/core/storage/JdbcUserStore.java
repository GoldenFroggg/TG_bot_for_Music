package com.flowme.core.storage;

import com.flowme.core.domain.Track;
import com.flowme.core.domain.User;
import com.flowme.core.port.UserStore;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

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
            String sql = "SELECT t.artist, t.title, t.length_sec FROM user_tracks ut "
                    + "JOIN tracks t ON t.id = ut.track_id WHERE ut.user_id = ? ORDER BY ut.id";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        user.addTrack(JdbcTrackStore.read(rs));
                    }
                }
            }
            return Optional.of(user);
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка чтения пользователя: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveUser(long id, String displayName) {

    }

    @Override
    public void addCollectionTrack(long userId, Track track) {

    }

    @Override
    public void createPlaylist(long userId, String name) {

    }

    @Override
    public void addPlaylistTrack(long userId, String playlistName, Track track) {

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
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка сохранения пользователя: " + e.getMessage(), e);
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
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO users (id, display_name) VALUES (?, ?)")) {
            ps.setLong(1, user.id());
            ps.setString(2, user.displayName());
            ps.executeUpdate();
        }
    }
}
