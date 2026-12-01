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
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return false;
        }

        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) {
            return false;
        }
        if (user.getRole() == Role.ADMIN) {
            return true;
        }

        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null) {
            // Let controller/service return 404 Not Found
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
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return false;
        }
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        return user != null && user.getId().equals(userId);
    }

    public boolean isEventParticipantOrCreator(Event event, User user) {
        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (event.getCreatedBy() != null && event.getCreatedBy().getId().equals(user.getId())) {
            return true;
        }
        boolean isMember = event.getMembers() != null && event.getMembers().stream()
                .anyMatch(m -> m.getId().equals(user.getId()));
        if (isMember) {
            return true;
        }
        // Backward compatibility for legacy unowned seed events with no members
        return event.getCreatedBy() == null && (event.getMembers() == null || event.getMembers().isEmpty());
    }
}
