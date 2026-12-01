package com.vcube.teamexpensemanager.config;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.vcube.teamexpensemanager.entity.Organization;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.OrganizationRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;

@Component
public class DataInitializer implements CommandLineRunner {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        Organization defaultOrg = organizationRepository.findBySlug("default-team")
                .orElseGet(() -> {
                    Organization org = new Organization();
                    org.setName("Default Workspace");
                    org.setSlug("default-team");
                    org.setInviteCode("TEAM-DEFAULT");
                    org.setCreatedAt(LocalDateTime.now());
                    return organizationRepository.save(org);
                });

        // Ensure default system administrator exists
        if (userRepository.findByEmail("admin@team.io").isEmpty()) {
            User admin = new User();
            admin.setName("Admin User");
            admin.setEmail("admin@team.io");
            admin.setPassword(passwordEncoder.encode("password123"));
            admin.setRole(Role.ADMIN);
            admin.setOrganization(defaultOrg);
            userRepository.save(admin);
        }

        // Backfill passwords, roles, and default organization for existing users
        userRepository.findAll().forEach(user -> {
            boolean updated = false;
            if (user.getPassword() == null || user.getPassword().isBlank()) {
                user.setPassword(passwordEncoder.encode("password123"));
                updated = true;
            }
            if (user.getRole() == null) {
                user.setRole(user.getEmail().contains("admin") || user.getId() == 1 ? Role.ADMIN : Role.MEMBER);
                updated = true;
            }
            if (user.getOrganization() == null) {
                user.setOrganization(defaultOrg);
                updated = true;
            }
            if (updated) {
                userRepository.save(user);
            }
        });

        // Backfill default organization for existing events
        eventRepository.findAll().forEach(event -> {
            if (event.getOrganization() == null) {
                Organization targetOrg = event.getCreatedBy() != null && event.getCreatedBy().getOrganization() != null
                        ? event.getCreatedBy().getOrganization()
                        : defaultOrg;
                event.setOrganization(targetOrg);
                eventRepository.save(event);
            }
        });
    }
}
