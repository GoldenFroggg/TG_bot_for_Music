package com.flowme.telegram.state;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Хранилище состояний диалога по userId.
 * In-memory; при перезапуске бота состояния сбрасываются.
 */
public class SessionStore {

    private final Map<Long, ConversationState> states = new ConcurrentHashMap<>();

    public ConversationState get(long userId) {
        return states.getOrDefault(userId, ConversationState.IDLE);
    }

    public void set(long userId, ConversationState state) {
        if (state == null || state == ConversationState.IDLE) {
            states.remove(userId);
        } else {
            states.put(userId, state);
        }
    }

    public void clear(long userId) {
        states.remove(userId);
    }

    public boolean isAwaitingInput(long userId) {
        ConversationState s = get(userId);
        return s == ConversationState.AWAITING_TRACK || s == ConversationState.AWAITING_SIMILAR;
    }
}
