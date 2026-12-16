package com.flowme;

import com.flowme.client.StubTrackInfoClient;
import com.flowme.core.port.LoadQueueStore;
import com.flowme.core.port.TrackInfoClient;
import com.flowme.core.port.TrackStore;
import com.flowme.core.port.UserStore;
import com.flowme.core.service.MusicStorageService;
import com.flowme.core.service.TrackService;
import com.flowme.core.service.UserService;
import com.flowme.core.storage.*;
import com.flowme.telegram.CommandRouter;
import com.flowme.telegram.FlowmeMusicBot;
import com.flowme.telegram.command.*;
import com.flowme.telegram.state.SessionStore;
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
        Database database = new Database("jdbc:h2:file:./data/flowme;AUTO_SERVER=TRUE", "sa", "");
        database.initSchema();
        TrackStore trackStore = new JdbcTrackStore(database);
        LoadQueueStore queueStore = new JdbcLoadQueueStore(database);
        UserStore userStore = new JdbcUserStore(database);
        MusicStorageService storageService = new MusicStorageService(trackStore, queueStore);

// 2. Фоновая подгрузка очереди при старте (очередь теперь читается из БД, а не из файла)
        CompletableFuture.runAsync(() -> {
            try {
                storageService.processQueueOnStartup();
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
            TrackService trackService = new TrackService(storageService);
            UserService userService = new UserService(storageService, userStore);
            List<CommandHandler> handlers = new ArrayList<>();

            // 1. Простые команды
            handlers.add(new StartCommand());
            handlers.add(new AboutCommand());
            handlers.add(new AuthorCommand());
            // Команды пользователя: коллекция и плейлисты
            handlers.add(UserCommand.fav(userService));
            handlers.add(UserCommand.favs(userService));
            handlers.add(UserCommand.playlist(userService));
            handlers.add(UserCommand.playlists(userService));
            handlers.add(UserCommand.showPlaylist(userService));
            handlers.add(UserCommand.addTo(userService));

            // 2. Музыкальные команды (память + очередь)
            handlers.add(new TrackCommand(trackService));
            handlers.add(new SimilarCommand(trackService));

            // 3. /report: ей нужен telegramClient
            handlers.add(new CommandReport(telegramClient));

            // 4. HelpCommand всегда последней: ей нужен весь список
            handlers.add(new HelpCommand(handlers));

            // 5. Роутер + хранилище состояний диалога
            CommandRouter router = new CommandRouter(handlers);
            SessionStore sessions = new SessionStore();

            botsApplication.registerBot(botToken, new FlowmeMusicBot(telegramClient, router, sessions));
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
