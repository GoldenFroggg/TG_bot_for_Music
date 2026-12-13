package com.flowme.core.service;

import com.flowme.client.MusicBrainzTrackSource;
import com.flowme.core.domain.Track;
import com.flowme.core.port.ExternalTrackSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Единое хранилище треков: память (txt + кэш) и очередь на подгрузку.
 * Внешний API вызывается только из {@link #processQueueOnStartup()}.
 */
public class MusicStorageService {

    private final ExternalTrackSource externalSource;
    private final Path storageFile;
    private final Path queueFile;

    /** Уникальные треки: ключ artist|title в lower-case. */
    private final Map<String, Track> byUniqueKey = new ConcurrentHashMap<>();

    /** Продакшен: MusicBrainz. */
    public MusicStorageService(String memoryFilePath, String queueFilePath) {
        this(memoryFilePath, queueFilePath, new MusicBrainzTrackSource());
    }

    /** Для тестов: подмена внешнего источника. */
    public MusicStorageService(String memoryFilePath, String queueFilePath, ExternalTrackSource externalSource) {
        this.externalSource = externalSource;
        this.storageFile = Path.of(memoryFilePath);
        this.queueFile = Path.of(queueFilePath);
        ensureFiles();
        loadAndCleanMemory();
    }

    // ---------- память ----------

    /** Поиск только в локальной памяти (без API). */
    public Optional<Track> findInMemory(String query) {
        String q = normalize(query);
        if (q.isEmpty()) {
            return Optional.empty();
        }
        return byUniqueKey.values().stream()
                .filter(t -> normalize(t.artist() + " " + t.title()).contains(q))
                .findFirst();
    }

    public List<Track> getAllSavedTracks() {
        return byUniqueKey.values().stream().distinct().toList();
    }

    // ---------- очередь ----------

    /**
     * Добавляет запрос в очередь, если такого ещё нет (без учёта регистра).
     * @return true, если добавили; false, если уже был в очереди
     */
    public synchronized boolean addToQueue(String query) {
        String line = query == null ? "" : query.trim();
        if (line.isEmpty()) {
            return false;
        }
        List<String> queue = readQueueLines();
        String n = normalize(line);
        boolean exists = queue.stream().anyMatch(s -> normalize(s).equals(n));
        if (exists) {
            return false;
        }
        try {
            Files.writeString(queueFile, line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return true;
        } catch (IOException e) {
            System.err.println("Ошибка записи в очередь: " + e.getMessage());
            return false;
        }
    }

    public List<String> listQueue() {
        return readQueueLines();
    }

    /**
     * Обработка очереди при старте бота.
     * Для каждого запроса — внешний источник; найденные пишем в память без дублей;
     * необработанные оставляем в очереди.
     *
     * @return сколько треков подгружено
     */
    public synchronized int processQueueOnStartup() {
        List<String> queue = readQueueLines();
        if (queue.isEmpty()) {
            System.out.println("Очередь подгрузки пуста");
            return 0;
        }

        System.out.println("Обработка очереди: " + queue.size() + " запрос(ов)");
        List<String> stillPending = new ArrayList<>();
        int loaded = 0;

        for (String query : queue) {
            if (findInMemory(query).isPresent()) {
                System.out.println("Уже в памяти, убираем из очереди: " + query);
                continue;
            }

            Optional<Track> found = externalSource.find(query);
            if (found.isPresent()) {
                Track track = found.get();
                if (saveIfAbsent(track)) {
                    loaded++;
                    System.out.println("Подгружен: " + track.format());
                } else {
                    System.out.println("Уже был в памяти: " + track.format());
                }
            } else {
                stillPending.add(query);
                System.out.println("Не найден во внешнем источнике, остаётся в очереди: " + query);
            }
        }

        writeQueue(stillPending);
        System.out.println("Очередь обработана: подгружено " + loaded + ", осталось " + stillPending.size());
        return loaded;
    }

    // ---------- internal ----------

    private void ensureFiles() {
        try {
            if (storageFile.getParent() != null) {
                Files.createDirectories(storageFile.getParent());
            }
            if (!Files.exists(storageFile)) {
                Files.writeString(storageFile, "", StandardCharsets.UTF_8);
            }
            if (!Files.exists(queueFile)) {
                Files.writeString(queueFile, "", StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось создать файлы хранилища: " + e.getMessage(), e);
        }
    }

    private void loadAndCleanMemory() {
        if (!Files.exists(storageFile)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(storageFile, StandardCharsets.UTF_8);
            Map<String, Track> unique = new LinkedHashMap<>();

            for (String line : lines) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                parseMemoryLine(line).ifPresent(track -> unique.putIfAbsent(uniqueKey(track), track));
            }

            byUniqueKey.clear();
            byUniqueKey.putAll(unique);

            List<String> clean = unique.values().stream()
                    .map(Track::toFileLine)
                    .toList();
            Files.write(storageFile, clean, StandardCharsets.UTF_8);
            if (lines.size() != clean.size()) {
                System.out.println("Память: убрано дубликатов: " + (lines.size() - clean.size()));
            }
        } catch (Exception e) {
            System.err.println("Ошибка чтения/очистки памяти: " + e.getMessage());
        }
    }

    private boolean saveIfAbsent(Track track) {
        String key = uniqueKey(track);
        if (byUniqueKey.containsKey(key)) {
            return false;
        }
        byUniqueKey.put(key, track);
        try {
            Files.writeString(storageFile, track.toFileLine() + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return true;
        } catch (IOException e) {
            System.err.println("Ошибка записи в память: " + e.getMessage());
            byUniqueKey.remove(key);
            return false;
        }
    }

    private List<String> readQueueLines() {
        try {
            if (!Files.exists(queueFile)) {
                return List.of();
            }
            return Files.readAllLines(queueFile, StandardCharsets.UTF_8).stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                    .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("Ошибка чтения очереди: " + e.getMessage());
            return List.of();
        }
    }

    private void writeQueue(List<String> lines) {
        try {
            String content = lines.isEmpty()
                    ? ""
                    : String.join(System.lineSeparator(), lines) + System.lineSeparator();
            Files.writeString(queueFile, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Ошибка записи очереди: " + e.getMessage());
        }
    }

    private static Optional<Track> parseMemoryLine(String line) {
        String[] parts = line.split("\\|", 3);
        if (parts.length < 2) {
            return Optional.empty();
        }
        String artist = parts[0].trim();
        String title = parts[1].trim();
        long seconds = 0;
        if (parts.length == 3) {
            try {
                seconds = Long.parseLong(parts[2].trim());
            } catch (NumberFormatException ignored) {
                // leave 0
            }
        }
        if (artist.isEmpty() || title.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Track(artist, title, Duration.ofSeconds(Math.max(0, seconds))));
    }

    private static String uniqueKey(Track track) {
        return normalize(track.artist() + "|" + track.title());
    }

    private static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).trim();
    }
}
