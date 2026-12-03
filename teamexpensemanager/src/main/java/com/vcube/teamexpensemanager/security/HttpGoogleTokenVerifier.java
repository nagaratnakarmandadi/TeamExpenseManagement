package com.vcube.teamexpensemanager.security;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verifies Google Identity Services ID tokens against Google's tokeninfo endpoint.
 */
@Component
public class HttpGoogleTokenVerifier implements GoogleTokenVerifier {

    private final String googleClientId;
    private final String tokenInfoBaseUrl;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;

    @Autowired
    public HttpGoogleTokenVerifier(
            @Value("${app.oauth.google.client-id:}") String googleClientId) {
        this(googleClientId, "https://oauth2.googleapis.com/tokeninfo",
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                JsonMapper.builder().build());
    }

    HttpGoogleTokenVerifier(String googleClientId, String tokenInfoBaseUrl, HttpClient httpClient, JsonMapper jsonMapper) {
        this.googleClientId = googleClientId;
        this.tokenInfoBaseUrl = tokenInfoBaseUrl;
        this.httpClient = httpClient;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public GoogleTokenPayload verify(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw new BadCredentialsException("Google ID token is required");
        }
        try {
            String url = tokenInfoBaseUrl + "?id_token=" + URLEncoder.encode(idToken.trim(), StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BadCredentialsException("Invalid Google ID token");
            }

            JsonNode json = jsonMapper.readTree(response.body());
            String aud = json.path("aud").asText("");
            if (googleClientId != null && !googleClientId.isBlank() && !googleClientId.trim().equals(aud)) {
                throw new BadCredentialsException("Google token audience mismatch");
            }

            boolean emailVerified = "true".equalsIgnoreCase(json.path("email_verified").asText("false"));
            if (!emailVerified) {
                throw new BadCredentialsException("Google account email is not verified");
            }

            long expEpoch = json.path("exp").asLong(0L);
            if (expEpoch > 0 && Instant.now().getEpochSecond() > expEpoch) {
                throw new BadCredentialsException("Google ID token has expired");
            }

            String email = json.path("email").asText("").trim().toLowerCase();
            String sub = json.path("sub").asText("").trim();
            String name = json.path("name").asText("").trim();
            if (email.isBlank() || sub.isBlank()) {
                throw new BadCredentialsException("Google token missing required identity claims");
            }
            if (name.isBlank()) {
                name = email.substring(0, email.indexOf('@'));
            }
            return new GoogleTokenPayload(sub, email, true, name);
        } catch (BadCredentialsException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadCredentialsException("Unable to verify Google ID token", ex);
        }
    }
}
