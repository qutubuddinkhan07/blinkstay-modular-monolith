package com.blinkstay.flow;

import com.blinkstay.support.PostgresContainerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BLINK-20: JSON responses are gzip-compressed by the real web server (Tomcat).
 * MockMvc skips Tomcat, so this test starts the app on a random port and uses java.net.http.HttpClient,
 * which does NOT unzip on its own: we see the real header and the real gzip bytes.
 * /v3/api-docs is used as a large, data-independent JSON response (switched on for this test only).
 * Note: server.compression.min-response-size only applies when Tomcat knows the length up front;
 * Spring writes JSON without a Content-Length, so even small JSON answers are gzipped. That is fine.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "springdoc.api-docs.enabled=true")
@ActiveProfiles("test")
@Import(PostgresContainerConfig.class)
class ResponseCompressionIT {

    private static final String LARGE_JSON = "/v3/api-docs";       // many KB
    private static final String SMALL_JSON = "/api/v1/auth/csrf";  // well under 1 KB

    @Value("${local.server.port}")
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<byte[]> get(String path, boolean acceptGzip) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (acceptGzip) {
            request.header("Accept-Encoding", "gzip");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void largeJsonIsGzippedWhenTheClientAcceptsGzip() throws Exception {
        HttpResponse<byte[]> response = get(LARGE_JSON, true);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Encoding")).hasValue("gzip");
        // caches and proxies (Netlify) must keep gzip and plain copies apart
        // header values in Vary are case-insensitive; Tomcat sends one lowercase, comma-separated value
        assertThat(response.headers().allValues("Vary"))
                .anyMatch(v -> v.toLowerCase().contains("accept-encoding"));

        byte[] body = response.body();
        assertThat(body[0]).isEqualTo((byte) 0x1f);   // gzip magic number
        assertThat(body[1]).isEqualTo((byte) 0x8b);
        String json = new String(new GZIPInputStream(new ByteArrayInputStream(body)).readAllBytes(),
                StandardCharsets.UTF_8);
        assertThat(json).startsWith("{").contains("\"openapi\"");
        assertThat(body.length).isLessThan(json.getBytes(StandardCharsets.UTF_8).length);
    }

    @Test
    void largeJsonIsPlainWhenTheClientDoesNotAcceptGzip() throws Exception {
        HttpResponse<byte[]> response = get(LARGE_JSON, false);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Encoding")).isEmpty();
        assertThat(new String(response.body(), StandardCharsets.UTF_8)).startsWith("{");
    }

}