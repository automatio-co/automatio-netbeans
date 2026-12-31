package ai.automatio.netbeans;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The calls to automatio.ai. They block, so they never run on the thread that draws the IDE. */
final class AutomatioApi {
    static final String BASE_URL = "https://automatio.ai";
    static final String KEYS_URL = BASE_URL + "/integrations?tab=api-keys";
    /** The most characters a task can hold. */
    static final int LONGEST_GOAL = 25_000;

    /** A key must not travel on to another address, so redirects are not followed (the default of the client). */
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(90);
    private static final Gson GSON = new Gson();

    record Task(String jobId, String status, String result, boolean isWithheld) {}

    record Page(String url, String title, String content) {}

    record Hit(String url, String title, String description) {}

    /** A refused call, or one without an answer. The message is meant for the user. */
    static final class ApiException extends Exception {
        /** The HTTP status, or 0 when there was no answer. */
        final int status;

        ApiException(String message, int status) {
            super(message);
            this.status = status;
        }

        /** True when the same call can work a moment later. */
        boolean isPassing() {
            return status == 0 || status == 429 || status >= 500;
        }
    }

    private final String key;
    private final String baseUrl;

    AutomatioApi(String key) {
        // The property exists for the tests, which run against a stand-in on this computer.
        this(key, System.getProperty("automatio.api.url", BASE_URL));
    }

    AutomatioApi(String key, String baseUrl) {
        this.key = key;
        this.baseUrl = baseUrl;
    }

    /** Costs nothing: the call that tests a key. */
    void testKey() throws ApiException {
        call("/api/v1/me", null);
    }

    /** The same {@code requestId} again returns the task that was started the first time, never a second one. */
    Task startTask(String goal, String requestId) throws ApiException {
        return toTask(call("/api/v1/agent", Map.of("goal", goal, "idempotencyKey", requestId)));
    }

    Task getTask(String jobId) throws ApiException {
        return toTask(call("/api/v1/agent/" + URLEncoder.encode(jobId, StandardCharsets.UTF_8), null));
    }

    Page readPage(String url) throws ApiException {
        JsonObject page = tool("web_read_url", Map.of("url", url));
        String content = text(page, "content");
        if (content == null || content.isBlank()) throw new ApiException("This page has no text that can be read.", 502);
        return new Page(url, text(page, "title"), content);
    }

    List<Hit> search(String query) throws ApiException {
        List<Hit> hits = new ArrayList<>();
        JsonElement results = tool("web_search", Map.of("query", query)).get("results");
        if (results != null && results.isJsonArray()) {
            for (JsonElement result : results.getAsJsonArray()) {
                JsonObject hit = result.getAsJsonObject();
                String url = text(hit, "url");
                if (url != null) hits.add(new Hit(url, text(hit, "title"), text(hit, "description")));
            }
        }
        return hits;
    }

    private JsonObject tool(String name, Map<String, String> input) throws ApiException {
        JsonObject answer = call("/api/v1/tools/" + name, input);
        if (answer.has("_storedFull")) {
            throw new ApiException("This page is too long to be handed over whole. Start a task about it instead.", 413);
        }
        if (!(answer.get("data") instanceof JsonObject data)) {
            String said = text(answer, "error");
            throw new ApiException(said != null ? said : "Automatio returned no data.", 502);
        }
        return data;
    }

    private static Task toTask(JsonObject answer) throws ApiException {
        String jobId = text(answer, "jobId");
        String status = text(answer, "status");
        if (jobId == null || status == null) throw unreadable();
        return new Task(jobId, status, text(answer, "result"), text(answer, "resultWithheld") != null);
    }

    private JsonObject call(String path, Map<String, String> body) throws ApiException {
        HttpResponse<String> response;
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(ANSWER_TIMEOUT)
                .header("Authorization", "Bearer " + key)
                .header("Accept", "application/json")
                .header("User-Agent", "automatio-netbeans/1.0.1");
            if (body != null) {
                request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)));
            }
            response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException noAnswer) {
            throw new ApiException("Could not reach Automatio. Check your internet connection.", 0);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new ApiException("Stopped.", 499);
        } catch (IllegalArgumentException badHeader) {
            throw new ApiException("This is not an Automatio API key.", 401);
        }

        JsonObject answer;
        try {
            answer = JsonParser.parseString(response.body()) instanceof JsonObject object ? object : null;
        } catch (JsonParseException notJson) {
            answer = null;
        }
        if (response.statusCode() >= 300) throw refusal(answer, response.statusCode());
        if (answer == null) throw unreadable();
        return answer;
    }

    private static ApiException refusal(JsonObject answer, int status) {
        String said = answer == null ? null : text(answer, "error");
        if (said == null) said = "Automatio answered with status " + status + ".";
        String action = answer != null && answer.get("remedy") instanceof JsonObject remedy ? text(remedy, "action") : null;
        return new ApiException(action == null ? said : said.replaceAll("[.!]?$", ".") + " " + action, status);
    }

    private static ApiException unreadable() {
        return new ApiException("Automatio sent an answer that could not be read. Try again.", 502);
    }

    private static String text(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
