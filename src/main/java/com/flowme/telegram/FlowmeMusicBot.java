package com.flowme.telegram;

import com.flowme.telegram.menu.MainMenu;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.BotReply.Button;
import com.flowme.telegram.model.BotReply.KeyboardType;
import com.flowme.telegram.model.IncomingMessage;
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

/** Адаптер к Telegram: единственное место, где используются типы библиотеки. */
@Component
public class FlowmeMusicBot implements LongPollingSingleThreadUpdateConsumer {

    private static final Logger log = LoggerFactory.getLogger(FlowmeMusicBot.class);

    private final TelegramClient telegramClient;
    private final CommandRouter router;

    public FlowmeMusicBot(TelegramClient telegramClient, CommandRouter router) {
        this.telegramClient = telegramClient;
        this.router = router;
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

        // Кнопка нижнего меню → команда
        String fromMenu = MainMenu.toCommandText(text);
        if (fromMenu != null) {
            text = fromMenu;
        }

        // Команды и кнопки меню (уже превращённые в /...)
        if (!text.startsWith("/")) {
            // Подсказка, если просто написали текст без /
            send(chatId, BotReply.withReplyKeyboard(
                    "Введите команду (например /track Queen) или нажмите кнопку меню.",
                    MainMenu.replyKeyboard()
            ));
            return;
        }

        IncomingMessage incoming = IncomingMessage.from(chatId, userId, text);
        BotReply reply = router.route(incoming);

        // Для команд, которым нужны аргументы — короткая подсказка + меню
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

        // callback_data вида "/playlists" или "/showplaylist Rock"
        String commandText = data.startsWith("/") ? data : "/" + data;
        IncomingMessage incoming = IncomingMessage.from(chatId, userId, commandText);
        BotReply reply = router.route(incoming);
        send(chatId, reply);
    }

    /** Если команда без аргументов ждёт ввод — добавляем подсказку. */
    private BotReply enrichPromptIfNeeded(String rawText, BotReply reply) {
        String cmd = rawText.split("\\s+")[0].split("@")[0].toLowerCase();
        boolean noArgs = rawText.trim().equals(cmd) || rawText.trim().matches("/\\w+@\\w+");

        if (noArgs && "/track".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Введите название трека:\n/track <название>\n\nПример: /track Bohemian Rhapsody",
                    MainMenu.replyKeyboard()
            );
        }
        if (noArgs && "/similar".equals(cmd)) {
            return BotReply.withReplyKeyboard(
                    "Введите трек для поиска похожих:\n/similar <название>",
                    MainMenu.replyKeyboard()
            );
        }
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
