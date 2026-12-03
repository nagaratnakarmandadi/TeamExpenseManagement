package com.vcube.teamexpensemanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

class HttpGoogleTokenVerifierTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> responseBody = new AtomicReference<>("{}");
    private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/tokeninfo", exchange -> {
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/tokeninfo";
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void verifiesValidGoogleIdTokenAndRejectsInvalidOnes() {
        HttpGoogleTokenVerifier verifier = new HttpGoogleTokenVerifier(
                "client-123.apps.googleusercontent.com",
                baseUrl,
                HttpClient.newHttpClient(),
                JsonMapper.builder().build()
        );

        long futureExp = Instant.now().plusSeconds(3600).getEpochSecond();
        responseStatus.set(200);
        responseBody.set("""
                {"sub":"google-sub-1","email":"Sso.User@gmail.com","email_verified":"true","name":"SSO User","aud":"client-123.apps.googleusercontent.com","exp":"%d"}
                """.formatted(futureExp));

        GoogleTokenVerifier.GoogleTokenPayload payload = verifier.verify("valid-id-token");
        assertThat(payload.subject()).isEqualTo("google-sub-1");
        assertThat(payload.email()).isEqualTo("sso.user@gmail.com");
        assertThat(payload.name()).isEqualTo("SSO User");

        // Audience mismatch rejected
        responseBody.set("""
                {"sub":"google-sub-1","email":"sso@gmail.com","email_verified":"true","aud":"wrong-client","exp":"%d"}
                """.formatted(futureExp));
        assertThatThrownBy(() -> verifier.verify("bad-aud"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("audience");

        // Unverified email rejected
        responseBody.set("""
                {"sub":"google-sub-1","email":"sso@gmail.com","email_verified":"false","aud":"client-123.apps.googleusercontent.com","exp":"%d"}
                """.formatted(futureExp));
        assertThatThrownBy(() -> verifier.verify("unverified"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("not verified");
    }
}
