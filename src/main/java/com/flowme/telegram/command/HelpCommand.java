package com.flowme.telegram.command;

import com.flowme.telegram.menu.MainMenu;
import com.flowme.telegram.model.BotReply;
import com.flowme.telegram.model.IncomingMessage;

import java.util.List;
import java.util.stream.Collectors;

public class HelpCommand extends AbstractCommand {

    private final List<CommandHandler> handlers;

    public HelpCommand(List<CommandHandler> handlers) {
        super("/help", "Список команд");
        this.handlers = handlers;
    }

    @Override
    protected BotReply execute(IncomingMessage message) {
        String args = message.args().trim().toLowerCase().replace("/", "");
        if (!args.isEmpty()) {
            for (CommandHandler handler : handlers) {
                if (handler.name().equals("/" + args)) {
                    String desc = handler.description();
                    if (desc == null || desc.isBlank()) {
                        desc = "описание не задано";
                    }
                    return BotReply.text(handler.name() + " — " + desc);
                }
            }
            return BotReply.text("Такой команды нет");
        }

        String text = handlers.stream()
                .map(h -> {
                    String desc = h.description();
                    if (desc == null || desc.isBlank()) {
                        desc = "описание не задано";
                    }
                    return h.name() + " — " + desc;
                })
                .sorted()
                .collect(Collectors.joining("\n"));

        List<String> commandNames = handlers.stream()
                .map(CommandHandler::name)
                .sorted()
                .collect(Collectors.toList());

        return MainMenu.helpWithCommands("Доступные команды:\n" + text, commandNames);
    }
}
