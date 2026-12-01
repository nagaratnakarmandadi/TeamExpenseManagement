package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;

import com.sun.net.httpserver.HttpServer;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;

class S3ReceiptStorageProviderTest {

    private HttpServer server;
    private String baseEndpoint;
    private final Map<String, byte[]> objectStore = new ConcurrentHashMap<>();
    private final AtomicReference<String> lastAuthHeader = new AtomicReference<>();
    private final AtomicReference<String> lastAmzDate = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastAmzDate.set(exchange.getRequestHeaders().getFirst("x-amz-date"));
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();

            if ("PUT".equalsIgnoreCase(method)) {
                byte[] body = exchange.getRequestBody().readAllBytes();
                objectStore.put(path, body);
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
                return;
            }
            if ("GET".equalsIgnoreCase(method)) {
                byte[] data = objectStore.get(path);
                if (data == null) {
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                    return;
                }
                exchange.sendResponseHeaders(200, data.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(data);
                }
                return;
            }
            if ("DELETE".equalsIgnoreCase(method)) {
                objectStore.remove(path);
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
        });
        server.start();
        baseEndpoint = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        objectStore.clear();
    }

    @Test
    void putGetDeleteSignsWithSigV4AndPersistsObjects() throws Exception {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
        S3ReceiptStorageProvider provider = new S3ReceiptStorageProvider(
                baseEndpoint,
                "ap-south-1",
                "team-receipts",
                "AKIAIOSFODNN7EXAMPLE",
                "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
                true,
                HttpClient.newHttpClient(),
                fixedClock
        );

        assertThat(provider.getProviderName()).isEqualTo("s3");

        byte[] payload = "invoice-image-bytes".getBytes(StandardCharsets.UTF_8);
        String key = "expenses/7/hotel bill.png";
        provider.store(key, new ByteArrayInputStream(payload), payload.length, "image/png");

        assertThat(lastAmzDate.get()).isEqualTo("20261201T120000Z");
        assertThat(lastAuthHeader.get())
                .startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20261201/ap-south-1/s3/aws4_request,")
                .contains("SignedHeaders=host;x-amz-content-sha256;x-amz-date,")
                .contains("Signature=");
        assertThat(objectStore).containsKey("/team-receipts/expenses/7/hotel bill.png");

        Resource loaded = provider.load(key, "hotel bill.png");
        assertThat(loaded.getFilename()).isEqualTo("hotel bill.png");
        assertThat(loaded.getContentAsByteArray()).isEqualTo(payload);

        provider.delete(key);
        assertThatThrownBy(() -> provider.load(key, "hotel bill.png"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void constructorRejectsMissingBucketOrCredentials() {
        assertThatThrownBy(() -> new S3ReceiptStorageProvider(
                baseEndpoint, "us-east-1", "", "key", "secret", true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.s3.bucket");

        assertThatThrownBy(() -> new S3ReceiptStorageProvider(
                baseEndpoint, "us-east-1", "bucket", "", "secret", true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.s3.access-key");
    }
}
