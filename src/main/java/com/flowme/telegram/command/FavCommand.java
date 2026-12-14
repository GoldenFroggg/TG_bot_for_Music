package com.flowme.telegram.command;

import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.UserService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

/** /fav <трек> — в личную коллекцию; /fav — список коллекции. */
public class FavCommand extends AbstractCommand {

    private final UserService users;

    public FavCommand(UserService users) {
        super("/fav", "Коллекция: /fav <трек> или /fav — список");
        this.users = users;
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        String args = message.args().trim();
        if (args.isEmpty()) {
            return BotReply.text(users.listUserTracks(message.userId()));
        }
        return BotReply.text(users.addTrackToCollection(message.userId(), args));
    }
}
