package com.flowme.core.storage;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTest {

    /** inMemory() создаёт независимые БД: данные одной не видны в другой. */
    @Test
    void inMemoryCreatesIndependentDatabases() throws Exception {
        Database a = Database.inMemory();
        Database b = Database.inMemory();
        a.initSchema();
        b.initSchema();

        try (Connection ca = a.open(); Statement st = ca.createStatement()) {
            st.executeUpdate("INSERT INTO users (id, display_name) VALUES (1, 'A')");
        }
        try (Connection cb = b.open();
             Statement st = cb.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            rs.next();
            assertEquals(0, rs.getInt(1));
        }
    }

    /** initSchema создаёт все нужные таблицы (TRACKS, USERS, плейлисты, очередь и т.д.). */
    @Test
    void initSchemaCreatesExpectedTables() throws Exception {
        Database db = Database.inMemory();
        db.initSchema();

        try (Connection c = db.open(); Statement st = c.createStatement()) {
            for (String table : new String[]{
                    "TRACKS", "USERS", "USER_TRACKS", "PLAYLISTS", "PLAYLIST_TRACKS", "LOAD_QUEUE"
            }) {
                try (ResultSet rs = st.executeQuery(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = '" + table + "'")) {
                    rs.next();
                    assertEquals(1, rs.getInt(1), "missing table " + table);
                }
            }
        }
    }
}
