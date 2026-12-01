package com.vcube.teamexpensemanager.dto;

import java.math.BigDecimal;

public record BudgetSummaryDTO(
        Long eventId,
        String eventName,
        BigDecimal budget,
        BigDecimal totalSpent,
        BigDecimal remainingBudget,
        BigDecimal utilizationPercentage,
        String alertLevel, // NO_BUDGET, NORMAL, WARNING (>=80%), EXCEEDED (>=100%)
        String alertMessage
) {
}
