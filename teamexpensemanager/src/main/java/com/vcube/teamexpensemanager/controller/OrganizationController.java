package com.vcube.teamexpensemanager.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.dto.OrganizationUpdateRequest;
import com.vcube.teamexpensemanager.entity.Organization;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.OrganizationRepository;
import com.vcube.teamexpensemanager.service.AuthService;
import com.vcube.teamexpensemanager.service.CurrencyFxService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {

    @Autowired
    private AuthService authService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private CurrencyFxService currencyFxService;

    @GetMapping("/current")
    public ResponseEntity<Organization> getCurrentOrganization() {
        User user = authService.getAuthenticatedUser();
        Organization org = user.getOrganization();
        if (org == null) {
            throw new ResourceNotFoundException("No workspace assigned to current user");
        }
        return ResponseEntity.ok(org);
    }

    @PutMapping("/current")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Organization> updateCurrentOrganization(
            @Valid @RequestBody OrganizationUpdateRequest request) {
        User user = authService.getAuthenticatedUser();
        Organization org = user.getOrganization();
        if (org == null) {
            throw new ResourceNotFoundException("No workspace assigned to current user");
        }

        org.setName(request.name().trim());
        if (request.gstin() != null && !request.gstin().isBlank()) {
            String normalized = request.gstin().trim().toUpperCase();
            if (!normalized.matches("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")) {
                throw new BadRequestException("Invalid organization GSTIN format");
            }
            org.setGstin(normalized);
        } else {
            org.setGstin(null);
        }

        if (request.baseCurrency() != null && !request.baseCurrency().isBlank()) {
            org.setBaseCurrency(currencyFxService.normalizeSupportedCurrency(request.baseCurrency()));
        } else if (org.getBaseCurrency() == null || org.getBaseCurrency().isBlank()) {
            org.setBaseCurrency("INR");
        }

        return ResponseEntity.ok(organizationRepository.save(org));
    }
}
