package com.flowme.telegram.command;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.MusicStorageService;
import com.flowme.core.service.TrackService;
import com.flowme.core.storage.Database;
import com.flowme.core.storage.JdbcLoadQueueStore;
import com.flowme.core.storage.JdbcTrackStore;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TrackCommandTest {

    private TrackCommand command;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory();
        db.initSchema();
        JdbcTrackStore tracks = new JdbcTrackStore(db);
        JdbcLoadQueueStore queue = new JdbcLoadQueueStore(db);
        tracks.saveIfAbsent(new Track("Queen", "Bohemian Rhapsody", Duration.ofSeconds(355)));
        MusicStorageService storage = new MusicStorageService(tracks, queue, q -> Optional.empty());
        command = new TrackCommand(new TrackService(storage));
    }

    /** /track с известным названием возвращает информацию о треке. */
    @Test
    void returnsFoundTrack() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "bohemian");
        BotReply reply = command.handle(msg);

        assertTrue(reply.text().contains("Найден трек") || reply.text().contains("Queen"));
        assertTrue(reply.text().contains("Bohemian") || reply.text().contains("Queen"));
    }

    /** Неизвестный трек — сообщение о постановке в очередь. */
    @Test
    void returnsQueueMessageWhenMissing() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "totally unknown track");
        BotReply reply = command.handle(msg);

        assertTrue(reply.text().contains("нет в базе"));
        assertTrue(reply.text().contains("очередь"));
    }

    /** Пустые аргументы /track вызывают InvalidArgumentException. */
    @Test
    void blankArgsThrowInvalidArgument() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "  ");
        assertThrows(InvalidArgumentException.class, () -> command.handle(msg));
    }
}
