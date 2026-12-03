package com.vcube.teamexpensemanager.dto;

import jakarta.validation.constraints.NotBlank;

public record OrganizationUpdateRequest(
        @NotBlank(message = "Workspace name is required")
        String name,
        String gstin,
        String baseCurrency
) {
    public OrganizationUpdateRequest(String name, String gstin) {
        this(name, gstin, null);
    }
}
