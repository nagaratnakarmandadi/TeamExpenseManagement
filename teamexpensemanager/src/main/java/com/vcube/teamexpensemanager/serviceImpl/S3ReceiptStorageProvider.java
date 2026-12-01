package com.vcube.teamexpensemanager.serviceImpl;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Objects;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.service.ReceiptStorageProvider;

/**
 * Zero-SDK S3-compatible object storage provider using Java HttpClient and AWS SigV4.
 * Supports AWS S3, Cloudflare R2, MinIO, and other S3-compatible object stores.
 */
@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
public class S3ReceiptStorageProvider implements ReceiptStorageProvider {

    private static final DateTimeFormatter AMZ_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final URI baseEndpoint;
    private final String region;
    private final String bucket;
    private final String accessKey;
    private final String secretKey;
    private final boolean pathStyle;
    private final HttpClient httpClient;
    private final Clock clock;

    @Autowired
    public S3ReceiptStorageProvider(
            @Value("${app.s3.endpoint:}") String endpoint,
            @Value("${app.s3.region:us-east-1}") String region,
            @Value("${app.s3.bucket:}") String bucket,
            @Value("${app.s3.access-key:}") String accessKey,
            @Value("${app.s3.secret-key:}") String secretKey,
            @Value("${app.s3.path-style:true}") boolean pathStyle) {
        this(endpoint, region, bucket, accessKey, secretKey, pathStyle,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                Clock.systemUTC());
    }

