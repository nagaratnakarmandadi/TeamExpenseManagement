package com.vcube.teamexpensemanager.dto;

import jakarta.validation.constraints.NotBlank;

public record UserProfileRequest(
        @NotBlank(message = "Name is required") String name,
        String upiId,
        String department,
        String phone
) {
}
