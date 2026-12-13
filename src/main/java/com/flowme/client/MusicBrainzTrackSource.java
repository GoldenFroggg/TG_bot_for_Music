package com.flowme.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowme.core.domain.Track;
import com.flowme.core.port.ExternalTrackSource;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Запросы к MusicBrainz. Соблюдает лимит ~1 req/s паузой после каждого вызова.
 */
public class MusicBrainzTrackSource implements ExternalTrackSource {

    private static final String USER_AGENT = "TGMusicBot/1.0 ( timur.dev@example.com )";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Optional<Track> find(String trackTitle) {
        Optional<Track> result = search(trackTitle);
        sleepQuietly(1100);
        return result;
    }

    private Optional<Track> search(String trackTitle) {
        String baseUrl = "https://musicbrainz.org/ws/2/recording/";
        String luceneQuery = "recording:\"" + trackTitle.replace("\"", "") + "\"";
        String encodedQuery = URLEncoder.encode(luceneQuery, StandardCharsets.UTF_8);
        String params = "?fmt=json&limit=5&query=" + encodedQuery;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + params))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() == 200) {
                    JsonNode root = objectMapper.readTree(response.body());
                    JsonNode recordings = root.path("recordings");
                    if (!recordings.isArray() || recordings.isEmpty()) {
                        return Optional.empty();
                    }

                    JsonNode bestItem = recordings.get(0);
                    String title = bestItem.path("title").asText(trackTitle);
                    String artist = "Unknown Artist";
                    JsonNode artistCredit = bestItem.path("artist-credit");
                    if (artistCredit.isArray() && !artistCredit.isEmpty()) {
                        artist = artistCredit.get(0).path("name").asText("Unknown Artist");
                    }

                    long lengthMs = bestItem.path("length").asLong(0);
                    if (lengthMs == 0) {
                        for (JsonNode rec : recordings) {
                            String recArtist = rec.path("artist-credit").path(0).path("name").asText("");
                            long recLen = rec.path("length").asLong(0);
                            if (recArtist.equalsIgnoreCase(artist) && recLen > 0) {
                                lengthMs = recLen;
                                break;
                            }
                        }
                    }

                    long durationSeconds = Math.round(lengthMs / 1000.0);
                    artist = artist.replace("|", "-");
                    title = title.replace("|", "-");
                    return Optional.of(new Track(artist, title, Duration.ofSeconds(durationSeconds)));
                }
                if (response.statusCode() == 503) {
                    sleepQuietly(2500);
                } else {
                    return Optional.empty();
                }
            } catch (Exception e) {
                sleepQuietly(2000);
            }
        }
        return Optional.empty();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
