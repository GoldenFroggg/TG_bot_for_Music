package com.flowme.telegram.command;

import com.flowme.core.exception.InvalidArgumentException;
import com.flowme.core.service.UserService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

/**
 * /playlist — список плейлистов
 * /playlist &lt;название&gt; — создать плейлист
 * /playlist show &lt;название&gt; — показать содержимое
 */
public class PlaylistCommand extends AbstractCommand {

    private final UserService users;

    public PlaylistCommand(UserService users) {
        super("/playlist", "Плейлист: /playlist <название> | /playlist show <название>");
        this.users = users;
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        String args = message.args().trim();
        if (args.isEmpty()) {
            return BotReply.text(users.listPlaylists(message.userId()));
        }

        if (args.toLowerCase().startsWith("show ")) {
            String name = args.substring(5).trim();
            if (name.isEmpty()) {
                throw new InvalidArgumentException("Укажите название: /playlist show <название>");
            }
            return BotReply.text(users.showPlaylist(message.userId(), name));
        }

        return BotReply.text(users.createPlaylist(message.userId(), args));
    }
}
