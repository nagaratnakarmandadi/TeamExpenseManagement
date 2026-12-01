package com.vcube.teamexpensemanager.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record InvitationRequest(
        @NotBlank(message = "Email address is required")
        @Email(message = "Valid email address is required")
        String email,
        String message
) {
}
