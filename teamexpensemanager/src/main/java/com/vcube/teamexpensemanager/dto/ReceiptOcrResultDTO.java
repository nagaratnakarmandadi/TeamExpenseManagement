package com.vcube.teamexpensemanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceiptOcrResultDTO(
        String vendorName,
        BigDecimal amount,
        String currency,
        LocalDate expenseDate,
        String invoiceNumber,
        String gstin,
        String suggestedCategory,
        String rawTextPreview,
        String engine
) {}
