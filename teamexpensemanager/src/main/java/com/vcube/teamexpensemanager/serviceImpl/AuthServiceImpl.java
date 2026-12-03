package com.vcube.teamexpensemanager.serviceImpl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.AuthResponse;
import com.vcube.teamexpensemanager.dto.ChangePasswordRequest;
import com.vcube.teamexpensemanager.dto.GoogleOAuthRequest;
import com.vcube.teamexpensemanager.dto.LoginRequest;
import com.vcube.teamexpensemanager.dto.RefreshTokenRequest;
import com.vcube.teamexpensemanager.dto.RegisterRequest;
import com.vcube.teamexpensemanager.entity.Organization;
import com.vcube.teamexpensemanager.entity.RefreshToken;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.OrganizationRepository;
import com.vcube.teamexpensemanager.repository.RefreshTokenRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.security.GoogleTokenVerifier;
import com.vcube.teamexpensemanager.security.JwtTokenProvider;
import com.vcube.teamexpensemanager.service.AuthService;

@Service
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Autowired
    private GoogleTokenVerifier googleTokenVerifier;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs = 604_800_000L;

    @Override
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.findByEmail(request.email()).isPresent()) {
            throw new BadRequestException("Email is already registered: " + request.email());
        }

        Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
        boolean isCallerAuthenticated = currentAuth != null
                && currentAuth.isAuthenticated()
                && !"anonymousUser".equals(currentAuth.getPrincipal());
        boolean isCallerAdmin = isCallerAuthenticated
                && currentAuth.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPassword(passwordEncoder.encode(request.password()));

        Organization targetOrg;
        Role assignedRole;

        if (isCallerAdmin) {
            User adminCaller = userRepository.findByEmail(currentAuth.getName()).orElse(null);
            targetOrg = adminCaller != null && adminCaller.getOrganization() != null
                    ? adminCaller.getOrganization()
                    : getOrCreateDefaultOrganization();
            assignedRole = request.role() != null ? request.role() : Role.MEMBER;
        } else if (request.organizationName() != null && !request.organizationName().isBlank()) {
            targetOrg = createOrganization(request.organizationName().trim());
            assignedRole = Role.ADMIN;
        } else if (request.inviteCode() != null && !request.inviteCode().isBlank()) {
            targetOrg = organizationRepository.findByInviteCodeIgnoreCase(request.inviteCode().trim())
                    .orElseThrow(() -> new BadRequestException("Invalid workspace invite code"));
            assignedRole = request.role() == Role.VIEWER ? Role.VIEWER : Role.MEMBER;
        } else {
            targetOrg = getOrCreateDefaultOrganization();
            assignedRole = request.role() == Role.VIEWER ? Role.VIEWER : Role.MEMBER;
        }

        user.setOrganization(targetOrg);
        user.setRole(assignedRole);

        User savedUser = userRepository.save(user);
        return buildAuthResponse(savedUser, mintRefreshToken(savedUser));
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.password()));
            userRepository.save(user);
        } else if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        if (user.getRole() == null) {
            user.setRole(Role.MEMBER);
            userRepository.save(user);
        }
        if (user.getOrganization() == null) {
            user.setOrganization(getOrCreateDefaultOrganization());
            userRepository.save(user);
        }

        return buildAuthResponse(user, mintRefreshToken(user));
    }

    @Override
    public AuthResponse loginWithGoogle(GoogleOAuthRequest request) {
        GoogleTokenVerifier.GoogleTokenPayload payload = googleTokenVerifier.verify(request.idToken());
        String email = payload.email().trim().toLowerCase(Locale.ROOT);

        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setName(payload.name());
            user.setAuthProvider("GOOGLE");
            user.setProviderSubjectId(payload.subject());

            Organization targetOrg;
            Role assignedRole;
            if (request.organizationName() != null && !request.organizationName().isBlank()) {
                targetOrg = createOrganization(request.organizationName().trim());
                assignedRole = Role.ADMIN;
            } else if (request.inviteCode() != null && !request.inviteCode().isBlank()) {
                targetOrg = organizationRepository.findByInviteCodeIgnoreCase(request.inviteCode().trim())
                        .orElseThrow(() -> new BadRequestException("Invalid workspace invite code"));
                assignedRole = Role.MEMBER;
            } else {
                targetOrg = getOrCreateDefaultOrganization();
                assignedRole = Role.MEMBER;
            }
            user.setOrganization(targetOrg);
            user.setRole(assignedRole);
            user = userRepository.save(user);
        } else {
            boolean dirty = false;
            if (!"GOOGLE".equalsIgnoreCase(user.getAuthProvider())) {
                user.setAuthProvider("GOOGLE");
                dirty = true;
            }
            if (user.getProviderSubjectId() == null || !user.getProviderSubjectId().equals(payload.subject())) {
                user.setProviderSubjectId(payload.subject());
                dirty = true;
            }
            if (user.getOrganization() == null) {
                user.setOrganization(getOrCreateDefaultOrganization());
                dirty = true;
            }
            if (user.getRole() == null) {
                user.setRole(Role.MEMBER);
                dirty = true;
            }
            if (dirty) {
                user = userRepository.save(user);
            }
        }

        return buildAuthResponse(user, mintRefreshToken(user));
    }

    @Override
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse refreshToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException("Refresh token is required");
        }

        String tokenHash = sha256Hex(rawRefreshToken.trim());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        User user = stored.getUser();
        LocalDateTime now = LocalDateTime.now();

        if (stored.getRevokedAt() != null) {
            // Token reuse detected: revoke all active sessions for safety
            revokeAllUserTokensAndRotateVersion(user);
            throw new BadCredentialsException("Refresh token reuse detected. Please sign in again.");
        }

        if (stored.getExpiresAt().isBefore(now)) {
            stored.setRevokedAt(now);
            refreshTokenRepository.save(stored);
            throw new BadCredentialsException("Refresh token expired. Please sign in again.");
        }

        String nextRawToken = generateOpaqueToken();
        String nextHash = sha256Hex(nextRawToken);

        stored.setRevokedAt(now);
        stored.setReplacedByTokenHash(nextHash);
        refreshTokenRepository.save(stored);

        saveRefreshTokenRecord(user, nextHash, now);
        return buildAuthResponse(user, nextRawToken);
    }

    @Override
    public void logout(RefreshTokenRequest request) {
        if (request != null && Boolean.TRUE.equals(request.allDevices())) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
                userRepository.findByEmail(auth.getName())
                        .ifPresent(this::revokeAllUserTokensAndRotateVersion);
            }
            return;
        }
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String tokenHash = sha256Hex(request.refreshToken().trim());
            refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                if (token.getRevokedAt() == null) {
                    token.setRevokedAt(LocalDateTime.now());
                    refreshTokenRepository.save(token);
                }
            });
        }
    }

    @Override
    public void logoutAll() {
        User user = getAuthenticatedUser();
        revokeAllUserTokensAndRotateVersion(user);
    }

    @Override
    public AuthResponse getCurrentUser() {
        User user = getAuthenticatedUser();
        return buildAuthResponse(user, null);
    }

    @Override
    public User getAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ResourceNotFoundException("No authenticated user found in session");
        }

        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));
    }

    @Override
    public void changePassword(ChangePasswordRequest request) {
        User user = getAuthenticatedUser();
        if (user.getPassword() != null && !user.getPassword().isBlank()
                && !passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        revokeAllUserTokensAndRotateVersion(user);
    }

    private void revokeAllUserTokensAndRotateVersion(User user) {
        LocalDateTime now = LocalDateTime.now();
        List<RefreshToken> activeTokens = refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getId());
        for (RefreshToken token : activeTokens) {
            token.setRevokedAt(now);
        }
        if (!activeTokens.isEmpty()) {
            refreshTokenRepository.saveAll(activeTokens);
        }
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    private String mintRefreshToken(User user) {
        String rawToken = generateOpaqueToken();
        String hash = sha256Hex(rawToken);
        saveRefreshTokenRecord(user, hash, LocalDateTime.now());
        return rawToken;
    }

    private void saveRefreshTokenRecord(User user, String tokenHash, LocalDateTime now) {
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setTokenHash(tokenHash);
        refreshToken.setUser(user);
        refreshToken.setCreatedAt(now);
        refreshToken.setExpiresAt(now.plusNanos(refreshExpirationMs * 1_000_000L));
        refreshTokenRepository.save(refreshToken);
    }

    private AuthResponse buildAuthResponse(User user, String refreshToken) {
        String token = tokenProvider.generateToken(user.getId(), user.getEmail(), user.getRole(), user.getTokenVersion());
        Organization org = user.getOrganization();
        return new AuthResponse(
                token,
                "Bearer",
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                org != null ? org.getId() : null,
                org != null ? org.getName() : null,
                org != null ? org.getInviteCode() : null,
                refreshToken
        );
    }

    private static String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private Organization getOrCreateDefaultOrganization() {
        return organizationRepository.findBySlug("default-team")
                .orElseGet(() -> {
                    Organization org = new Organization();
                    org.setName("Default Workspace");
                    org.setSlug("default-team");
                    org.setInviteCode("TEAM-DEFAULT");
                    org.setCreatedAt(LocalDateTime.now());
                    return organizationRepository.save(org);
                });
    }

    private Organization createOrganization(String name) {
        String baseSlug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (baseSlug.isBlank()) {
            baseSlug = "workspace";
        }
        String slug = organizationRepository.existsBySlug(baseSlug)
                ? baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6)
                : baseSlug;

        Organization org = new Organization();
        org.setName(name);
        org.setSlug(slug);
        org.setInviteCode("TEAM-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
        org.setCreatedAt(LocalDateTime.now());
        return organizationRepository.save(org);
    }
}
