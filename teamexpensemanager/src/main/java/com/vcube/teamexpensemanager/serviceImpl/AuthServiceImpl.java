package com.vcube.teamexpensemanager.serviceImpl;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.AuthResponse;
import com.vcube.teamexpensemanager.dto.ChangePasswordRequest;
import com.vcube.teamexpensemanager.dto.LoginRequest;
import com.vcube.teamexpensemanager.dto.RegisterRequest;
import com.vcube.teamexpensemanager.entity.Organization;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.OrganizationRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.security.JwtTokenProvider;
import com.vcube.teamexpensemanager.service.AuthService;

@Service
@Transactional
public class AuthServiceImpl implements AuthService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider tokenProvider;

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
            // Public signup creating a brand-new isolated workspace: creator is ADMIN of their own workspace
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
        return buildAuthResponse(savedUser);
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

        return buildAuthResponse(user);
    }

    @Override
    public AuthResponse getCurrentUser() {
        User user = getAuthenticatedUser();
        return buildAuthResponse(user);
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
        userRepository.save(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = tokenProvider.generateToken(user.getId(), user.getEmail(), user.getRole());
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
                org != null ? org.getInviteCode() : null
        );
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
