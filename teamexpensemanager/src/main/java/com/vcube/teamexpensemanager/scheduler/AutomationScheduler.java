package com.vcube.teamexpensemanager.scheduler;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventStatus;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.service.RecurringExpenseService;
import com.vcube.teamexpensemanager.service.SettlementService;

/**
 * Automated background scheduler processing due recurring team expenses
 * and overdue-settlement reminder emails for active events.
 */
@Component
public class AutomationScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutomationScheduler.class);

    @Autowired
    private RecurringExpenseService recurringExpenseService;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private SettlementService settlementService;

    @Value("${app.scheduler.enabled:true}")
    private boolean schedulerEnabled = true;

    @Scheduled(cron = "${app.scheduler.recurring-expenses-cron:0 0 8 * * *}")
    public int runDueRecurringExpenses() {
        if (!schedulerEnabled) {
            return 0;
        }
        int processed = recurringExpenseService.processDueRecurringExpenses(LocalDate.now());
        if (processed > 0) {
            log.info("Scheduler generated {} recurring team expense(s)", processed);
        }
        return processed;
    }

    @Scheduled(cron = "${app.scheduler.settlement-reminders-cron:0 0 9 * * MON,THU}")
    public int runOverdueSettlementReminders() {
        if (!schedulerEnabled) {
            return 0;
        }
        List<Event> activeEvents = eventRepository.findByStatus(EventStatus.ACTIVE);
        int totalReminders = 0;
        for (Event event : activeEvents) {
            try {
                totalReminders += settlementService.sendSettlementReminders(event.getId());
            } catch (Exception ex) {
                log.warn("Failed scheduled settlement reminder for eventId={}: {}", event.getId(), ex.getMessage());
            }
        }
        if (totalReminders > 0) {
            log.info("Scheduler dispatched {} overdue settlement reminder(s)", totalReminders);
        }
        return totalReminders;
    }
}
