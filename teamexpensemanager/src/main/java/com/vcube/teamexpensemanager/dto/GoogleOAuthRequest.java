package com.vcube.teamexpensemanager.dto;

import jakarta.validation.constraints.NotBlank;

public record GoogleOAuthRequest(
        @NotBlank(message = "Google ID token is required")
        String idToken,
        String organizationName,
        String inviteCode
) {}
