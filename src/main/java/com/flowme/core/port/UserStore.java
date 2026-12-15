package com.flowme.core.port;

import com.flowme.core.domain.User;

import java.util.Optional;

/** Хранилище пользователей и их личных треков. (Плейлисты пока не сохраняются.) */
public interface UserStore {

    Optional<User> find(long id);

    /** Создаёт или обновляет пользователя и полностью заменяет его список личных треков. */
    void save(User user);
}
