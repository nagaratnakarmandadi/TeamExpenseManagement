package com.vcube.teamexpensemanager.service;

import java.util.List;

import com.vcube.teamexpensemanager.entity.AuditLog;

public interface AuditService {

    void record(Long eventId, String entityType, Long entityId, String action, String summary);

    List<AuditLog> getEventAuditLogs(Long eventId);

    List<AuditLog> getAccessibleAuditLogs();
}
