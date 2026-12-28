package com.lfae.api.storage;

import com.lfae.api.exceptions.ServiceUnavailableException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The requests R2 receives and what the API makes of its answers, against a small HTTP server that
 * plays R2. scripts/smoke-native.sh tries the same class against a real S3 server.
 */
class R2ImageStorageTest {
    private static final byte[] CONTENT = {1, 2, 3};

    private record Request(String method, String path, String query, Map<String, String> headers, byte[] body) {
    }

    private record Answer(int status, String body) {
    }

    private final List<Request> requests = new ArrayList<>();
    // What the server answers, in order; 200 with no body once empty
    private final Queue<Answer> answers = new ArrayDeque<>();

    private HttpServer server;
    private R2ImageStorage storage;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name, values.getFirst()));
            requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestURI().getQuery(), headers, exchange.getRequestBody().readAllBytes()));
            Answer answer = answers.isEmpty() ? new Answer(200, "") : answers.remove();
            byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/xml");
            exchange.sendResponseHeaders(answer.status(), body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        storage = R2ImageStorage.connect("http://127.0.0.1:" + server.getAddress().getPort(), "photos", "key-id", "key-secret");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void savesTheFileAsItIsWithItsTypeAndCacheTime() {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        assertThat(requests).singleElement().satisfies(request -> {
            assertThat(request.method()).isEqualTo("PUT");
            assertThat(request.path()).isEqualTo("/photos/churches/a.webp");
            // The bytes alone: R2 refuses the chunked format the client uses by default
            assertThat(request.body()).isEqualTo(CONTENT);
            assertThat(request.headers())
                    .containsEntry("Content-Type", "image/webp")
                    .containsEntry("Cache-Control", "public, max-age=31536000, s-maxage=86400, immutable")
                    // Refuses a key already in use
                    .containsEntry("If-None-Match", "*");
            assertThat(request.headers().get("Authorization")).contains("key-id").doesNotContain("key-secret");
        });
    }

    @Test
    void aRefusedSaveIsA503TheDashboardCanExplain() {
        answers.add(new Answer(403, "<Error><Code>AccessDenied</Code><Message>Denied</Message></Error>"));

        assertThatThrownBy(() -> storage.save("churches/a.webp", CONTENT, "image/webp"))
                .isInstanceOfSatisfying(ServiceUnavailableException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo("IMAGE_STORAGE_UNAVAILABLE"));
    }

    @Test
    void anUnreachableServerIsA503Too() {
        server.stop(0);

        assertThatThrownBy(() -> storage.save("churches/a.webp", CONTENT, "image/webp"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void readsTheFile() {
        answers.add(new Answer(200, "photo"));

        assertThat(storage.read("events/a.webp"))
                .hasValueSatisfying(file -> assertThat(file).asString(StandardCharsets.UTF_8).isEqualTo("photo"));

        assertThat(requests).singleElement().satisfies(request -> {
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.path()).isEqualTo("/photos/events/a.webp");
        });
    }

    @Test
    void aMissingFileIsEmptyButARefusedReadIsA503() {
        answers.add(new Answer(404, "<Error><Code>NoSuchKey</Code><Message>Not found</Message></Error>"));
        answers.add(new Answer(403, "<Error><Code>AccessDenied</Code><Message>Denied</Message></Error>"));

        assertThat(storage.read("events/a.webp")).isEmpty();
        assertThatThrownBy(() -> storage.read("events/a.webp"))
                .isInstanceOfSatisfying(ServiceUnavailableException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo("IMAGE_STORAGE_UNAVAILABLE"));
    }

    @Test
    void deletesTheFile() {
        answers.add(new Answer(204, ""));

        assertThatCode(() -> storage.delete("churches/a.webp")).doesNotThrowAnyException();

        assertThat(requests).singleElement().satisfies(request -> {
            assertThat(request.method()).isEqualTo("DELETE");
            assertThat(request.path()).isEqualTo("/photos/churches/a.webp");
        });
    }

    @Test
    void listsEveryPage() {
        answers.add(new Answer(200, page("churches/a.webp", "2026-12-01T10:00:00.000Z", "next-page")));
        answers.add(new Answer(200, page("churches/b.webp", "2026-12-02T10:00:00.000Z", null)));

        assertThat(storage.list()).containsExactly(
                new StoredFile("churches/a.webp", Instant.parse("2026-12-01T10:00:00Z")),
                new StoredFile("churches/b.webp", Instant.parse("2026-12-02T10:00:00Z")));
        assertThat(requests).hasSize(2);
        assertThat(requests.get(1).query()).contains("continuation-token=next-page");
    }

    // nextToken null: the last page
    private static String page(String key, String savedAt, String nextToken) {
        String next = nextToken == null
                ? "<IsTruncated>false</IsTruncated>"
                : "<IsTruncated>true</IsTruncated><NextContinuationToken>" + nextToken + "</NextContinuationToken>";
        return "<ListBucketResult><Name>photos</Name>" + next + "<Contents><Key>" + key + "</Key><LastModified>"
                + savedAt + "</LastModified><Size>3</Size></Contents></ListBucketResult>";
    }
}
