package com.flowme.telegram.command;

import com.flowme.core.service.UserService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

/**
 * Команды пользователя: коллекция треков и плейлисты.
 * Вся логика уже в UserService, здесь только разбор аргументов и привязка к имени команды.
 */
public class UserCommand implements CommandHandler {
    /** Что делает команда: (id пользователя, текст после команды) -> текст ответа. */
    @FunctionalInterface
    public interface Action {
        String run(long userId, String args);
    }

    private final String name;
    private final Action action;

    public UserCommand(String name, Action action) {
        this.name = name;
        this.action = action;
    }
    @Override
    public String name() {
        return name;
    }

    @Override
    public String description() {
        return ""; // или добавь поле description, если хочешь выводить описание в /help
    }

    @Override
    public BotReply handle(IncomingMessage message) {
        String replyText = action.run(message.userId(), message.args());
        return BotReply.text(replyText);
    }



    // =============================================================================

    public static UserCommand fav(UserService users) {
        return new UserCommand("/fav", users::addTrackToCollection);
    }

    public static UserCommand favs(UserService users) {
        return new UserCommand("/favs", (id, args) -> users.listUserTracks(id));
    }

    public static UserCommand playlist(UserService users) {
        return new UserCommand("/playlist", users::createPlaylist);
    }

    public static UserCommand playlists(UserService users) {
        return new UserCommand("/playlists", (id, args) -> users.listPlaylists(id));
    }

    public static UserCommand showPlaylist(UserService users) {
        return new UserCommand("/showplaylist", users::showPlaylist);
    }

    /**
     * /addto Rock queen bohemian        -> плейлист "Rock", трек "queen bohemian"
     * /addto "Мой рок" queen bohemian   -> название плейлиста в кавычках, если в нём есть пробелы
     */
    public static UserCommand addTo(UserService users) {
        return new UserCommand("/addto", (id, args) -> {
            String playlist;
            String track;
            int closingQuote = args.startsWith("\"") ? args.indexOf('"', 1) : -1;
            if (closingQuote > 0) {
                playlist = args.substring(1, closingQuote);
                track = args.substring(closingQuote + 1).trim();
            } else {
                String[] parts = args.split("\\s+", 2);
                playlist = parts[0];
                track = parts.length > 1 ? parts[1] : "";
            }
            return users.addTrackToPlaylist(id, playlist, track);
        });
    }
}
