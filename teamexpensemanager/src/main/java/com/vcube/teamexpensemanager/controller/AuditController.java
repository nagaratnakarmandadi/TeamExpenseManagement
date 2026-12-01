package com.vcube.teamexpensemanager.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.entity.AuditLog;
import com.vcube.teamexpensemanager.service.AuditService;

@RestController
@RequestMapping("/api/v1")
public class AuditController {

    @Autowired
    private AuditService auditService;

    @GetMapping("/audit-logs")
    public ResponseEntity<List<AuditLog>> getAccessibleAuditLogs() {
        return ResponseEntity.ok(auditService.getAccessibleAuditLogs());
    }

    @GetMapping("/events/{eventId}/audit-logs")
    @PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
    public ResponseEntity<List<AuditLog>> getEventAuditLogs(@PathVariable Long eventId) {
        return ResponseEntity.ok(auditService.getEventAuditLogs(eventId));
    }
}
