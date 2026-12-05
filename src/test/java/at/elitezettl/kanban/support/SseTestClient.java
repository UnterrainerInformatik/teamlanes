package at.elitezettl.kanban.support;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Reads a server-sent event stream line by line, including comment lines (keepalives), which a JAX-RS
 * {@code SseEventSource} would swallow.
 */
public final class SseTestClient implements AutoCloseable {

    /** One dispatched event, or a comment ({@code event} null, {@code comment} set). */
    public record Message(String event, String data, String comment) {
        public boolean isSnapshot() {
            return "snapshot".equals(event);
        }
    }

    private static final Message END = new Message(null, null, null);

    private final BlockingQueue<Message> messages = new LinkedBlockingQueue<>();
    private final HttpResponse<InputStream> response;
    private final Thread reader;
    private volatile boolean ended;

    private SseTestClient(HttpResponse<InputStream> response) {
        this.response = response;
        this.reader = Thread.ofVirtual().start(this::read);
    }

    public static SseTestClient open(URI uri, String token) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).header("Accept", "text/event-stream").GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<InputStream> response = HttpClient.newHttpClient()
                .send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        return new SseTestClient(response);
    }

    public int status() {
        return response.statusCode();
    }

    public String header(String name) {
        return response.headers().firstValue(name).orElse(null);
    }

    /** Next snapshot event, skipping comments; null when none arrives in time or the stream ended. */
    public Message nextSnapshot(Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            Message message = messages.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (message == null || message == END) {
                return null;
            }
            if (message.isSnapshot()) {
                return message;
            }
        }
    }

    /** Everything that arrives within {@code duration}. */
    public List<Message> collect(Duration duration) throws InterruptedException {
        List<Message> result = new ArrayList<>();
        long deadline = System.nanoTime() + duration.toNanos();
        long left;
        while ((left = deadline - System.nanoTime()) > 0) {
            Message message = messages.poll(left, TimeUnit.NANOSECONDS);
            if (message == END) {
                break;
            }
            if (message != null) {
                result.add(message);
            }
        }
        return result;
    }

    /** Whether the server closed the stream within {@code timeout}. */
    public boolean awaitEnd(Duration timeout) throws InterruptedException {
        reader.join(timeout);
        return ended;
    }

    @Override
    public void close() throws IOException {
        response.body().close();
        reader.interrupt();
    }

    private void read() {
        try (BufferedReader lines = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String event = null;
            StringBuilder data = null;
            String line;
            while ((line = lines.readLine()) != null) {
                if (line.isEmpty()) {
                    if (event != null || data != null) {
                        messages.add(new Message(event == null ? "message" : event,
                                data == null ? null : data.toString(), null));
                    }
                    event = null;
                    data = null;
                } else if (line.startsWith(":")) {
                    messages.add(new Message(null, null, line.substring(1).strip()));
                } else if (line.startsWith("event:")) {
                    event = line.substring(6).strip();
                } else if (line.startsWith("data:")) {
                    String value = line.substring(5);
                    value = value.startsWith(" ") ? value.substring(1) : value;
                    data = data == null ? new StringBuilder(value) : data.append('\n').append(value);
                }
            }
        } catch (IOException e) {
            // Closed by the test or the server.
        } finally {
            ended = true;
            messages.add(END);
        }
    }
}
