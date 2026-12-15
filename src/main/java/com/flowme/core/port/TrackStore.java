package com.flowme.core.port;

import com.flowme.core.domain.Track;

import java.util.List;
import java.util.Optional;

/** Хранилище известных боту треков («память»). */
public interface TrackStore {

    /** Поиск по подстроке «исполнитель название», без учёта регистра. */
    Optional<Track> findByQuery(String query);

    /** @return true, если трек добавлен; false, если такой уже был. */
    boolean saveIfAbsent(Track track);

    List<Track> findAll();
}
