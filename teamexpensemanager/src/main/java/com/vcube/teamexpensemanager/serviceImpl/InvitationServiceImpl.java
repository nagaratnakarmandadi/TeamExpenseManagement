package com.vcube.teamexpensemanager.serviceImpl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.InvitationRequest;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.InvitationStatus;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.EventInvitationRepository;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.AuditService;
import com.vcube.teamexpensemanager.service.EventService;
import com.vcube.teamexpensemanager.service.InvitationService;
import com.vcube.teamexpensemanager.service.NotificationEmailService;

@Service
@Transactional
public class InvitationServiceImpl implements InvitationService {

    @Autowired
    private EventInvitationRepository invitationRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventService eventService;

    @Autowired(required = false)
    private AuditService auditService;

    @Autowired(required = false)
    private NotificationEmailService notificationEmailService;

    @Override
    public EventInvitation sendInvitation(Long eventId, InvitationRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event with ID " + eventId + " not found"));

        String normalizedEmail = request.email().trim().toLowerCase();

        boolean alreadyMember = event.getMembers().stream()
                .anyMatch(m -> normalizedEmail.equalsIgnoreCase(m.getEmail()));
        if (alreadyMember) {
            throw new BadRequestException("User with email " + normalizedEmail + " is already a member of this event");
        }

        if (invitationRepository.existsByEventIdAndInvitedEmailIgnoreCaseAndStatus(
                eventId, normalizedEmail, InvitationStatus.PENDING)) {
            throw new BadRequestException("A pending invitation already exists for " + normalizedEmail);
        }

        User inviter = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            inviter = userRepository.findByEmail(auth.getName()).orElse(null);
        }

        EventInvitation invitation = new EventInvitation();
        invitation.setEvent(event);
        invitation.setInvitedEmail(normalizedEmail);
        invitation.setInvitedBy(inviter);
        invitation.setToken(UUID.randomUUID().toString().replace("-", ""));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setMessage(request.message() != null ? request.message().trim() : null);
        invitation.setCreatedAt(LocalDateTime.now());

        EventInvitation saved = invitationRepository.save(invitation);
        if (auditService != null) {
            auditService.record(eventId, "INVITATION", saved.getId(), "INVITED",
                    "Invited " + normalizedEmail + " to event");
        }
        if (notificationEmailService != null) {
            notificationEmailService.sendEventInvitationEmail(saved);
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventInvitation> getInvitationsForEvent(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ResourceNotFoundException("Event with ID " + eventId + " not found");
        }
        return invitationRepository.findByEventIdOrderByCreatedAtDesc(eventId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventInvitation> getMyInvitations() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new BadRequestException("Authentication required to view invitations");
        }
        return invitationRepository.findByInvitedEmailIgnoreCaseOrderByCreatedAtDesc(auth.getName());
    }

    @Override
    public EventInvitation acceptInvitation(String token) {
        EventInvitation invitation = invitationRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation token not found"));

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Invitation has already been " + invitation.getStatus().name().toLowerCase());
        }

        User invitedUser = userRepository.findByEmail(invitation.getInvitedEmail())
                .orElseThrow(() -> new BadRequestException(
                        "No registered account found for " + invitation.getInvitedEmail() + ". Please register first."));

        eventService.addMember(invitation.getEvent().getId(), invitedUser.getId());

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setRespondedAt(LocalDateTime.now());
        EventInvitation saved = invitationRepository.save(invitation);
        if (auditService != null) {
            auditService.record(invitation.getEvent().getId(), "INVITATION", saved.getId(), "ACCEPTED",
                    invitedUser.getName() + " accepted event invitation");
        }
        return saved;
    }

    @Override
    public EventInvitation declineInvitation(String token) {
        EventInvitation invitation = invitationRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation token not found"));

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BadRequestException("Invitation has already been " + invitation.getStatus().name().toLowerCase());
        }

        invitation.setStatus(InvitationStatus.DECLINED);
        invitation.setRespondedAt(LocalDateTime.now());
        EventInvitation saved = invitationRepository.save(invitation);
        if (auditService != null) {
            auditService.record(invitation.getEvent().getId(), "INVITATION", saved.getId(), "DECLINED",
                    invitation.getInvitedEmail() + " declined event invitation");
        }
        return saved;
    }
}
