package com.flowme.telegram;

import com.flowme.telegram.menu.MainMenu;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.BotReply.Button;
import com.flowme.telegram.model.BotReply.KeyboardType;
import com.flowme.telegram.model.IncomingMessage;
import com.flowme.telegram.state.ConversationState;
import com.flowme.telegram.state.SessionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Адаптер к Telegram + простой граф состояний (FSM).
 * Состояния: IDLE → AWAITING_TRACK / AWAITING_SIMILAR / HELP.
 */
@Component
public class FlowmeMusicBot implements LongPollingSingleThreadUpdateConsumer {

    private static final Logger log = LoggerFactory.getLogger(FlowmeMusicBot.class);

    private final TelegramClient telegramClient;
    private final CommandRouter router;
    private final SessionStore sessions;

    public FlowmeMusicBot(TelegramClient telegramClient, CommandRouter router, SessionStore sessions) {
        this.telegramClient = telegramClient;
        this.router = router;
        this.sessions = sessions;
    }

    @Override
    public void consume(Update update) {
        if (update.hasCallbackQuery()) {
            handleCallback(update.getCallbackQuery());
            return;
        }
        if (!update.hasMessage() || !update.getMessage().hasText()) {
            return;
        }
        handleTextMessage(update.getMessage());
    }

    private void handleTextMessage(Message message) {
        String text = message.getText().trim();
        long chatId = message.getChatId();
        long userId = message.getFrom().getId();
        ConversationState state = sessions.get(userId);

        // 1. Кнопка «◀️ Меню» — всегда сброс в IDLE и главное меню
        if (MainMenu.isBack(text)) {
            sessions.clear(userId);
            send(chatId, MainMenu.welcome());
            return;
        }

        // 2. Кнопка главного меню → команда (или смена состояния)
        String fromMenu = MainMenu.toCommandText(text);
        if (fromMenu != null) {
            text = fromMenu;
        }

        // 3. В состоянии HELP: нажатие кнопки-команды (текст вида /track) или команда
        if (state == ConversationState.HELP) {
            if (text.startsWith("/")) {
                sessions.clear(userId); // после выбора команды выходим из HELP
                processCommand(chatId, userId, text);
                return;
            }
            // неизвестный текст в HELP — подсказка
            send(chatId, BotReply.withReplyKeyboard(
                    "Выберите команду кнопкой или нажмите «◀️ Меню».",
                    MainMenu.awaitingKeyboard()
            ));
            return;
        }

        // 4. Состояния ожидания ввода (AWAITING_TRACK / AWAITING_SIMILAR)
        if (state == ConversationState.AWAITING_TRACK) {
            if (text.startsWith("/")) {
                // пользователь решил ввести другую команду — сбрасываем состояние
                sessions.clear(userId);
                processCommand(chatId, userId, text);
                return;
            }
            // просто текст = название трека
            sessions.clear(userId);
            processCommand(chatId, userId, "/track " + text);
            return;
        }
        if (state == ConversationState.AWAITING_SIMILAR) {
            if (text.startsWith("/")) {
                sessions.clear(userId);
                processCommand(chatId, userId, text);
                return;
            }
            sessions.clear(userId);
            processCommand(chatId, userId, "/similar " + text);
            return;
        }

        // 5. Обычный режим (IDLE)
        if (!text.startsWith("/")) {
            send(chatId, BotReply.withReplyKeyboard(
                    "Введите команду (например /track Queen) или нажмите кнопку меню.\n"
                            + "Для поиска трека нажмите «🎵 Найти трек» и напишите только название.",
                    MainMenu.replyKeyboard()
            ));
            return;
        }

        processCommand(chatId, userId, text);
    }

    /**
     * Роутинг команды + установка состояния, если команда ждёт аргумент.
     */
    private void processCommand(long chatId, long userId, String text) {
        String cmd = text.split("\\s+")[0].split("@")[0].toLowerCase();
        boolean noArgs = text.trim().equals(cmd) || text.trim().matches("/\\w+@\\w+");

        // Команды, которые переводят в состояние ожидания ввода
        if (noArgs && "/track".equals(cmd)) {
            sessions.set(userId, ConversationState.AWAITING_TRACK);
            send(chatId, MainMenu.promptTrack());
            return;
        }
        if (noArgs && "/similar".equals(cmd)) {
            sessions.set(userId, ConversationState.AWAITING_SIMILAR);
            send(chatId, MainMenu.promptSimilar());
            return;
        }
        if ("/help".equals(cmd)) {
            sessions.set(userId, ConversationState.HELP);
            // HelpCommand сам вернёт клавиатуру с командами
            IncomingMessage incoming = IncomingMessage.from(chatId, userId, text);
            BotReply reply = router.route(incoming);
            send(chatId, reply);
            return;
        }
        if ("/start".equals(cmd)) {
            sessions.clear(userId);
        }

        IncomingMessage incoming = IncomingMessage.from(chatId, userId, text);
        BotReply reply = router.route(incoming);

        // Для остальных команд без аргументов — старые подсказки (без смены состояния)
        reply = enrichPromptIfNeeded(text, reply);
        send(chatId, reply);
    }

