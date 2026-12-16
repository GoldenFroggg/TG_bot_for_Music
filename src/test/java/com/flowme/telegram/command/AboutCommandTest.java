package com.flowme.telegram.command;

import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AboutCommandTest {

    /** /about возвращает непустой текстовый ответ. */
    @Test
    public void testAboutCommandReturnsNonEmptyText() {
        AboutCommand command = new AboutCommand();
        IncomingMessage fakeMessage = new IncomingMessage(123L, 456L, "/about", "");
        BotReply reply = command.handle(fakeMessage);

        assertNotNull(reply);
        assertNotNull(reply.text());
        assertFalse(reply.text().isBlank());
    }
}
