package com.flowme.core.storage;

import com.flowme.core.domain.Track;
import com.flowme.core.port.TrackStore;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcTrackStore implements TrackStore {

    private final Database db;

    public JdbcTrackStore(Database db) {
        this.db = db;
    }

    @Override
    public Optional<Track> findByQuery(String query) {
        String q = Keys.normalize(query);
        if (q.isEmpty()) {
            return Optional.empty();
        }
        String sql = "SELECT artist, title, length_sec FROM tracks "
                + "WHERE search_key LIKE ? ESCAPE '\\' ORDER BY id LIMIT 1";
        try (Connection c = db.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, "%" + Keys.escapeLike(q) + "%");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка поиска трека: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean saveIfAbsent(Track track) {
        try (Connection c = db.open()) {
            if (findId(c, Keys.unique(track)) != null) {
                return false;
            }
            insert(c, track);
            return true;
        } catch (SQLException e) {
            if (Keys.isUniqueViolation(e)) {
                return false; // такой трек успели добавить параллельно
            }
            throw new IllegalStateException("Ошибка записи трека: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Track> findAll() {
        String sql = "SELECT artist, title, length_sec FROM tracks ORDER BY id";
        try (Connection c = db.open();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Track> result = new ArrayList<>();
            while (rs.next()) {
                result.add(read(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка чтения треков: " + e.getMessage(), e);
        }
    }

    // ---- общие операции (используются и в JdbcUserStore, в рамках его транзакции) ----

    static Long findId(Connection c, String uniqueKey) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM tracks WHERE unique_key = ?")) {
            ps.setString(1, uniqueKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    static long insert(Connection c, Track t) throws SQLException {
        String sql = "INSERT INTO tracks (artist, title, length_sec, unique_key, search_key) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, new String[]{"id"})) {
            ps.setString(1, t.artist());
            ps.setString(2, t.title());
            ps.setLong(3, t.length() != null ? t.length().getSeconds() : 0);
            ps.setString(4, Keys.unique(t));
            ps.setString(5, Keys.search(t));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    static long findOrInsertId(Connection c, Track t) throws SQLException {
        Long id = findId(c, Keys.unique(t));
        return id != null ? id : insert(c, t);
    }

    static Track read(ResultSet rs) throws SQLException {
        return new Track(rs.getString("artist"), rs.getString("title"),
                Duration.ofSeconds(Math.max(0, rs.getLong("length_sec"))));
    }
}
