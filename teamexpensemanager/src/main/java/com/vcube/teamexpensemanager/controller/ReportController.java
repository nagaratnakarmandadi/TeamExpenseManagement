package com.vcube.teamexpensemanager.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.dto.BudgetSummaryDTO;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.Settlement;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.SettlementRepository;
import com.vcube.teamexpensemanager.service.EventService;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private SettlementRepository settlementRepository;

    @Autowired
    private EventService eventService;

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> getOrganizationSummary() {
        // Scoped to events accessible to the current user (ADMIN sees all)
        List<Event> events = eventService.getAllEvents();
        Set<Long> allowedEventIds = events.stream().map(Event::getId).collect(Collectors.toSet());

        List<Expense> expenses = expenseRepository.findAll().stream()
                .filter(e -> e.getEvent() != null && allowedEventIds.contains(e.getEvent().getId()))
                .toList();
        List<Settlement> settlements = settlementRepository.findAll().stream()
                .filter(s -> s.getEvent() != null && allowedEventIds.contains(s.getEvent().getId()))
                .toList();

        BigDecimal totalApprovedSpend = BigDecimal.ZERO;
        BigDecimal totalPendingSpend = BigDecimal.ZERO;
        BigDecimal totalReimbursableSpend = BigDecimal.ZERO;
        long gstInvoiceCount = 0;

        for (Expense e : expenses) {
            if (e.getAmount() == null) continue;
            if (e.getApprovalStatus() == ApprovalStatus.PENDING) {
                totalPendingSpend = totalPendingSpend.add(e.getAmount());
            } else if (e.getApprovalStatus() != ApprovalStatus.REJECTED) {
                totalApprovedSpend = totalApprovedSpend.add(e.getAmount());
                if (Boolean.TRUE.equals(e.getIsReimbursable())) {
                    totalReimbursableSpend = totalReimbursableSpend.add(e.getAmount());
                }
            }
            if (e.getGstin() != null && !e.getGstin().isBlank()) {
                gstInvoiceCount++;
            }
        }

        BigDecimal totalSettled = settlements.stream()
                .map(Settlement::getAmount)
                .filter(a -> a != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<BudgetSummaryDTO> budgetSummaries = events.stream()
                .map(ev -> eventService.getEventBudgetSummary(ev.getId()))
                .toList();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalEvents", events.size());
        summary.put("totalExpensesCount", expenses.size());
        summary.put("totalApprovedSpend", totalApprovedSpend.setScale(2, RoundingMode.HALF_UP));
        summary.put("totalPendingSpend", totalPendingSpend.setScale(2, RoundingMode.HALF_UP));
        summary.put("totalReimbursableSpend", totalReimbursableSpend.setScale(2, RoundingMode.HALF_UP));
        summary.put("gstInvoiceCount", gstInvoiceCount);
        summary.put("totalSettlementsCount", settlements.size());
        summary.put("totalSettledAmount", totalSettled);
        summary.put("budgetSummaries", budgetSummaries);

        return ResponseEntity.ok(summary);
    }
}
