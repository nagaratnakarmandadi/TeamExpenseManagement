package com.vcube.teamexpensemanager.serviceImpl;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.ExpenseRequest;
import com.vcube.teamexpensemanager.dto.RecurringExpenseRequest;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.RecurringExpense;
import com.vcube.teamexpensemanager.entity.RecurringFrequency;
import com.vcube.teamexpensemanager.entity.SplitType;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.RecurringExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.security.AccessControlService;
import com.vcube.teamexpensemanager.service.AuditService;
import com.vcube.teamexpensemanager.service.CurrencyFxService;
import com.vcube.teamexpensemanager.service.ExpenseService;
import com.vcube.teamexpensemanager.service.RecurringExpenseService;

@Service
@Transactional
public class RecurringExpenseServiceImpl implements RecurringExpenseService {

    @Autowired
    private RecurringExpenseRepository recurringExpenseRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExpenseService expenseService;

    @Autowired(required = false)
    private CurrencyFxService currencyFxService;

    @Autowired(required = false)
    private AccessControlService accessControlService;

    @Autowired(required = false)
    private AuditService auditService;

    @Override
    public RecurringExpense createRecurringExpense(RecurringExpenseRequest request) {
        Event event = eventRepository.findById(request.eventId())
                .orElseThrow(() -> new ResourceNotFoundException("Event with ID " + request.eventId() + " not found"));
        User paidBy = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User with ID " + request.userId() + " not found"));

        String defaultCurrency = event.getOrganization() != null && event.getOrganization().getBaseCurrency() != null
                ? event.getOrganization().getBaseCurrency()
                : "INR";
        String currency = request.currency() != null && !request.currency().isBlank()
                ? (currencyFxService != null
                        ? currencyFxService.normalizeSupportedCurrency(request.currency())
                        : request.currency().trim().toUpperCase())
                : defaultCurrency;

        RecurringExpense template = new RecurringExpense();
        template.setDescription(request.description().trim());
        template.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        template.setCurrency(currency);
        template.setCategory(request.category().trim());
        template.setFrequency(request.frequency() != null ? request.frequency() : RecurringFrequency.MONTHLY);
        template.setNextRunDate(request.nextRunDate() != null ? request.nextRunDate() : LocalDate.now());
        template.setActive(true);
        template.setVendorName(request.vendorName() != null && !request.vendorName().isBlank() ? request.vendorName().trim() : null);
        template.setSplitType(SplitType.EQUAL);
        template.setEvent(event);
        template.setPaidBy(paidBy);
        template.setCreatedAt(LocalDateTime.now());

        RecurringExpense saved = recurringExpenseRepository.save(template);
        if (auditService != null) {
            auditService.record(event.getId(), "RECURRING_EXPENSE", saved.getId(), "SCHEDULED",
                    "Scheduled " + saved.getFrequency().name() + " recurring expense '" + saved.getDescription() + "'");
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecurringExpense> getAccessibleRecurringExpenses() {
        List<RecurringExpense> all = recurringExpenseRepository.findAll();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal()) || accessControlService == null) {
            return all;
        }
        User caller = userRepository.findByEmail(auth.getName()).orElse(null);
        if (caller == null) {
            return all;
        }
        return all.stream()
                .filter(r -> r.getEvent() != null && accessControlService.isEventParticipantOrCreator(r.getEvent(), caller))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecurringExpense> getRecurringExpensesByEvent(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ResourceNotFoundException("Event with ID " + eventId + " not found");
        }
        return recurringExpenseRepository.findByEventIdOrderByNextRunDateAsc(eventId);
    }

    @Override
    public RecurringExpense toggleActive(Long id) {
        RecurringExpense recurring = requireAccessible(id);
        recurring.setActive(!recurring.isActive());
        return recurringExpenseRepository.save(recurring);
    }

    @Override
    public Expense runNow(Long id) {
        RecurringExpense recurring = requireAccessible(id);
        return executeOccurrence(recurring, LocalDate.now());
    }

    @Override
    public int processDueRecurringExpenses(LocalDate runDate) {
        LocalDate effectiveDate = runDate != null ? runDate : LocalDate.now();
        List<RecurringExpense> due = recurringExpenseRepository.findByActiveTrueAndNextRunDateLessThanEqual(effectiveDate);
        int executed = 0;
        for (RecurringExpense template : due) {
            executeOccurrence(template, effectiveDate);
            executed++;
        }
        return executed;
    }

    @Override
    public void deleteRecurringExpense(Long id) {
        RecurringExpense recurring = requireAccessible(id);
        recurringExpenseRepository.delete(recurring);
    }

    private Expense executeOccurrence(RecurringExpense template, LocalDate occurrenceDate) {
        ExpenseRequest req = new ExpenseRequest(
                template.getDescription(),
                template.getAmount(),
                template.getCategory(),
                occurrenceDate,
                template.getEvent().getId(),
                template.getPaidBy().getId(),
                template.getSplitType(),
                null,
                template.getVendorName(),
                null,
                null,
                Boolean.TRUE,
                Boolean.FALSE,
                template.getCurrency(),
                null
        );
        Expense created = expenseService.createExpense(req);

        LocalDate nextDate = computeNextRunDate(occurrenceDate, template.getFrequency());
        template.setLastRunDate(occurrenceDate);
        template.setNextRunDate(nextDate);
        recurringExpenseRepository.save(template);

        if (auditService != null && template.getEvent() != null) {
            auditService.record(template.getEvent().getId(), "RECURRING_EXPENSE", template.getId(), "EXECUTED",
                    "Auto-generated recurring expense '" + template.getDescription() + "' (next due: " + nextDate + ")");
        }
        return created;
    }

    private RecurringExpense requireAccessible(Long id) {
        RecurringExpense recurring = recurringExpenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurring expense with ID " + id + " not found"));
        if (accessControlService != null && recurring.getEvent() != null
                && !accessControlService.canAccessEvent(recurring.getEvent().getId())) {
            throw new AccessDeniedException("Access denied to recurring expense");
        }
        return recurring;
    }

    private static LocalDate computeNextRunDate(LocalDate from, RecurringFrequency frequency) {
        return switch (frequency) {
            case DAILY -> from.plusDays(1);
            case WEEKLY -> from.plusWeeks(1);
            case MONTHLY -> from.plusMonths(1);
            case YEARLY -> from.plusYears(1);
        };
    }
}
