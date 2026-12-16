package com.flowme.telegram.command;

import com.flowme.core.service.UserService;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Команды пользователя: коллекция треков и плейлисты.
 * Вся логика уже в UserService, здесь только разбор аргументов и привязка к имени команды.
 */
public class UserCommand implements CommandHandler {

    @FunctionalInterface
    public interface Action {
        String run(long userId, String args);
    }

    private final String name;
    private final String description;
    private final Action action;

    public UserCommand(String name, String description, Action action) {
        this.name = name;
        this.description = description == null ? "" : description;
        this.action = action;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public BotReply handle(IncomingMessage message) {
        String replyText = action.run(message.userId(), message.args());
        return BotReply.text(replyText);
    }

    public static UserCommand fav(UserService users) {
        return new UserCommand(
                "/fav",
                "Добавить трек в избранное: /fav <название>",
                users::addTrackToCollection
        );
    }

    public static UserCommand favs(UserService users) {
        return new UserCommand(
                "/favs",
                "Показать вашу коллекцию избранных треков",
                (id, args) -> users.listUserTracks(id)
        );
    }

    public static UserCommand playlist(UserService users) {
        return new UserCommand(
                "/playlist",
                "Создать плейлист: /playlist <название>",
                users::createPlaylist
        );
    }

    public static CommandHandler playlists(UserService users) {
        return new CommandHandler() {
            @Override
            public String name() {
                return "/playlists";
            }

            @Override
            public String description() {
                return "Список ваших плейлистов (с кнопками)";
            }

            @Override
            public BotReply handle(IncomingMessage message) {
                var playlists = users.getOrCreate(message.userId()).playlists();
                if (playlists.isEmpty()) {
                    return BotReply.text(
                            "У вас пока нет плейлистов. Создайте: /playlist <название>");
                }
                StringBuilder sb = new StringBuilder("Ваши плейлисты — нажмите, чтобы открыть:\n");
                List<List<BotReply.Button>> rows = new ArrayList<>();
                for (var p : playlists) {
                    sb.append("• ").append(p.name()).append(" (").append(p.size()).append(")\n");
                    String data = "/showplaylist " + p.name();
                    if (data.length() > 64) {
                        data = data.substring(0, 64);
                    }
                    rows.add(List.of(BotReply.Button.of("📂 " + p.name(), data)));
                }
                return BotReply.withInlineKeyboard(sb.toString().trim(), rows);
            }
        };
    }

    public static UserCommand showPlaylist(UserService users) {
        return new UserCommand(
                "/showplaylist",
                "Показать плейлист: /showplaylist <название>",
                users::showPlaylist
        );
    }

    /**
     * /addto Rock queen bohemian        → плейлист "Rock", трек "queen bohemian"
     * /addto "Мой рок" queen bohemian   → название плейлиста в кавычках
     */
    public static UserCommand addTo(UserService users) {
        return new UserCommand(
                "/addto",
                "Добавить трек в плейлист: /addto <плейлист> <трек>",
                (id, args) -> {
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
                }
        );
    }
}
