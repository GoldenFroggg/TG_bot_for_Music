package com.flowme.client;

import com.flowme.core.domain.Track;
import com.flowme.core.port.TrackInfoClient;
import com.flowme.core.service.MusicStorageService;

import java.util.List;
import java.util.Optional;

/**
 * Адаптер к {@link MusicStorageService}. Поиск только в памяти, без API.
 */
public class StubTrackInfoClient implements TrackInfoClient {

    private final MusicStorageService storage;

    public StubTrackInfoClient(MusicStorageService storage) {
        this.storage = storage;
    }

    @Override
    public Optional<Track> findTrack(String query) {
        return storage.findInMemory(query);
    }

    @Override
    public List<Track> findSimilar(Track base, int limit) {
        return storage.getAllSavedTracks().stream()
                .filter(t -> !t.equals(base))
                .limit(limit)
                .toList();
    }
}
