package com.vcube.teamexpensemanager.serviceImpl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.entity.AuditLog;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.repository.AuditLogRepository;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.security.AccessControlService;
import com.vcube.teamexpensemanager.service.AuditService;

@Service
@Transactional
public class AuditServiceImpl implements AuditService {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private AccessControlService accessControlService;

    @Override
    public void record(Long eventId, String entityType, Long entityId, String action, String summary) {
        String actorEmail = "system";
        String actorName = "System";

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            actorEmail = auth.getName();
            User user = userRepository.findByEmail(actorEmail).orElse(null);
            actorName = user != null ? user.getName() : actorEmail;
        }

        AuditLog log = new AuditLog();
        log.setEventId(eventId);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        log.setSummary(summary != null && summary.length() > 500 ? summary.substring(0, 497) + "..." : summary);
        log.setActorEmail(actorEmail);
        log.setActorName(actorName);
        log.setCreatedAt(LocalDateTime.now());

        auditLogRepository.save(log);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditLog> getEventAuditLogs(Long eventId) {
        return auditLogRepository.findByEventIdOrderByCreatedAtDesc(eventId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditLog> getAccessibleAuditLogs() {
        List<AuditLog> recent = auditLogRepository.findTop100ByOrderByCreatedAtDesc();

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return recent;
        }

        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null || user.getRole() == Role.ADMIN) {
            return recent;
        }

        Set<Long> allowedEventIds = eventRepository.findAll().stream()
                .filter(ev -> accessControlService.isEventParticipantOrCreator(ev, user))
                .map(Event::getId)
                .collect(Collectors.toSet());

        return recent.stream()
                .filter(log -> log.getEventId() != null && allowedEventIds.contains(log.getEventId()))
                .toList();
    }
}
