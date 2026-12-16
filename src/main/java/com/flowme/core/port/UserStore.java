
package com.flowme.core.port;

import com.flowme.core.domain.Track;
import com.flowme.core.domain.User;

import java.util.Optional;

/**
 * Хранилище пользователей: личная коллекция треков и плейлисты.
 * Операции точечные и идемпотентные: повторный вызов с теми же данными ничего не дублирует.
 */
public interface UserStore {

    /** Загружает пользователя вместе с коллекцией и плейлистами. */
    Optional<User> find(long id);

    /** Создаёт пользователя; если displayName не null — обновляет имя. */
    void saveUser(long id, String displayName);

    /** Добавляет трек в личную коллекцию (трек при необходимости появится и в общей таблице tracks). */
    void addCollectionTrack(long userId, Track track);

    /** Создаёт плейлист (имена не различаются по регистру). Если такой уже есть — ничего не делает. */
    void createPlaylist(long userId, String name);

    /** Добавляет трек в плейлист; если плейлиста ещё нет в базе, создаёт его. */
    void addPlaylistTrack(long userId, String playlistName, Track track);

    void save(User user);
}