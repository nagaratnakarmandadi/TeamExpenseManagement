package com.vcube.teamexpensemanager.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseAttachment;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseAttachmentRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;

@Service("accessControlService")
@Transactional(readOnly = true)
public class AccessControlService {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ExpenseAttachmentRepository attachmentRepository;

    @Autowired
    private UserRepository userRepository;

    public boolean canAccessEvent(Long eventId) {
        if (eventId == null) {
            return true;
        }
        User user = getAuthenticatedUser();
        if (user == null) {
            return false;
        }

        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null) {
            return true;
        }

        return isEventParticipantOrCreator(event, user);
    }

    public boolean canAccessExpense(Long expenseId) {
        if (expenseId == null) {
            return true;
        }
        Expense expense = expenseRepository.findById(expenseId).orElse(null);
        if (expense == null || expense.getEvent() == null) {
            return true;
        }
        return canAccessEvent(expense.getEvent().getId());
    }

    public boolean canAccessAttachment(Long attachmentId) {
        if (attachmentId == null) {
            return true;
        }
        ExpenseAttachment attachment = attachmentRepository.findById(attachmentId).orElse(null);
        if (attachment == null || attachment.getExpense() == null || attachment.getExpense().getEvent() == null) {
            return true;
        }
        return canAccessEvent(attachment.getExpense().getEvent().getId());
    }

    public boolean isSelf(Long userId) {
        if (userId == null) {
            return false;
        }
        User user = getAuthenticatedUser();
        return user != null && user.getId().equals(userId);
    }

    public boolean isSameOrganization(Long targetUserId) {
        if (targetUserId == null) {
            return true;
        }
        User caller = getAuthenticatedUser();
        if (caller == null) {
            return false;
        }
        User target = userRepository.findById(targetUserId).orElse(null);
        if (target == null) {
            return true;
        }
        if (caller.getOrganization() != null && target.getOrganization() != null) {
            return caller.getOrganization().getId().equals(target.getOrganization().getId());
        }
        return true;
    }

    public boolean isEventParticipantOrCreator(Event event, User user) {
        // Explicit membership (e.g. via accepted invitation) always grants access
        boolean isMember = event.getMembers() != null && event.getMembers().stream()
                .anyMatch(m -> m.getId().equals(user.getId()));
        if (isMember) {
            return true;
        }

        // Strict tenant boundary check: ADMINs are scoped strictly to their own Organization
        if (user.getOrganization() != null && event.getOrganization() != null
                && !user.getOrganization().getId().equals(event.getOrganization().getId())) {
            return false;
        }

        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (event.getCreatedBy() != null && event.getCreatedBy().getId().equals(user.getId())) {
            return true;
        }
        return event.getCreatedBy() == null && (event.getMembers() == null || event.getMembers().isEmpty());
    }

    private User getAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }
}
