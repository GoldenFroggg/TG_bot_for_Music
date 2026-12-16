package com.flowme.core.port;

import java.util.List;

/** Очередь запросов на подгрузку треков из внешнего источника. */
public interface LoadQueueStore {

    /** Элемент очереди, ожидающий обработки. */
    record QueueItem(long id, String query, int attempts) {}

    /**
     * Добавляет запрос, если такого ещё нет (без учёта регистра).
     * @param requestedBy id пользователя Telegram или null
     * @return true, если добавили; false, если уже был
     */
    boolean add(String query, Long requestedBy);

    /** Необработанные запросы в порядке добавления. */
    List<QueueItem> pending();

    /** Запрос обработан (трек подгружен или уже был в памяти). */
    void markDone(long id);

    /**
     * Источник ответил «не найдено»: +1 к попыткам;
     * когда попыток станет maxAttempts, запрос получает статус NOT_FOUND и уходит из очереди.
     */
    void recordFailedAttempt(long id, int maxAttempts);
}
