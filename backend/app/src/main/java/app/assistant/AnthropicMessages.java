package app.assistant;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one place that talks to the Anthropic Messages API ({@code POST /v1/messages}): URL, key and version headers,
 * status check. The assistant (ADR-0013) and the screen planner (ADR-0042) build their own request bodies and read
 * their own content blocks; neither knows HTTP. The key comes from the environment and is never logged.
 *
 * <p>Pattern: Gateway, with a {@link Transport} seam so tests use a fake and never call the real API.
 */
public final class AnthropicMessages {

    /** The HTTP seam. */
    public interface Transport {
        Response post(URI uri, Map<String, String> headers, String body) throws IOException, InterruptedException;

        record Response(int status, String body) {}

        static Transport jdk(Duration timeout) {
            HttpClient client = HttpClient.newBuilder().connectTimeout(timeout).build();
            return (uri, headers, body) -> {
                HttpRequest.Builder rb = HttpRequest.newBuilder(uri).timeout(timeout)
                        .POST(HttpRequest.BodyPublishers.ofString(body));
                headers.forEach(rb::header);
                HttpResponse<String> r = client.send(rb.build(), HttpResponse.BodyHandlers.ofString());
                return new Response(r.statusCode(), r.body());
            };
        }
    }

    /** A non-2xx answer; {@code error} is the API's error message (never the key). */
    public static final class ApiError extends IllegalStateException {
        public final int status;

        ApiError(int status, String error) {
            super("Anthropic API answered " + status + (error == null || error.isBlank() ? "" : ": " + error));
            this.status = status;
        }
    }

    private final Transport transport;
    private final URI uri;
    private final String apiKey;
    private final JsonMapper json;

    public AnthropicMessages(Transport transport, String baseUrl, String apiKey, JsonMapper json) {
        this.transport = transport;
        this.uri = URI.create(baseUrl.replaceAll("/+$", "") + "/v1/messages");
        this.apiKey = apiKey;
        this.json = json;
    }

    /** Sends one Messages request and returns the response JSON. Throws on network errors and non-2xx answers. */
    public JsonNode create(Map<String, Object> body) {
        Transport.Response r;
        try {
            r = transport.post(uri, Map.of(
                    "x-api-key", apiKey,
                    "anthropic-version", "2023-06-01",
                    "content-type", "application/json"), json.writeValueAsString(body));
        } catch (IOException e) {
            throw new IllegalStateException("Anthropic API unreachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
        if (r.status() / 100 != 2) {
            String error = null;
            try {
                error = json.readTree(r.body()).path("error").path("message").asString(null);
            } catch (RuntimeException ignored) {
                // not JSON: the status is enough
            }
            throw new ApiError(r.status(), error);
        }
        return json.readTree(r.body());
    }
}
