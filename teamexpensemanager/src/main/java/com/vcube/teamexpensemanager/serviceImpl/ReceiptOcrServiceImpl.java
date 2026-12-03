package com.vcube.teamexpensemanager.serviceImpl;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.vcube.teamexpensemanager.dto.ReceiptOcrResultDTO;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.service.ReceiptOcrService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Receipt OCR extraction service with optional Gemini Vision REST integration
 * and deterministic PDF/text/filename regex parsing fallback.
 */
@Service
public class ReceiptOcrServiceImpl implements ReceiptOcrService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptOcrServiceImpl.class);

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif", "application/pdf", "text/plain"
    );

    private static final Pattern GSTIN_PATTERN =
            Pattern.compile("\\b([0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z])\\b");
    private static final Pattern INVOICE_PATTERN =
            Pattern.compile("(?i)(?:invoice|inv|bill|receipt)\\s*(?:no\\.?|number|#|:)\\s*[:#-]?\\s*([A-Z0-9][A-Z0-9/_-]{2,30})");
    private static final Pattern TOTAL_AMOUNT_PATTERN =
            Pattern.compile("(?i)(?:grand\\s+total|total\\s+amount|net\\s+payable|amount\\s+due|total)\\s*[:\\-]?\\s*(INR|USD|EUR|GBP|AED|SGD|RS\\.?|₹|\\$|€|£)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern GENERIC_CURRENCY_AMOUNT_PATTERN =
            Pattern.compile("(INR|USD|EUR|GBP|AED|SGD|Rs\\.?|₹|\\$|€|£)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("\\b(20[0-9]{2}-[0-9]{2}-[0-9]{2})\\b");
    private static final Pattern DMY_DATE_PATTERN = Pattern.compile("\\b([0-9]{2}[/-][0-9]{2}[/-]20[0-9]{2})\\b");
    private static final Pattern EXPLICIT_VENDOR_PATTERN =
            Pattern.compile("(?im)^(?:vendor|merchant|billed\\s+by|merchant\\s+name|store)\\s*[:\\-]\\s*(.+)$");
    private static final Pattern PDF_TEXT_OBJECT_PATTERN = Pattern.compile("\\(([^()]{2,120})\\)\\s*Tj");

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final String geminiApiKey;

    @Autowired
    public ReceiptOcrServiceImpl(
            @Value("${app.ocr.gemini-api-key:}") String geminiApiKey) {
        this(geminiApiKey, JsonMapper.builder().build(),
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    ReceiptOcrServiceImpl(String geminiApiKey, JsonMapper jsonMapper, HttpClient httpClient) {
        this.geminiApiKey = geminiApiKey;
        this.jsonMapper = jsonMapper;
        this.httpClient = httpClient;
    }

    @Override
    public ReceiptOcrResultDTO parseReceipt(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Receipt file cannot be empty");
        }
        String contentType = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT)
                : "application/octet-stream";
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new BadRequestException("Unsupported receipt type for OCR: " + contentType);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new RuntimeException("Unable to read uploaded receipt file", ex);
        }

        if (geminiApiKey != null && !geminiApiKey.isBlank() && !"text/plain".equals(contentType)) {
            ReceiptOcrResultDTO aiResult = tryGeminiVisionOcr(bytes, contentType);
            if (aiResult != null) {
                return aiResult;
            }
        }

        String extractedText = extractReadableText(bytes, contentType);
        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "";
        String engine = extractedText.isBlank() ? "filename-fallback" : "heuristic-text-parser";
        return parseReceiptText(extractedText, originalFilename, engine);
    }

    ReceiptOcrResultDTO parseReceiptText(String extractedText, String fileName, String engine) {
        String combined = ((extractedText != null ? extractedText : "") + "\n"
                + (fileName != null ? fileName.replace('_', ' ') : "")).trim();

        String gstin = extractGroup(GSTIN_PATTERN, combined.toUpperCase(Locale.ROOT), 1);
        String invoiceNumber = extractGroup(INVOICE_PATTERN, combined, 1);
        LocalDate expenseDate = extractDate(combined);

        AmountExtraction amountExtraction = extractAmountAndCurrency(combined);
        String vendorName = extractVendorName(extractedText, fileName);
        String category = suggestCategory(combined);
        String preview = extractedText != null && !extractedText.isBlank()
                ? extractedText.substring(0, Math.min(280, extractedText.length())).replaceAll("\\s+", " ").trim()
                : "";

        return new ReceiptOcrResultDTO(
                vendorName,
                amountExtraction.amount(),
                amountExtraction.currency(),
                expenseDate,
                invoiceNumber,
                gstin,
                category,
                preview,
                engine
        );
    }

    private ReceiptOcrResultDTO tryGeminiVisionOcr(byte[] fileBytes, String mimeType) {
        try {
            String base64Data = Base64.getEncoder().encodeToString(fileBytes);
            String prompt = """
                    Extract receipt fields as strict JSON with keys:
                    vendorName (string|null), amount (number|null), currency (3-letter ISO code like INR/USD/EUR or null),
                    expenseDate (YYYY-MM-DD or null), invoiceNumber (string|null), gstin (15-char string or null),
                    suggestedCategory (one of Food, Travel, Accommodation, Tech, Entertainment, Office, Other).
                    Return ONLY raw JSON.
                    """;
            String payload = jsonMapper.writeValueAsString(java.util.Map.of(
                    "contents", List.of(java.util.Map.of(
                            "parts", List.of(
                                    java.util.Map.of("text", prompt),
                                    java.util.Map.of("inline_data", java.util.Map.of(
                                            "mime_type", mimeType,
                                            "data", base64Data))
                            )
                    ))
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key="
                            + geminiApiKey.trim()))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = jsonMapper.readTree(response.body());
                String raw = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
                String cleanedJson = raw.replaceAll("^```(?:json)?\\s*|\\s*```$", "").trim();
                if (!cleanedJson.isBlank()) {
                    JsonNode fields = jsonMapper.readTree(cleanedJson);
                    BigDecimal amount = fields.hasNonNull("amount") ? new BigDecimal(fields.get("amount").asText()) : null;
                    LocalDate date = fields.hasNonNull("expenseDate") ? LocalDate.parse(fields.get("expenseDate").asText()) : null;
                    return new ReceiptOcrResultDTO(
                            nullableText(fields, "vendorName"),
                            amount,
                            nullableText(fields, "currency"),
                            date,
                            nullableText(fields, "invoiceNumber"),
                            nullableText(fields, "gstin"),
                            nullableText(fields, "suggestedCategory"),
                            "",
                            "gemini-vision"
                    );
                }
            }
        } catch (Exception ex) {
            log.debug("Gemini OCR unavailable, falling back to local parser: {}", ex.getMessage());
        }
        return null;
    }

    private static String nullableText(JsonNode node, String field) {
        if (!node.hasNonNull(field)) {
            return null;
        }
        String v = node.get(field).asText("").trim();
        return v.isEmpty() || "null".equalsIgnoreCase(v) ? null : v;
    }

    private static String extractReadableText(byte[] bytes, String contentType) {
        String utf8 = new String(bytes, StandardCharsets.UTF_8);
        if ("text/plain".equals(contentType)) {
            return utf8;
        }
        if ("application/pdf".equals(contentType) || utf8.startsWith("%PDF")) {
            List<String> pdfTokens = new ArrayList<>();
            Matcher m = PDF_TEXT_OBJECT_PATTERN.matcher(utf8);
            while (m.find()) {
                pdfTokens.add(m.group(1).replace("\\(", "(").replace("\\)", ")"));
            }
            if (!pdfTokens.isEmpty()) {
                return String.join("\n", pdfTokens);
            }
        }
        // Extract contiguous printable runs (>= 4 chars) for simple text chunks embedded in files
        StringBuilder runs = new StringBuilder();
        StringBuilder cur = new StringBuilder();
        for (byte b : bytes) {
            char c = (char) (b & 0xFF);
            if ((c >= 32 && c <= 126) || c == '\n' || c == '\r' || c == '\t') {
                cur.append(c);
            } else {
                if (cur.length() >= 4) {
                    runs.append(cur).append('\n');
                }
                cur.setLength(0);
            }
        }
        if (cur.length() >= 4) {
            runs.append(cur);
        }
        return runs.toString();
    }

    private static AmountExtraction extractAmountAndCurrency(String text) {
        Matcher totalMatcher = TOTAL_AMOUNT_PATTERN.matcher(text);
        if (totalMatcher.find()) {
            return toAmountExtraction(totalMatcher.group(1), totalMatcher.group(2));
        }

        Matcher genericMatcher = GENERIC_CURRENCY_AMOUNT_PATTERN.matcher(text);
        BigDecimal maxAmount = null;
        String detectedCurrency = null;
        while (genericMatcher.find()) {
            AmountExtraction candidate = toAmountExtraction(genericMatcher.group(1), genericMatcher.group(2));
            if (candidate.amount() != null && (maxAmount == null || candidate.amount().compareTo(maxAmount) > 0)) {
                maxAmount = candidate.amount();
                detectedCurrency = candidate.currency();
            }
        }
        return new AmountExtraction(maxAmount, detectedCurrency);
    }

    private static AmountExtraction toAmountExtraction(String rawSymbol, String rawNumber) {
        try {
            BigDecimal amount = new BigDecimal(rawNumber.replace(",", ""));
            String currency = mapCurrencySymbol(rawSymbol);
            return new AmountExtraction(amount, currency);
        } catch (NumberFormatException ex) {
            return new AmountExtraction(null, null);
        }
    }

    private static String mapCurrencySymbol(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        return switch (norm) {
            case "$", "USD" -> "USD";
            case "€", "EUR" -> "EUR";
            case "£", "GBP" -> "GBP";
            case "₹", "RS", "RS.", "INR" -> "INR";
            case "AED", "SGD", "AUD", "CAD", "JPY" -> norm;
            default -> null;
        };
    }

    private static LocalDate extractDate(String text) {
        Matcher iso = ISO_DATE_PATTERN.matcher(text);
        if (iso.find()) {
            try {
                return LocalDate.parse(iso.group(1));
            } catch (DateTimeParseException ignored) {
            }
        }
        Matcher dmy = DMY_DATE_PATTERN.matcher(text);
        if (dmy.find()) {
            String raw = dmy.group(1).replace('-', '/');
            try {
                return LocalDate.parse(raw, DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    private static String extractVendorName(String text, String fileName) {
        if (text != null && !text.isBlank()) {
            Matcher explicit = EXPLICIT_VENDOR_PATTERN.matcher(text);
            if (explicit.find()) {
                return explicit.group(1).trim();
            }
            for (String line : text.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.length() >= 3 && trimmed.length() <= 60
                        && !trimmed.matches("(?i).*(tax invoice|receipt|gstin|invoice|total|date|amount|page \\d).*")
                        && !trimmed.matches("^[0-9\\s.,/-]+$")) {
                    return trimmed;
                }
            }
        }
        if (fileName != null && !fileName.isBlank()) {
            String base = fileName.replaceAll("\\.[^.]+$", "").replaceAll("[_-]+", " ").trim();
            if (base.length() >= 3 && base.length() <= 60) {
                return base;
            }
        }
        return null;
    }

    private static String suggestCategory(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches("(?s).*\\b(uber|ola|cab|taxi|flight|indigo|airlines|train|fuel|petrol)\\b.*")) {
            return "Travel";
        }
        if (lower.matches("(?s).*\\b(hotel|marriott|hyatt|airbnb|resort|stay|lodging)\\b.*")) {
            return "Accommodation";
        }
        if (lower.matches("(?s).*\\b(aws|amazon web services|github|figma|notion|slack|google cloud|saas|software|cloud)\\b.*")) {
            return "Tech";
        }
        if (lower.matches("(?s).*\\b(swiggy|zomato|restaurant|cafe|coffee|dinner|lunch|breakfast|catering|food)\\b.*")) {
            return "Food";
        }
        if (lower.matches("(?s).*\\b(stationery|office|printing|supplies)\\b.*")) {
            return "Office";
        }
        return "Other";
    }

    private static String extractGroup(Pattern pattern, String input, int group) {
        Matcher matcher = pattern.matcher(input);
        return matcher.find() ? matcher.group(group).trim() : null;
    }

    private record AmountExtraction(BigDecimal amount, String currency) {
    }
}
