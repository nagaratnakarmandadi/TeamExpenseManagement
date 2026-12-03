package com.vcube.teamexpensemanager.security;

public interface GoogleTokenVerifier {

    GoogleTokenPayload verify(String idToken);

    record GoogleTokenPayload(
            String subject,
            String email,
            boolean emailVerified,
            String name
    ) {}
}
