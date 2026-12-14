package com.flowme.telegram.command;

import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.UserService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

/** /addto <плейлист> <трек> — добавить трек из памяти в плейлист. */
public class AddToCommand extends AbstractCommand {

    private final UserService users;

    public AddToCommand(UserService users) {
        super("/addto", "В плейлист: /addto <плейлист> <трек>");
        this.users = users;
    }

    @Override
    protected void validate(IncomingMessage message) {
        if (message.args().isBlank()) {
            throw new InvalidArgumentException("Формат: /addto <плейлист> <трек>");
        }
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        String args = message.args().trim();
        String[] parts = args.split("\\s+", 2);
        if (parts.length < 2) {
            throw new InvalidArgumentException("Формат: /addto <плейлист> <трек>");
        }
        String playlistName = parts[0];
        String trackQuery = parts[1];
        return BotReply.text(users.addTrackToPlaylist(message.userId(), playlistName, trackQuery));
    }
}
