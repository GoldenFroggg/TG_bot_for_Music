package com.flowme.telegram.model;

import java.util.List;

/**
 * Ответ бота. Клавиатура описывается без типов Telegram — их собирает FlowmeMusicBot.
 */
public record BotReply(
        String text,
        KeyboardType keyboardType,
        List<List<Button>> keyboard
) {

    public enum KeyboardType {
        NONE,
        /** Кнопки под полем ввода (постоянное меню). */
        REPLY,
        /** Кнопки под сообщением (нажатие = callback). */
        INLINE
    }

    /** label — текст на кнопке; data — callback_data (для INLINE) или текст сообщения (для REPLY). */
    public record Button(String label, String data) {
        public static Button of(String label, String data) {
            return new Button(label, data);
        }

        /** Кнопка, которая отправляет тот же текст, что написан на ней. */
        public static Button text(String label) {
            return new Button(label, label);
        }
    }

    public static BotReply text(String text) {
        return new BotReply(text, KeyboardType.NONE, List.of());
    }

    public static BotReply withReplyKeyboard(String text, List<List<Button>> keyboard) {
        return new BotReply(text, KeyboardType.REPLY, keyboard);
    }

    public static BotReply withInlineKeyboard(String text, List<List<Button>> keyboard) {
        return new BotReply(text, KeyboardType.INLINE, keyboard);
    }

    public boolean hasKeyboard() {
        return keyboardType != KeyboardType.NONE && keyboard != null && !keyboard.isEmpty();
    }
}
