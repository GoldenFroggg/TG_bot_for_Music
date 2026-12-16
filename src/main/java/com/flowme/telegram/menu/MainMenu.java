package com.flowme.telegram.menu;

import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.BotReply.Button;

import java.util.ArrayList;
import java.util.List;

/** Тексты кнопок главного меню, справки и клавиатур состояний. */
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

    /** Справка с клавиатурой команд (кнопки = имена команд из /help). */
    public static BotReply helpWithCommands(String commandsList, List<String> commandNames) {
        return BotReply.withReplyKeyboard(
                commandsList + "\n\nНажмите кнопку команды или «◀️ Меню».",
                helpCommandsKeyboard(commandNames)
        );
    }

    public static BotReply promptTrack() {
        return BotReply.withReplyKeyboard(
                "Введите название трека (просто текст, без /track).\n"
                        + "Пример: Bohemian Rhapsody\n\n"
                        + "Или нажмите «◀️ Меню», чтобы вернуться.",
                awaitingKeyboard()
        );
    }

    public static BotReply promptSimilar() {
        return BotReply.withReplyKeyboard(
                "Введите название трека для поиска похожих (просто текст).\n"
                        + "Пример: Bohemian Rhapsody\n\n"
                        + "Или нажмите «◀️ Меню».",
                awaitingKeyboard()
        );
    }

    public static List<List<Button>> replyKeyboard() {
        return List.of(
                List.of(Button.text(BTN_TRACK), Button.text(BTN_SIMILAR)),
                List.of(Button.text(BTN_FAVS), Button.text(BTN_PLAYLISTS)),
                List.of(Button.text(BTN_HELP), Button.text(BTN_ABOUT))
        );
    }

    /** Клавиатура в состоянии ожидания ввода: только «Назад». */
    public static List<List<Button>> awaitingKeyboard() {
        return List.of(List.of(Button.text(BTN_BACK)));
    }

    /**
     * Клавиатура справки: кнопки с именами команд + «◀️ Меню».
     * Нажатие кнопки отправляет текст команды (например /track).
     */
    public static List<List<Button>> helpCommandsKeyboard(List<String> commandNames) {
        List<List<Button>> rows = new ArrayList<>();
        List<Button> current = new ArrayList<>();
        for (String name : commandNames) {
            if (name == null || name.isBlank()) {
                continue;
            }
            current.add(Button.text(name));
            if (current.size() == 2) {
                rows.add(List.copyOf(current));
                current.clear();
            }
        }
        if (!current.isEmpty()) {
            rows.add(List.copyOf(current));
        }
        rows.add(List.of(Button.text(BTN_BACK)));
        return rows;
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

    /** Является ли текст кнопкой «назад» / возврат в меню. */
    public static boolean isBack(String text) {
        return text != null && BTN_BACK.equals(text.trim());
    }
}
