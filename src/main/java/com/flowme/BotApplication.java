package com.flowme;

import com.flowme.core.service.MusicStorageService;
import com.flowme.core.service.TrackService;
import com.flowme.telegram.CommandRouter;
import com.flowme.telegram.FlowmeMusicBot;
import com.flowme.telegram.command.*;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.generics.TelegramClient;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class BotApplication {

    public static void main(String[] args) {
        String botToken = loadToken(args);
        if (botToken == null || botToken.isBlank()) {
            System.err.println("Токен не найден: задайте BOT_TOKEN, аргумент запуска "
                    + "или bot.token в application.yml");
            return;
        }

        Path dataDir = Path.of("data");
        MusicStorageService storage = new MusicStorageService(
                dataDir.resolve("tracks_memory.txt").toString(),
                dataDir.resolve("tracks_queue.txt").toString()
        );

        // Внешний API — только здесь, только по очереди
        int loaded = storage.processQueueOnStartup();
        if (loaded > 0) {
            System.out.println("Из очереди подгружено треков: " + loaded);
        }

        TrackService trackService = new TrackService(storage);

        try (TelegramBotsLongPollingApplication botsApplication =
                     new TelegramBotsLongPollingApplication()) {

            TelegramClient telegramClient = new OkHttpTelegramClient(botToken);

            List<CommandHandler> handlers = new ArrayList<>();
            handlers.add(new StartCommand());
            handlers.add(new AboutCommand());
            handlers.add(new AuthorCommand());
            handlers.add(new TrackCommand(trackService));
            handlers.add(new SimilarCommand(trackService));
            handlers.add(new CommandReport(telegramClient));
            handlers.add(new HelpCommand(handlers));

            CommandRouter router = new CommandRouter(handlers);
            botsApplication.registerBot(botToken, new FlowmeMusicBot(telegramClient, router));

            System.out.println("Бот успешно запущен и готов к работе!");
            System.out.println("Память: " + dataDir.resolve("tracks_memory.txt").toAbsolutePath());
            System.out.println("Очередь: " + dataDir.resolve("tracks_queue.txt").toAbsolutePath());

            Thread.currentThread().join();
        } catch (Exception e) {
            System.err.println("Ошибка при запуске бота: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static String loadToken(String[] args) {
        String token = System.getenv("BOT_TOKEN");
        if ((token == null || token.isBlank()) && args.length > 0) {
            token = args[0];
        }
        if (token == null || token.isBlank()) {
            token = readTokenFromResources();
        }
        return token == null ? null : token.trim();
    }

    private static String readTokenFromResources() {
        try (InputStream in = BotApplication.class.getClassLoader()
                .getResourceAsStream("application.yml")) {
            if (in == null) {
                return null;
            }
            Map<String, Object> root = new Yaml().load(in);
            if (root != null && root.get("bot") instanceof Map<?, ?> bot) {
                Object token = bot.get("token");
                return token == null ? null : token.toString();
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }
}
