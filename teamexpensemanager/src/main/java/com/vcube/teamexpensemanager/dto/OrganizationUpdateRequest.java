package com.vcube.teamexpensemanager.dto;

import jakarta.validation.constraints.NotBlank;

public record OrganizationUpdateRequest(
        @NotBlank(message = "Workspace name is required")
        String name,
        String gstin
) {
}
