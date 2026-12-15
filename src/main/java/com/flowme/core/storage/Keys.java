package com.flowme.core.storage;

import com.flowme.core.domain.Track;

import java.sql.SQLException;
import java.util.Locale;

/** Нормализация ключей — та же, что была в MusicStorageService (lower-case + trim). */
final class Keys {

    private Keys() {}

    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).trim();
    }

    /** Ключ уникальности трека: artist|title. */
    static String unique(Track t) {
        return normalize(t.artist() + "|" + t.title());
    }

    /** Строка для поиска по подстроке: artist title. */
    static String search(Track t) {
        return normalize(t.artist() + " " + t.title());
    }

    /** Чтобы символы % и _ в запросе пользователя не работали как маски LIKE. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** SQLSTATE 23505 — нарушение уникальности (одинаково в H2 и PostgreSQL). */
    static boolean isUniqueViolation(SQLException e) {
        return "23505".equals(e.getSQLState());
    }
}
