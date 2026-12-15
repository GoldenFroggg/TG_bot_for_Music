package com.flowme.core.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

/** Подключение к БД и создание схемы из resources/db/schema.sql. */
public final class Database {

    private final String url;
    private final String user;
    private final String password;

    public Database(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    /** Чистая БД в памяти (для тестов): у каждого вызова своё имя. */
    public static Database inMemory() {
        String name = "flowme_" + UUID.randomUUID().toString().replace("-", "");
        return new Database("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1", "sa", "");
    }

    public Connection open() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Создаёт таблицы, если их ещё нет. */
    public void initSchema() {
        String sql;
        try (InputStream in = Database.class.getResourceAsStream("/db/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("Не найден ресурс db/schema.sql");
            }
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось прочитать db/schema.sql: " + e.getMessage(), e);
        }

        try (Connection c = open(); Statement st = c.createStatement()) {
            for (String part : sql.split(";")) {
                String statement = Arrays.stream(part.split("\\R"))
                        .filter(line -> !line.trim().startsWith("--"))
                        .collect(Collectors.joining("\n"))
                        .trim();
                if (!statement.isEmpty()) {
                    st.execute(statement);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Не удалось создать схему БД: " + e.getMessage(), e);
        }
    }
}
