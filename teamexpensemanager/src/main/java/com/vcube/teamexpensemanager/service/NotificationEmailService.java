package com.vcube.teamexpensemanager.service;

import java.math.BigDecimal;

import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.User;

public interface NotificationEmailService {

    void sendEventInvitationEmail(EventInvitation invitation);

    void sendExpenseApprovalEmail(Expense expense);

    void sendSettlementReminderEmail(Event event, User payer, User payee, BigDecimal amount, String upiId);
}
