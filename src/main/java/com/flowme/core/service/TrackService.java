package com.flowme.core.service;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.TrackNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Логика /track во время работы — только локальная память.
 * Внешний API вызывается исключительно при старте через
 * {@link MusicStorageService#processQueueOnStartup()}.
 */
@Service
public class TrackService {

    private static final int SIMILAR_LIMIT = 5;

    private final MusicStorageService storage;

    public TrackService(MusicStorageService storage) {
        this.storage = storage;
    }

    /** Только память. Нет в памяти → очередь (без API). */
    public TrackLookupResult lookup(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            throw new TrackNotFoundException(q);
        }

        Optional<Track> fromMemory = storage.findInMemory(q);
        if (fromMemory.isPresent()) {
            return TrackLookupResult.found(fromMemory.get());
        }

        boolean added = storage.addToQueue(q);
        String message = added
                ? "Трека «" + q + "» нет в базе. Добавил в очередь на подгрузку — загрузим при следующем запуске."
                : "Трека «" + q + "» нет в базе. Он уже стоит в очереди на подгрузку.";
        return TrackLookupResult.queued(message);
    }

    public Track getTrack(String query) {
        TrackLookupResult result = lookup(query);
        if (result.isFound()) {
            return result.track();
        }
        throw new TrackNotFoundException(query);
    }

    /** Похожие — из уже сохранённых в памяти (без API). */
    public List<Track> getSimilar(String query) {
        Track base = storage.findInMemory(query)
                .orElseThrow(() -> new TrackNotFoundException(query));
        return storage.getAllSavedTracks().stream()
                .filter(t -> !t.equals(base))
                .limit(SIMILAR_LIMIT)
                .toList();
    }
}
