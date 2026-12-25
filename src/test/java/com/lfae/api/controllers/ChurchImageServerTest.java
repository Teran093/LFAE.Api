package com.lfae.api.controllers;

import com.jayway.jsonpath.JsonPath;
import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;
import com.lfae.api.support.TestSessions;
import com.lfae.api.support.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Photos against the real server (Tomcat on a random port), for what MockMvc can't show: the upload
 * limit, and files deleted only once a transaction really commits. Not @Transactional: every request
 * commits, so each test empties the tables it used.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChurchImageServerTest {

    private static final String LISBON = """
            {
              "type": "church", "slug": "lisboa", "countryCode": "PT", "city": "Lisboa",
              "translations": [{"languageCode": "en", "name": "Church in Lisbon"}],
              "contact": null,
              "meetings": []
            }
            """;
    private static final String COVER = "{\"kind\": \"cover\", \"translations\": [{\"languageCode\": \"en\", \"altText\": \"The door\"}]}";
    private static final String GALLERY = "{\"kind\": \"gallery\", \"translations\": [{\"languageCode\": \"en\", \"altText\": \"A park\"}]}";

    @LocalServerPort
    private int port;

    @Value("${lfae.images.local-dir}")
    private String localDir;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Clock clock;

    private RestClient client;
    private String cookies;
    private String xsrfToken;

    /** What the server answered. */
    private record Answer(int status, String body) {
    }

    // An owner, so the same session can also delete the church for good
    @BeforeEach
    void signIn() {
        emptyTables();
        client = RestClient.create("http://localhost:" + port);
        User owner = TestUsers.save(userRepository, clock, Role.OWNER);
        String session = TestSessions.signIn(sessionRepository, owner);

        // CSRF as Angular does it: the XSRF-TOKEN cookie copied into a header
        List<String> setCookies = client.get().uri("/api/languages").retrieve().toBodilessEntity()
                .getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).isNotNull();
        xsrfToken = setCookies.stream()
                .map(ChurchImageServerTest::parse)
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue)
                .findFirst().orElseThrow();
        cookies = "SESSION=" + TestSessions.cookieValue(session) + "; XSRF-TOKEN=" + xsrfToken;
    }

    @AfterEach
    void tearDown() {
        emptyTables();
    }

    @Test
    void anUploadOverTheLimitGets413WithItsCode() {
        String churchId = createLisbon();

        // Just over 2 MB, and over the 3 MB of a whole request: both answered, not a cut connection
        for (int size : List.of(2 * 1024 * 1024 + 1024, 4 * 1024 * 1024)) {
            Answer answer = upload(churchId, new byte[size], GALLERY);

            assertThat(answer.status()).as("%d bytes", size).isEqualTo(413);
            assertThat((String) JsonPath.read(answer.body(), "$.code")).isEqualTo("IMAGE_TOO_LARGE");
        }
    }

    @Test
    void filesAreDeletedOnlyOnceTheChangeIsCommitted() throws IOException {
        String churchId = createLisbon();
        byte[] photo = fixture("lossy-40x30.webp");

        String firstCover = keyOf(upload(churchId, photo, COVER));
        String secondCover = keyOf(upload(churchId, photo, COVER));
        String galleryPhoto = keyOf(upload(churchId, photo, GALLERY));
        // A new cover replaces the old one: the old file goes with its committed change
        assertThat(file(firstCover)).doesNotExist();
        assertThat(file(secondCover)).exists();
        assertThat(file(galleryPhoto)).exists();

        String galleryId = jdbcClient.sql("SELECT id FROM images WHERE storage_key = :key")
                .param("key", galleryPhoto).query(UUID.class).single().toString();
        assertThat(send(HttpMethod.DELETE, "/api/dashboard/churches/" + churchId + "/images/" + galleryId, null).status())
                .isEqualTo(204);
        assertThat(file(galleryPhoto)).doesNotExist();

        // Deleting the church for good takes its cover's file too
        assertThat(send(HttpMethod.DELETE, "/api/dashboard/churches/" + churchId, null).status()).isEqualTo(204);
        assertThat(send(HttpMethod.DELETE, "/api/dashboard/churches/trash/" + churchId, null).status()).isEqualTo(204);
        assertThat(file(secondCover)).doesNotExist();
        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM images").query(Long.class).single()).isZero();
    }

    private String createLisbon() {
        Answer answer = send(HttpMethod.POST, "/api/dashboard/churches", LISBON);
        assertThat(answer.status()).as(answer.body()).isEqualTo(201);
        return JsonPath.read(answer.body(), "$.id");
    }

    // As the dashboard sends it: the file, and the texts as a JSON part
    private Answer upload(String churchId, byte[] content, String json) {
        // A file part needs a file name, which a plain ByteArrayResource doesn't have
        ByteArrayResource file = new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "photo.webp";
            }
        };
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType("image/webp"));
        HttpHeaders dataHeaders = new HttpHeaders();
        dataHeaders.setContentType(MediaType.APPLICATION_JSON);
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new HttpEntity<>(file, fileHeaders));
        parts.add("data", new HttpEntity<>(json, dataHeaders));

        return client.post().uri("/api/dashboard/churches/" + churchId + "/images")
                .header(HttpHeaders.COOKIE, cookies)
                .header("X-XSRF-TOKEN", xsrfToken)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                        new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private Answer send(HttpMethod method, String path, String json) {
        RestClient.RequestBodySpec request = client.method(method).uri(path)
                .header(HttpHeaders.COOKIE, cookies)
                .header("X-XSRF-TOKEN", xsrfToken);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(json);
        }
        return request.exchange((req, response) -> new Answer(response.getStatusCode().value(),
                new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private String keyOf(Answer upload) {
        assertThat(upload.status()).as(upload.body()).isEqualTo(201);
        String url = JsonPath.read(upload.body(), "$.url");
        return url.substring(url.indexOf("churches/"));
    }

    private Path file(String key) {
        return Path.of(localDir).resolve(key);
    }

    private static HttpCookie parse(String setCookieHeader) {
        String pair = setCookieHeader.split(";", 2)[0];
        int equals = pair.indexOf('=');
        return new HttpCookie(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
    }

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = ChurchImageServerTest.class.getResourceAsStream("/images/" + name)) {
            assertThat(in).as(name).isNotNull();
            return in.readAllBytes();
        }
    }

    // Children before parents, as the foreign keys need
    private void emptyTables() {
        String database = jdbcClient.sql("SELECT current_database()").query(String.class).single();
        assertThat(database).as("ChurchImageServerTest only runs on lfae_test").isEqualTo("lfae_test");
        jdbcClient.sql("DELETE FROM church_images").update();
        jdbcClient.sql("DELETE FROM images").update();
        jdbcClient.sql("DELETE FROM consents").update();
        jdbcClient.sql("DELETE FROM churches").update();
        jdbcClient.sql("DELETE FROM spring_session").update();
        jdbcClient.sql("DELETE FROM activity_log").update();
        jdbcClient.sql("DELETE FROM users").update();
    }
}
