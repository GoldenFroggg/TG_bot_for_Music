package com.flowme.telegram.command;

import com.flowme.core.domain.Track;
import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.MusicStorageService;
import com.flowme.core.service.TrackService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TrackCommandTest {

    @TempDir
    Path tempDir;

    private TrackCommand command;

    @BeforeEach
    void setUp() throws Exception {
        Path memory = tempDir.resolve("tracks_memory.txt");
        Path queue = tempDir.resolve("tracks_queue.txt");
        Files.writeString(memory, "Queen|Bohemian Rhapsody|355\n", StandardCharsets.UTF_8);
        Files.writeString(queue, "", StandardCharsets.UTF_8);

        MusicStorageService storage = new MusicStorageService(
                memory.toString(), queue.toString(), q -> Optional.empty());
        command = new TrackCommand(new TrackService(storage));
    }

    @Test
    void returnsFoundTrackMessage() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "bohemian");
        BotReply reply = command.handle(msg);

        assertTrue(reply.text().contains("Найден трек"));
        assertTrue(reply.text().contains("Queen"));
        assertTrue(reply.text().contains("Bohemian Rhapsody"));
    }

    @Test
    void returnsQueueMessageWhenMissing() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "totally unknown track");
        BotReply reply = command.handle(msg);

        assertTrue(reply.text().contains("нет в базе"));
        assertTrue(reply.text().contains("очередь"));
    }

    @Test
    void blankArgsThrowInvalidArgument() {
        IncomingMessage msg = new IncomingMessage(1L, 2L, "/track", "  ");
        assertThrows(InvalidArgumentException.class, () -> command.handle(msg));
    }
}
