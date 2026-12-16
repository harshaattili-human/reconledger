package dev.harshaattili.reconledger;

import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"recon.request-upload-timeout.enabled=true",
        "recon.request-upload-timeout.millis=300"})
@ActiveProfiles("test")
class RequestUploadTimeoutHttpTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    private final HttpClient client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
    private static final String BATCH = """
        {"businessDate":"2026-12-16","currency":"USD",
         "leftRecords":[{"recordId":"left-1","reference":"UPLOAD-1","amount":"10.00"}],
         "rightRecords":[]}
        """;

    @Test void stalledFixedAndChunkedBodiesReleaseTheConnectionWithoutMutation() throws Exception {
        for (boolean chunked : List.of(false, true)) {
            String key = "upload-" + UUID.randomUUID();
            var outcome = stall(key, chunked);
            assertThat(outcome.elapsed()).isLessThan(Duration.ofSeconds(3));
            assertThat(outcome.response()).doesNotContain(" 200 ").doesNotContain(" 201 ");
            assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM recon_batch WHERE idempotency_key = ?", Integer.class, key)).isZero();

            var retry = post(key, BATCH);
            assertThat(retry.statusCode()).isEqualTo(201);
            assertThat(body(retry).get("id").asText()).isNotBlank();
        }
    }

    private StallOutcome stall(String key, boolean chunked) throws Exception {
        try (var socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3_000);
            String framing = chunked ? "Transfer-Encoding: chunked\r\n" : "Content-Length: 1000\r\n";
            String partial = chunked ? "10\r\n{" : "{";
            String headers = "POST /api/batches HTTP/1.1\r\n"
                + "Host: 127.0.0.1:" + port + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Idempotency-Key: " + key + "\r\n"
                + framing + "Connection: close\r\n\r\n";
            socket.getOutputStream().write((headers + partial).getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            long started = System.nanoTime();
            var received = new ByteArrayOutputStream();
            try {
                socket.getInputStream().transferTo(received);
            } catch (SocketException reset) {
                // Tomcat may reset or close a connection whose body read times out.
            }
            return new StallOutcome(Duration.ofNanos(System.nanoTime() - started),
                received.toString(StandardCharsets.UTF_8));
        }
    }

    private HttpResponse<String> post(String key, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/batches"))
            .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json")
            .header("Idempotency-Key", key).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response) throws Exception { return json.readTree(response.body()); }
    private record StallOutcome(Duration elapsed, String response) { }
}
