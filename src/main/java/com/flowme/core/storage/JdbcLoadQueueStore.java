package com.flowme.core.storage;

import com.flowme.core.port.LoadQueueStore;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class JdbcLoadQueueStore implements LoadQueueStore {

    private static final int MAX_QUERY_LENGTH = 500;

    private final Database db;

    public JdbcLoadQueueStore(Database db) {
        this.db = db;
    }

    @Override
    public boolean add(String query, Long requestedBy) {
        String line = query == null ? "" : query.trim();
        if (line.isEmpty()) {
            return false;
        }
        if (line.length() > MAX_QUERY_LENGTH) {
            line = line.substring(0, MAX_QUERY_LENGTH);
        }
        String key = Keys.normalize(line);

        try (Connection c = db.open()) {
            try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM load_queue WHERE query_key = ?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return false;
                    }
                }
            }
            String sql = "INSERT INTO load_queue (query_text, query_key, requested_by) VALUES (?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, line);
                ps.setString(2, key);
                if (requestedBy == null) {
                    ps.setNull(3, Types.BIGINT);
                } else {
                    ps.setLong(3, requestedBy);
                }
                ps.executeUpdate();
                return true;
            }
        } catch (SQLException e) {
            if (Keys.isUniqueViolation(e)) {
                return false;
            }
            throw new IllegalStateException("Ошибка записи в очередь: " + e.getMessage(), e);
        }
    }

    @Override
    public List<QueueItem> pending() {
        String sql = "SELECT id, query_text, attempts FROM load_queue WHERE status = 'PENDING' ORDER BY id";
        try (Connection c = db.open();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<QueueItem> items = new ArrayList<>();
            while (rs.next()) {
                items.add(new QueueItem(rs.getLong("id"), rs.getString("query_text"), rs.getInt("attempts")));
            }
            return items;
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка чтения очереди: " + e.getMessage(), e);
        }
    }

    @Override
    public void markDone(long id) {
        String sql = "UPDATE load_queue SET status = 'DONE', updated_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection c = db.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка обновления очереди: " + e.getMessage(), e);
        }
    }

    @Override
    public void recordFailedAttempt(long id, int maxAttempts) {
        String sql = "UPDATE load_queue SET attempts = attempts + 1, "
                + "status = CASE WHEN attempts + 1 >= ? THEN 'NOT_FOUND' ELSE 'PENDING' END, "
                + "updated_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection c = db.open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, maxAttempts);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Ошибка обновления очереди: " + e.getMessage(), e);
        }
    }
}
