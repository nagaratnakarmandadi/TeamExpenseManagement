package com.vcube.teamexpensemanager.serviceImpl;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.User;

@ExtendWith(MockitoExtension.class)
class NotificationEmailServiceImplTest {

    @Mock
    private AsyncMailDispatcher mailDispatcher;

    @Test
    void sendsInvitationApprovalAndReminderEmails() {
        NotificationEmailServiceImpl service = new NotificationEmailServiceImpl(mailDispatcher);

        User inviter = new User();
        inviter.setName("Alice <Admin>");
        inviter.setEmail("alice@demo.com");

        User payer = new User();
        payer.setName("Bob");
        payer.setEmail("bob@demo.com");

        Event event = new Event();
        event.setId(9L);
        event.setEventName("Goa Offsite");

        EventInvitation invitation = new EventInvitation();
        invitation.setEvent(event);
        invitation.setInvitedBy(inviter);
        invitation.setInvitedEmail("bob@demo.com");
        invitation.setToken("tok-123");
        invitation.setMessage("Join us!");

        service.sendEventInvitationEmail(invitation);
        verify(mailDispatcher).dispatchHtml(
                eq("bob@demo.com"),
                contains("Goa Offsite"),
                contains("tok-123"));

        Expense expense = new Expense();
        expense.setDescription("Team Dinner");
        expense.setAmount(new BigDecimal("1800.00"));
        expense.setEvent(event);
        expense.setPaidBy(payer);
        expense.setApprovedBy(inviter);
        expense.setApprovalStatus(ApprovalStatus.REJECTED);
        expense.setRejectionReason("Missing GST bill");

        service.sendExpenseApprovalEmail(expense);
        verify(mailDispatcher).dispatchHtml(
                eq("bob@demo.com"),
                contains("REJECTED"),
                contains("Missing GST bill"));

        service.sendSettlementReminderEmail(event, payer, inviter, new BigDecimal("950.00"), "alice@upi");
        verify(mailDispatcher).dispatchHtml(
                eq("bob@demo.com"),
                contains("Settlement Reminder"),
                contains("alice@upi"));
    }

    @Test
    void skipsExpenseEmailWhilePending() {
        NotificationEmailServiceImpl service = new NotificationEmailServiceImpl(mailDispatcher);
        User payer = new User();
        payer.setEmail("bob@demo.com");
        Expense pending = new Expense();
        pending.setPaidBy(payer);
        pending.setApprovalStatus(ApprovalStatus.PENDING);

        service.sendExpenseApprovalEmail(pending);
        verifyNoInteractions(mailDispatcher);
    }
}