    private void handleCallback(CallbackQuery callback) {
        String data = callback.getData() == null ? "" : callback.getData();
        long chatId = callback.getMessage().getChatId();
        long userId = callback.getFrom().getId();

        try {
            telegramClient.execute(AnswerCallbackQuery.builder()
                    .callbackQueryId(callback.getId())
                    .build());
        } catch (TelegramApiException e) {
            log.warn("Не удалось ответить на callback: {}", e.getMessage());
        }

        // callback сбрасывает состояние ожидания
        sessions.clear(userId);

        String commandText = data.startsWith("/") ? data : "/" + data;
        IncomingMessage incoming = IncomingMessage.from(chatId, userId, commandText);
        BotReply reply = router.route(incoming);
        send(chatId, reply);
    }

    /** Подсказки для команд, которым нужны аргументы (без FSM). */
    private BotReply enrichPromptIfNeeded(String rawText, BotReply reply) {
        String cmd = rawText.split("\\s+")[0].split("@")[0].toLowerCase();
        boolean noArgs = rawText.trim().equals(cmd) || rawText.trim().matches("/\\w+@\\w+");

        if (noArgs && "/playlist".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Создать плейлист:\n/playlist <название>\n\nСписок: /playlists",
                    MainMenu.replyKeyboard()
            );
        }
        if (noArgs && "/fav".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Добавить в избранное:\n/fav <название>\n\nСписок: нажмите «⭐ Избранное»",
                    MainMenu.replyKeyboard()
            );
        }
        if (noArgs && "/addto".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Формат:\n/addto <плейлист> <трек>\n\nПример: /addto Rock Queen",
                    MainMenu.replyKeyboard()
            );
        }
        if (noArgs && "/showplaylist".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Показать плейлист:\n/showplaylist <название>\n\nСначала откройте список: «📂 Плейлисты»",
                    MainMenu.replyKeyboard()
            );
        }
        return reply;
    }

    private void send(long chatId, BotReply reply) {
        try {
            SendMessage.SendMessageBuilder builder = SendMessage.builder()
                    .chatId(chatId)
                    .text(reply.text() == null ? "" : reply.text());

            if (reply.hasKeyboard()) {
                if (reply.keyboardType() == KeyboardType.REPLY) {
                    builder.replyMarkup(toReplyKeyboard(reply.keyboard()));
                } else if (reply.keyboardType() == KeyboardType.INLINE) {
                    builder.replyMarkup(toInlineKeyboard(reply.keyboard()));
                }
            }

            telegramClient.execute(builder.build());
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить сообщение в чат {}", chatId, e);
        }
    }

    private static ReplyKeyboardMarkup toReplyKeyboard(List<List<Button>> rows) {
        List<KeyboardRow> keyboardRows = new ArrayList<>();
        for (List<Button> row : rows) {
            KeyboardRow kr = new KeyboardRow();
            for (Button b : row) {
                kr.add(new KeyboardButton(b.label()));
            }
            keyboardRows.add(kr);
        }
        return ReplyKeyboardMarkup.builder()
                .keyboard(keyboardRows)
                .resizeKeyboard(true)
                .isPersistent(true)
                .build();
    }

    private static InlineKeyboardMarkup toInlineKeyboard(List<List<Button>> rows) {
        List<InlineKeyboardRow> inlineRows = new ArrayList<>();
        for (List<Button> row : rows) {
            InlineKeyboardRow ir = new InlineKeyboardRow();
            for (Button b : row) {
                ir.add(InlineKeyboardButton.builder()
                        .text(b.label())
                        .callbackData(b.data())
                        .build());
            }
            inlineRows.add(ir);
        }
        return InlineKeyboardMarkup.builder().keyboard(inlineRows).build();
    }
}
