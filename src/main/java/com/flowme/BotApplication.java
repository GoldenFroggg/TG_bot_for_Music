package com.flowme;

import com.flowme.client.StubTrackInfoClient;
import com.flowme.core.port.TrackInfoClient;
import com.flowme.core.service.MusicStorageService;
import com.flowme.core.service.TrackService;
import com.flowme.core.storage.FileTrackMemory;
import com.flowme.telegram.CommandRouter;
import com.flowme.telegram.FlowmeMusicBot;
import com.flowme.telegram.command.*;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.generics.TelegramClient;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class BotApplication {

    public static void main(String[] args) {
        // 1. Инициализируем сервис памяти (подгрузит уже сохраненные треки из memory.txt)
        MusicStorageService storageService = new MusicStorageService("data/tracks_memory.txt", "data/tracks_queue.txt");

        // 2. Запускаем фоновую закачку из файла очереди при старте
        CompletableFuture.runAsync(() -> {
            try {
                Path queuePath = Path.of("data/tracks_queue.txt");
                if (Files.exists(queuePath)) {
                    String rawQueue = Files.readString(queuePath);
                    storageService.processQueue(rawQueue);
                }
            } catch (Exception e) {
                System.err.println("Ошибка при фоновой загрузке очереди: " + e.getMessage());
            }
        });
        String botToken = loadToken(args);
        if (botToken == null || botToken.isBlank()) {
            System.err.println("Токен не найден: задайте BOT_TOKEN, аргумент запуска "
                    + "или bot.token в application.yml");
            return;
        }

        try (TelegramBotsLongPollingApplication botsApplication =
                     new TelegramBotsLongPollingApplication()) {

            TelegramClient telegramClient = new OkHttpTelegramClient(botToken);


            // --- слой данных: txt-память + stub API ---
            Path dataDir = Path.of("data");
            FileTrackMemory memory = new FileTrackMemory(dataDir);
            TrackInfoClient trackClient = new StubTrackInfoClient(storageService);
            TrackService trackService = new TrackService(trackClient, memory);
            List<CommandHandler> handlers = new ArrayList<>();

            // 1. Простые команды
            handlers.add(new StartCommand());
            handlers.add(new AboutCommand());
            handlers.add(new AuthorCommand());

            // 2. Музыкальные команды (память + очередь)
            handlers.add(new TrackCommand(trackService));
            handlers.add(new SimilarCommand(trackService));

            // 3. /report: ей нужен telegramClient
            handlers.add(new CommandReport(telegramClient));

            // 4. HelpCommand всегда последней: ей нужен весь список
            handlers.add(new HelpCommand(handlers));

            // 5. Роутер
            CommandRouter router = new CommandRouter(handlers);

            botsApplication.registerBot(botToken, new FlowmeMusicBot(telegramClient, router));
            System.out.println("Бот успешно запущен и готов к работе!");
            System.out.println("Память треков: " + dataDir.resolve("tracks_memory.txt").toAbsolutePath());
            System.out.println("Очередь подгрузки: " + dataDir.resolve("tracks_queue.txt").toAbsolutePath());

            Thread.currentThread().join();
        } catch (Exception e) {
            System.err.println("Ошибка при запуске бота: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /** Порядок поиска: переменная окружения, аргумент запуска, application.yml. */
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
