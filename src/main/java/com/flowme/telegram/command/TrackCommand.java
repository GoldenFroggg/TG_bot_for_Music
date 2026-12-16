package com.flowme.telegram.command;

import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.TrackLookupResult;
import com.flowme.core.service.TrackService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;
import org.springframework.stereotype.Component;

@Component
public class TrackCommand extends AbstractCommand {

    private final TrackService tracks;

    public TrackCommand(TrackService tracks) {
        super("/track", "Информация о треке: /track <название>");
        this.tracks = tracks;
    }

    @Override
    protected void validate(IncomingMessage message) {
        if (message.args().isBlank()) {
            throw new InvalidArgumentException("Укажите название трека: /track <название>");
        }
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        TrackLookupResult result = tracks.lookup(message.args());
        if (result.isFound()) {
            return BotReply.withReplyKeyboard(
                    "Найден трек:\n" + result.track().format(),
                    com.flowme.telegram.menu.MainMenu.replyKeyboard()
            );
        }
        return BotReply.withReplyKeyboard(
                result.queueMessage(),
                com.flowme.telegram.menu.MainMenu.replyKeyboard()
        );
    }
}
