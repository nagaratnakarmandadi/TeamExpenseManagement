package com.vcube.teamexpensemanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.vcube.teamexpensemanager.entity.RecurringFrequency;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RecurringExpenseRequest(
        @NotBlank(message = "Description is required")
        String description,

        @NotNull(message = "Amount is required")
        @Positive(message = "Amount must be greater than zero")
        BigDecimal amount,

        String currency,

        @NotBlank(message = "Category is required")
        String category,

        @NotNull(message = "Frequency is required")
        RecurringFrequency frequency,

        LocalDate nextRunDate,

        String vendorName,

        @NotNull(message = "Event ID is required")
        Long eventId,

        @NotNull(message = "User ID is required")
        Long userId
) {}
