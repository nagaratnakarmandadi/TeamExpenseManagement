package com.vcube.teamexpensemanager.service;

import com.vcube.teamexpensemanager.dto.AuthResponse;
import com.vcube.teamexpensemanager.dto.ChangePasswordRequest;
import com.vcube.teamexpensemanager.dto.GoogleOAuthRequest;
import com.vcube.teamexpensemanager.dto.LoginRequest;
import com.vcube.teamexpensemanager.dto.RefreshTokenRequest;
import com.vcube.teamexpensemanager.dto.RegisterRequest;
import com.vcube.teamexpensemanager.entity.User;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse loginWithGoogle(GoogleOAuthRequest request);
    AuthResponse refreshToken(String rawRefreshToken);
    void logout(RefreshTokenRequest request);
    void logoutAll();
    AuthResponse getCurrentUser();
    User getAuthenticatedUser();
    void changePassword(ChangePasswordRequest request);
}
