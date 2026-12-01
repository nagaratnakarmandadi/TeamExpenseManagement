package com.vcube.teamexpensemanager.dto;

public record RefreshTokenRequest(
    String refreshToken,
    Boolean allDevices
) {}
