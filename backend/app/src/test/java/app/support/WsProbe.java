package app.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A test client of the market-data WebSocket that waits for the message it expects instead of reading for a fixed
 * window: {@link #await} returns as soon as a matching message arrives and fails only after a bounded timeout, with
 * every message it saw in the failure text (so a red CI run says whether the message was late, lost or different).
 */
public final class WsProbe implements AutoCloseable {

    private final JsonMapper json;
    private final WebSocket socket;
    private final BlockingQueue<String> feed;
    private final List<String> seen = new ArrayList<>();

    private WsProbe(JsonMapper json, WebSocket socket, BlockingQueue<String> feed) {
        this.json = json;
        this.socket = socket;
        this.feed = feed;
    }

    /** Connects to {@code ws://localhost:<port>/ws?token=<token>}. */
    public static WsProbe connect(HttpClient http, int port, String token, JsonMapper json) throws Exception {
        BlockingQueue<String> feed = new LinkedBlockingQueue<>();
        WebSocket ws = http.newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws?token=" + token), new WebSocket.Listener() {
                    final StringBuilder buf = new StringBuilder();

                    @Override
                    public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
                        buf.append(data);
                        if (last) {
                            feed.add(buf.toString());
                            buf.setLength(0);
                        }
                        w.request(1);
                        return null;
                    }
                }).get(10, TimeUnit.SECONDS);
        return new WsProbe(json, ws, feed);
    }

    /**
     * Subscribes to each channel and waits until the server has answered every one (a snapshot or an error), so the
     * channels are registered before the caller trades. Returns the answers in the order of {@code channels}.
     */
    public List<JsonNode> subscribe(Duration timeout, String... channels) throws Exception {
        int from = mark();
        for (String ch : channels) {
            socket.sendText("{\"op\":\"subscribe\",\"channel\":\"" + ch + "\"}", true).get(5, TimeUnit.SECONDS);
        }
        List<JsonNode> answers = new ArrayList<>();
        for (String ch : channels) {
            answers.add(await("answer to subscribe " + ch, from, timeout, m -> ch.equals(m.path("channel").asString(""))));
        }
        return answers;
    }

    /** The position of the next message to arrive; pass it to {@link #await} to look only at later messages. */
    public int mark() {
        drain();
        return seen.size();
    }

    /**
     * The first message received at or after position {@code from} that matches, waiting for new ones until
     * {@code timeout}. Nothing is consumed: several awaits may look at the same messages. Fails after the timeout
     * with every message received so far.
     */
    public JsonNode await(String what, int from, Duration timeout, Predicate<JsonNode> matches) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        int next = from;
        while (true) {
            drain();
            for (; next < seen.size(); next++) {
                JsonNode m = json.readTree(seen.get(next));
                if (matches.test(m)) {
                    return m;
                }
            }
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                throw new AssertionError("no " + what + " within " + timeout.toMillis() + " ms; received "
                        + seen.size() + " messages: " + seen);
            }
            String raw = feed.poll(Math.min(left, TimeUnit.MILLISECONDS.toNanos(200)), TimeUnit.NANOSECONDS);
            if (raw != null) {
                seen.add(raw);
            }
        }
    }

    private void drain() {
        feed.drainTo(seen);
    }

    @Override
    public void close() {
        socket.abort();
    }
}