    S3ReceiptStorageProvider(
            String endpoint,
            String region,
            String bucket,
            String accessKey,
            String secretKey,
            boolean pathStyle,
            HttpClient httpClient,
            Clock clock) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("app.s3.bucket must be set when app.storage.provider=s3");
        }
        if (accessKey == null || accessKey.isBlank() || secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("app.s3.access-key and app.s3.secret-key must be set when app.storage.provider=s3");
        }
        String resolvedRegion = (region == null || region.isBlank()) ? "us-east-1" : region.trim();
        String resolvedEndpoint = (endpoint == null || endpoint.isBlank())
                ? "https://s3." + resolvedRegion + ".amazonaws.com"
                : endpoint.trim().replaceAll("/+$", "");
        this.baseEndpoint = URI.create(resolvedEndpoint);
        this.region = resolvedRegion;
        this.bucket = bucket.trim();
        this.accessKey = accessKey.trim();
        this.secretKey = secretKey;
        this.pathStyle = pathStyle;
        this.httpClient = Objects.requireNonNull(httpClient);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public String getProviderName() {
        return "s3";
    }

    @Override
    public void store(String objectKey, InputStream data, long contentLength, String contentType) {
        String normalizedKey = sanitizeKey(objectKey);
        byte[] payload;
        try {
            payload = data.readAllBytes();
        } catch (IOException ex) {
            throw new RuntimeException("Failed to read receipt upload stream", ex);
        }

        HttpRequest request = buildSignedRequest(
                "PUT",
                normalizedKey,
                payload,
                contentType != null && !contentType.isBlank() ? contentType : "application/octet-stream");
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RuntimeException("S3 upload failed with HTTP " + response.statusCode());
            }
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new RuntimeException("Failed to upload receipt object to S3: " + normalizedKey, ex);
        }
    }

    @Override
    public Resource load(String objectKey, String displayFileName) {
        String normalizedKey = sanitizeKey(objectKey);
        HttpRequest request = buildSignedRequest("GET", normalizedKey, new byte[0], null);
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 404) {
                throw new ResourceNotFoundException("Receipt file not found on S3 storage: " + displayFileName);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RuntimeException("S3 download failed with HTTP " + response.statusCode());
            }
            return new ByteArrayResource(response.body()) {
                @Override
                public String getFilename() {
                    return displayFileName;
                }
            };
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ResourceNotFoundException("Receipt file could not be read from S3: " + displayFileName);
        }
    }

    @Override
    public void delete(String objectKey) {
        String normalizedKey = sanitizeKey(objectKey);
        HttpRequest request = buildSignedRequest("DELETE", normalizedKey, new byte[0], null);
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
                throw new RuntimeException("S3 delete failed with HTTP " + response.statusCode());
            }
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // Keep DB metadata deletion resilient
        }
    }

    HttpRequest buildSignedRequest(String method, String objectKey, byte[] payload, String contentType) {
        Instant now = clock.instant();
        String amzDate = AMZ_DATE_FORMAT.format(now);
        String dateStamp = DATE_STAMP_FORMAT.format(now);
        String payloadHash = sha256Hex(payload);

        TargetLocation target = resolveTarget(objectKey);
        String canonicalHeaders = "host:" + target.hostHeader() + "\n"
                + "x-amz-content-sha256:" + payloadHash + "\n"
                + "x-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";

        String canonicalRequest = method + "\n"
                + target.canonicalUri() + "\n"
                + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + payloadHash;

        String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n"
                + amzDate + "\n"
                + credentialScope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = getSignatureKey(secretKey, dateStamp, region, "s3");
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey, stringToSign));

        String authorization = "AWS4-HMAC-SHA256 "
                + "Credential=" + accessKey + "/" + credentialScope + ", "
                + "SignedHeaders=" + signedHeaders + ", "
                + "Signature=" + signature;

        HttpRequest.BodyPublisher publisher = ("PUT".equals(method) || "POST".equals(method))
                ? HttpRequest.BodyPublishers.ofByteArray(payload)
                : HttpRequest.BodyPublishers.noBody();

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(target.uri())
                .timeout(Duration.ofSeconds(30))
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", authorization)
                .method(method, publisher);

        if (contentType != null && !contentType.isBlank()) {
            builder.header("Content-Type", contentType);
        }
        return builder.build();
    }

    private TargetLocation resolveTarget(String objectKey) {
        String encodedKey = encodeObjectKey(objectKey);
        String scheme = baseEndpoint.getScheme();
        int port = baseEndpoint.getPort();
        String baseHost = baseEndpoint.getHost();
        String basePath = baseEndpoint.getRawPath() == null ? "" : baseEndpoint.getRawPath().replaceAll("/+$", "");

        String targetHost;
        String canonicalUri;
        if (pathStyle) {
            targetHost = baseHost;
            canonicalUri = basePath + "/" + encodeSegment(bucket) + "/" + encodedKey;
        } else {
            targetHost = bucket + "." + baseHost;
            canonicalUri = basePath + "/" + encodedKey;
        }
        if (!canonicalUri.startsWith("/")) {
            canonicalUri = "/" + canonicalUri;
        }

        boolean defaultPort = port <= 0
                || ("https".equalsIgnoreCase(scheme) && port == 443)
                || ("http".equalsIgnoreCase(scheme) && port == 80);
        String hostHeader = defaultPort ? targetHost : targetHost + ":" + port;
        String url = scheme + "://" + hostHeader + canonicalUri;
        return new TargetLocation(URI.create(url), hostHeader, canonicalUri);
    }

    private static String sanitizeKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new BadRequestException("Invalid target storage path");
        }
        return objectKey.replaceFirst("^/+", "");
    }

    private static String encodeObjectKey(String key) {
        String[] parts = key.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(encodeSegment(parts[i]));
        }
        return sb.toString();
    }

    private static String encodeSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private static String sha256Hex(byte[] input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 signing error", ex);
        }
    }

    private static byte[] getSignatureKey(String secret, String dateStamp, String region, String service) {
        byte[] kSecret = ("AWS4" + secret).getBytes(StandardCharsets.UTF_8);
        byte[] kDate = hmacSha256(kSecret, dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        return hmacSha256(kService, "aws4_request");
    }

    private record TargetLocation(URI uri, String hostHeader, String canonicalUri) {
    }
}
