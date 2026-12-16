package com.flowme.telegram.command;

import com.flowme.telegram.menu.MainMenu;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;
import org.springframework.stereotype.Component;

@Component
public class StartCommand extends AbstractCommand {

    public StartCommand() {
        super("/start", "Начать работу и показать меню");
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        return MainMenu.welcome();
    }
}
