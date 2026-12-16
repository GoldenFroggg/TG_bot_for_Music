package com.flowme.telegram.state;

/**
 * Состояния диалога пользователя (простой граф состояний / FSM).
 * IDLE — обычный режим, команды и главное меню.
 * AWAITING_* — ждём текст без команды (название трека и т.п.).
 * HELP — показано меню команд из /help.
 */
public enum ConversationState {
    IDLE,
    AWAITING_TRACK,
    AWAITING_SIMILAR,
    HELP
}
