package com.vcube.teamexpensemanager.serviceImpl;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.service.NotificationEmailService;

@Service
public class NotificationEmailServiceImpl implements NotificationEmailService {

    private final AsyncMailDispatcher mailDispatcher;

    @Value("${app.frontend.base-url:http://localhost:9191}")
    private String frontendBaseUrl;

    public NotificationEmailServiceImpl(AsyncMailDispatcher mailDispatcher) {
        this.mailDispatcher = mailDispatcher;
    }

    @Override
    public void sendEventInvitationEmail(EventInvitation invitation) {
        if (invitation == null || invitation.getInvitedEmail() == null) {
            return;
        }
        String eventName = invitation.getEvent() != null ? invitation.getEvent().getEventName() : "Team Event";
        Long eventId = invitation.getEvent() != null ? invitation.getEvent().getId() : null;
        String inviterName = invitation.getInvitedBy() != null ? invitation.getInvitedBy().getName() : "A workspace teammate";
        String baseUrl = frontendBaseUrl != null ? frontendBaseUrl.replaceAll("/+$", "") : "http://localhost:9191";
        String inviteLink = baseUrl + "/#/events" + (eventId != null ? "/" + eventId : "")
                + "?inviteToken=" + invitation.getToken();

        String safeEvent = HtmlUtils.htmlEscape(eventName);
        String safeInviter = HtmlUtils.htmlEscape(inviterName);
        String safeMessage = invitation.getMessage() != null && !invitation.getMessage().isBlank()
                ? "<p><em>\"" + HtmlUtils.htmlEscape(invitation.getMessage()) + "\"</em></p>"
                : "";

        String subject = "You're invited to \"" + eventName + "\" on Team Expense Manager";
        String body = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;padding:24px;border:1px solid #e5e7eb;border-radius:10px;">
                  <h2 style="margin-top:0;color:#111827;">Event Invitation</h2>
                  <p><strong>%s</strong> invited you to collaborate on <strong>%s</strong>.</p>
                  %s
                  <p style="margin:24px 0;">
                    <a href="%s" style="background:#4f46e5;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none;font-weight:600;">
                      View Invitation
                    </a>
                  </p>
                  <p style="font-size:12px;color:#6b7280;">Invitation token: <code>%s</code></p>
                </div>
                """.formatted(safeInviter, safeEvent, safeMessage, HtmlUtils.htmlEscape(inviteLink),
                HtmlUtils.htmlEscape(invitation.getToken()));

        mailDispatcher.dispatchHtml(invitation.getInvitedEmail(), subject, body);
    }

    @Override
    public void sendExpenseApprovalEmail(Expense expense) {
        if (expense == null || expense.getPaidBy() == null || expense.getPaidBy().getEmail() == null) {
            return;
        }
        ApprovalStatus status = expense.getApprovalStatus();
        if (status != ApprovalStatus.APPROVED && status != ApprovalStatus.REJECTED) {
            return;
        }
        String eventName = expense.getEvent() != null ? expense.getEvent().getEventName() : "Team Event";
        String reviewer = expense.getApprovedBy() != null ? expense.getApprovedBy().getName() : "Approver";
        String reasonBlock = status == ApprovalStatus.REJECTED && expense.getRejectionReason() != null
                ? "<p><strong>Reason:</strong> " + HtmlUtils.htmlEscape(expense.getRejectionReason()) + "</p>"
                : "";

        String subject = "Expense " + status.name() + ": " + expense.getDescription();
        String body = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;padding:24px;border:1px solid #e5e7eb;border-radius:10px;">
                  <h2 style="margin-top:0;color:#111827;">Expense Status Updated</h2>
                  <p>Your expense <strong>%s</strong> (₹%s) in <strong>%s</strong> was marked <strong>%s</strong> by %s.</p>
                  %s
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(expense.getDescription()),
                expense.getAmount() != null ? expense.getAmount().toPlainString() : "0.00",
                HtmlUtils.htmlEscape(eventName),
                status.name(),
                HtmlUtils.htmlEscape(reviewer),
                reasonBlock);

        mailDispatcher.dispatchHtml(expense.getPaidBy().getEmail(), subject, body);
    }

    @Override
    public void sendSettlementReminderEmail(Event event, User payer, User payee, BigDecimal amount, String upiId) {
        if (event == null || payer == null || payer.getEmail() == null || payee == null || amount == null) {
            return;
        }
        String upiHint = upiId != null && !upiId.isBlank()
                ? "<p><strong>Payee UPI ID:</strong> <code>" + HtmlUtils.htmlEscape(upiId) + "</code></p>"
                : "";

        String subject = "Settlement Reminder for \"" + event.getEventName() + "\"";
        String body = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;padding:24px;border:1px solid #e5e7eb;border-radius:10px;">
                  <h2 style="margin-top:0;color:#111827;">Settlement Reminder</h2>
                  <p>Hi %s,</p>
                  <p>You have an unsettled balance of <strong>₹%s</strong> payable to <strong>%s</strong> for event <strong>%s</strong>.</p>
                  %s
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(payer.getName()),
                amount.toPlainString(),
                HtmlUtils.htmlEscape(payee.getName()),
                HtmlUtils.htmlEscape(event.getEventName()),
                upiHint);

        mailDispatcher.dispatchHtml(payer.getEmail(), subject, body);
    }
}
