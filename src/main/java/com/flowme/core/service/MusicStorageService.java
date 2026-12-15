package com.flowme.core.service;

import com.flowme.client.MusicBrainzTrackSource;
import com.flowme.core.domain.Track;
import com.flowme.core.port.ExternalTrackSource;
import com.flowme.core.port.LoadQueueStore;
import com.flowme.core.port.TrackStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Единое хранилище треков: память (БД) и очередь на подгрузку (БД).
 * Внешний API вызывается только из {@link #processQueueOnStartup()}.
 */
public class MusicStorageService {

    /** После стольких ответов «не найдено» подряд запрос уходит из очереди (статус NOT_FOUND). */
    static final int MAX_ATTEMPTS = 3;

    private final ExternalTrackSource externalSource;
    private final TrackStore tracks;
    private final LoadQueueStore queue;

    /** Продакшен: MusicBrainz. */
    public MusicStorageService(TrackStore tracks, LoadQueueStore queue) {
        this(tracks, queue, new MusicBrainzTrackSource());
    }

    /** Для тестов: подмена внешнего источника. */
    public MusicStorageService(TrackStore tracks, LoadQueueStore queue, ExternalTrackSource externalSource) {
        this.tracks = tracks;
        this.queue = queue;
        this.externalSource = externalSource;
    }

    // ---------- память ----------

    /** Поиск только в локальной памяти (без API). */
    public Optional<Track> findInMemory(String query) {
        return tracks.findByQuery(query);
    }

    public List<Track> getAllSavedTracks() {
        return tracks.findAll();
    }

    // ---------- очередь ----------

    /**
     * Добавляет запрос в очередь, если такого ещё нет (без учёта регистра).
     * @return true, если добавили; false, если уже был в очереди
     */
    public boolean addToQueue(String query) {
        return addToQueue(query, null);
    }

    /** То же, но с запоминанием, кто запросил трек (id в Telegram). */
    public boolean addToQueue(String query, Long requestedBy) {
        return queue.add(query, requestedBy);
    }

    public List<String> listQueue() {
        return queue.pending().stream().map(LoadQueueStore.QueueItem::query).toList();
    }

    /**
     * Обработка очереди при старте бота.
     * Для каждого запроса — внешний источник; найденные пишем в память без дублей.
     * «Не найдено» — копим попытки (после MAX_ATTEMPTS запрос уходит из очереди);
     * ошибка источника (нет сети и т.п.) — запрос остаётся в очереди без штрафа.
     *
     * @return сколько треков подгружено
     */
    public synchronized int processQueueOnStartup() {
        List<LoadQueueStore.QueueItem> items = queue.pending();
        if (items.isEmpty()) {
            System.out.println("Очередь подгрузки пуста");
            return 0;
        }

        System.out.println("Обработка очереди: " + items.size() + " запрос(ов)");
        int loaded = 0;
        List<String> stillPending = new ArrayList<>();

        for (LoadQueueStore.QueueItem item : items) {
            String query = item.query();

            if (findInMemory(query).isPresent()) {
                System.out.println("Уже в памяти, убираем из очереди: " + query);
                queue.markDone(item.id());
                continue;
            }

            Optional<Track> found;
            try {
                found = externalSource.find(query);
            } catch (RuntimeException e) {
                System.err.println("Ошибка внешнего источника для «" + query + "»: " + e.getMessage());
                stillPending.add(query);
                continue;
            }

            if (found.isPresent()) {
                Track track = found.get();
                if (tracks.saveIfAbsent(track)) {
                    loaded++;
                    System.out.println("Подгружен: " + track.format());
                } else {
                    System.out.println("Уже был в памяти: " + track.format());
                }
                queue.markDone(item.id());
            } else {
                queue.recordFailedAttempt(item.id(), MAX_ATTEMPTS);
                stillPending.add(query);
                System.out.println("Не найден во внешнем источнике: " + query);
            }
        }

        System.out.println("Очередь обработана: подгружено " + loaded + ", в очереди осталось " + listQueue().size());
        return loaded;
    }
}
