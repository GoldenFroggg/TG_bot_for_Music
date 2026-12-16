package com.flowme.telegram.menu;

import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.BotReply.Button;

import java.util.List;

/** Тексты кнопок главного меню и готовые клавиатуры. */
public final class MainMenu {

    public static final String BTN_TRACK = "🎵 Найти трек";
    public static final String BTN_SIMILAR = "🎧 Похожие";
    public static final String BTN_FAVS = "⭐ Избранное";
    public static final String BTN_PLAYLISTS = "📂 Плейлисты";
    public static final String BTN_HELP = "ℹ️ Справка";
    public static final String BTN_ABOUT = "📖 О боте";
    public static final String BTN_BACK = "◀️ Меню";

    private MainMenu() {
    }

    public static BotReply welcome() {
        return BotReply.withReplyKeyboard(
                "Привет! Я музыкальный помощник.\n"
                        + "Выберите действие на клавиатуре или введите команду.",
                replyKeyboard()
        );
    }

    public static BotReply helpText(String commandsList) {
        return BotReply.withReplyKeyboard(
                commandsList + "\n\nИли пользуйтесь кнопками внизу экрана.",
                replyKeyboard()
        );
    }

    public static List<List<Button>> replyKeyboard() {
        return List.of(
                List.of(Button.text(BTN_TRACK), Button.text(BTN_SIMILAR)),
                List.of(Button.text(BTN_FAVS), Button.text(BTN_PLAYLISTS)),
                List.of(Button.text(BTN_HELP), Button.text(BTN_ABOUT))
        );
    }

    /**
     * Превращает нажатие кнопки меню в текст команды для роутера.
     * @return null, если это не кнопка меню
     */
    public static String toCommandText(String buttonLabel) {
        if (buttonLabel == null) {
            return null;
        }
        return switch (buttonLabel.trim()) {
            case BTN_TRACK -> "/track";
            case BTN_SIMILAR -> "/similar";
            case BTN_FAVS -> "/favs";
            case BTN_PLAYLISTS -> "/playlists";
            case BTN_HELP -> "/help";
            case BTN_ABOUT -> "/about";
            case BTN_BACK -> "/start";
            default -> null;
        };
    }
}
