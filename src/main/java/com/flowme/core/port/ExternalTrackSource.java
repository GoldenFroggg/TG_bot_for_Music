package com.flowme.core.port;

import com.flowme.core.domain.Track;

import java.util.Optional;

/**
 * Внешний источник метаданных треков (MusicBrainz и т.п.).
 * В runtime используется при обработке очереди на старте.
 */
@FunctionalInterface
public interface ExternalTrackSource {

    Optional<Track> find(String query);
}
