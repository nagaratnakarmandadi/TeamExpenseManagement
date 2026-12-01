package com.vcube.teamexpensemanager.dto;

import com.vcube.teamexpensemanager.entity.ApprovalStatus;

import jakarta.validation.constraints.NotNull;

public record ExpenseApprovalRequest(
        @NotNull(message = "Approval status is required")
        ApprovalStatus status,
        String rejectionReason
) {
}
