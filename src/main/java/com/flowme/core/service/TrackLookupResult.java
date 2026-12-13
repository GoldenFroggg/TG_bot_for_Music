package com.flowme.core.service;

import com.flowme.core.domain.Track;

/** Результат поиска: трек из памяти либо сообщение про очередь. */
public final class TrackLookupResult {

    private final Track track;
    private final String queueMessage;

    private TrackLookupResult(Track track, String queueMessage) {
        this.track = track;
        this.queueMessage = queueMessage;
    }

    public static TrackLookupResult found(Track track) {
        return new TrackLookupResult(track, null);
    }

    public static TrackLookupResult queued(String message) {
        return new TrackLookupResult(null, message);
    }

    public boolean isFound() {
        return track != null;
    }

    public Track track() {
        return track;
    }

    public String queueMessage() {
        return queueMessage;
    }
}
